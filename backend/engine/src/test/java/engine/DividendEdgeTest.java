package engine;

import static engine.Order.Side.BUY;
import static engine.Order.Side.SELL;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Dividends at the edges (DECISIONS.md M2c): the reference price after the ex-date, stops that still fire on trades
 * only (invariant 5), the order in which fixed dividends are paid, an issuer short of cash, tax rounding and refused
 * dates. One test per edge, all on SILK-SPARK.
 */
class DividendEdgeTest {

    private static final String I = "SILK-SPARK";
    private static final String ISSUER = "issuer-silk";
    private final Exchange ex = new Exchange(Instrument.ALL);
    private long ts;

    private Outcome run(Command c) {
        Outcome o = ex.execute(c, ++ts);
        assertTrue(o.accepted(), () -> c + " -> " + o.rejection());
        return o;
    }

    private Rejection refused(Command c) {
        Outcome o = ex.execute(c, ++ts);
        assertTrue(!o.accepted(), () -> c + " was accepted");
        return o.rejection();
    }

    /** a holds {@code aSilk} SILK, b has cash to buy, the issuer has {@code issuerCash} SPARK. */
    private void setUp(long aSilk, long issuerCash) {
        for (String acc : List.of("a", "b", ISSUER)) {
            run(new Command.OpenAccount(acc, acc));
        }
        run(new Command.Deposit("a", "SILK", aSilk));
        run(new Command.Deposit("b", "SPARK", 10_000_000));
        if (issuerCash > 0) {
            run(new Command.Deposit(ISSUER, "SPARK", issuerCash));
        }
    }

    /** One trade of 1 SILK at {@code price}: a sells, b buys. */
    private void trade(long price) {
        run(new Command.PlaceOrder("a", I, SELL, Order.Type.LIMIT, price, 1, null));
        run(new Command.PlaceOrder("b", I, BUY, Order.Type.MARKET, 0, 1, null));
    }

    private Command.DividendExDate exDate(long perShare, long payIn) {
        return new Command.DividendExDate(I, ISSUER, perShare, ts + 2, ts + 2 + payIn);
    }

    private static <T extends Event> List<T> of(Outcome o, Class<T> type) {
        return o.events().stream().filter(type::isInstance).map(type::cast).toList();
    }

    @Test
    void withNoTradeYetTheExDateJournalsNoReferencePriceAdjustment() {
        setUp(10, 1_000_000);
        Outcome o = run(exDate(300, 5));
        assertEquals(List.of(), of(o, Event.ReferencePriceAdjusted.class));
        assertTrue(ex.lastPrice(I).isEmpty(), "no price is invented");
    }

    @Test
    void aDividendAtOrAboveTheLastPriceLeavesAReferencePriceOfOne() {
        setUp(10, 1_000_000);
        trade(10_000);
        Outcome equal = run(exDate(10_000, 5));
        assertEquals(List.of(new Event.ReferencePriceAdjusted(ts, I, 10_000, 1, "EX_DIVIDEND")),
                of(equal, Event.ReferencePriceAdjusted.class));
        trade(5_000);
        Outcome above = run(exDate(7_000, 6));
        assertEquals(List.of(new Event.ReferencePriceAdjusted(ts, I, 5_000, 1, "EX_DIVIDEND")),
                of(above, Event.ReferencePriceAdjusted.class));
        assertEquals(1, ex.lastPrice(I).orElseThrow());
    }

    @Test
    void aSellStopBetweenTheOldAndTheAdjustedPriceWaitsForARealTrade() {
        setUp(10, 1_000_000);
        trade(10_000);
        long stop = run(new Command.PlaceConditional("a", I, Conditional.Kind.STOP_MARKET, SELL, 1, 9_800, 0, 0, 0, 0)).orderId();
        run(exDate(300, 5)); // reference 10 000 → 9 700, below the trigger
        assertEquals(9_700, ex.lastPrice(I).orElseThrow());
        assertEquals(ConditionalView.State.WAITING, ex.conditional(stop).orElseThrow().state(),
                "invariant 5: the adjustment is not a trade");

        trade(9_900); // a trade above the trigger
        assertEquals(ConditionalView.State.WAITING, ex.conditional(stop).orElseThrow().state());

        run(new Command.PlaceOrder("b", I, BUY, Order.Type.LIMIT, 9_800, 2, null)); // one for a's trade, one for the stop
        run(new Command.PlaceOrder("a", I, SELL, Order.Type.LIMIT, 9_800, 1, null)); // a trade at the trigger
        assertEquals(ConditionalView.State.FILLED, ex.conditional(stop).orElseThrow().state());
    }

    @Test
    void twoExDatesArePaidOldestFirstThenNothingIsLeft() {
        setUp(10, 1_000_000);
        trade(10_000);
        long firstPay = ts + 2 + 5;
        run(exDate(300, 5));
        long secondPay = ts + 2 + 9;
        run(exDate(200, 9));
        assertEquals(List.of(I + "@" + firstPay, I + "@" + secondPay), ex.pendingDividends());

        Outcome first = run(new Command.PayDividend(I, 1_000));
        assertEquals(300, of(first, Event.DividendPaymentStarted.class).getFirst().perShare());
        assertEquals(List.of(I + "@" + secondPay), ex.pendingDividends());

        Outcome second = run(new Command.PayDividend(I, 1_000));
        assertEquals(200, of(second, Event.DividendPaymentStarted.class).getFirst().perShare());
        assertEquals(List.of(), ex.pendingDividends());

        assertEquals(Rejection.NOTHING_TO_PAY, refused(new Command.PayDividend(I, 1_000)));
    }

    @Test
    void anIssuerShortOfCashPaysNothingUntilItHasTheWholeGross() {
        setUp(10, 2_999); // gross is 10 × 300 = 3 000
        run(exDate(300, 5));
        List<String> pending = ex.pendingDividends();
        long aBefore = ex.ledger().available("a", "SPARK");

        assertEquals(Rejection.INSUFFICIENT_FUNDS, refused(new Command.PayDividend(I, 1_000)));
        assertEquals(pending, ex.pendingDividends());
        assertEquals(aBefore, ex.ledger().available("a", "SPARK"));
        assertEquals(2_999, ex.ledger().available(ISSUER, "SPARK"));

        run(new Command.Deposit(ISSUER, "SPARK", 1));
        Outcome paid = run(new Command.PayDividend(I, 1_000));
        assertEquals(3_000, of(paid, Event.DividendPaymentStarted.class).getFirst().gross());
        assertEquals(List.of(), ex.pendingDividends());
        assertEquals(0, ex.ledger().available(ISSUER, "SPARK"));
    }

    @Test
    void taxRoundsDownPerHolder() {
        setUp(9, 1_000_000);
        run(exDate(111, 5)); // gross 999
        long aBefore = ex.ledger().available("a", "SPARK");
        Outcome o = run(new Command.PayDividend(I, 1_000));
        assertEquals(List.of(new Event.DividendPaid(ts, I, "a", 9, 999, 99)), of(o, Event.DividendPaid.class));
        assertEquals(900, ex.ledger().available("a", "SPARK") - aBefore);
        assertEquals(99, ex.ledger().available(Ledger.TAX_ACCOUNT, "SPARK"));
    }

    @Test
    void aTaxOfTheWholeAmountLeavesTheHolderNothing() {
        setUp(10, 1_000_000);
        run(exDate(300, 5));
        long aBefore = ex.ledger().available("a", "SPARK");
        Outcome o = run(new Command.PayDividend(I, 10_000));
        assertEquals(List.of(new Event.DividendPaid(ts, I, "a", 10, 3_000, 3_000)), of(o, Event.DividendPaid.class));
        assertEquals(aBefore, ex.ledger().available("a", "SPARK"));
        assertEquals(3_000, ex.ledger().available(Ledger.TAX_ACCOUNT, "SPARK"));
    }

    @Test
    void aTaxAboveTheWholeAmountIsInvalidWhenADividendIsPendingAndNothingToPayOtherwise() {
        setUp(10, 1_000_000);
        assertEquals(Rejection.NOTHING_TO_PAY, refused(new Command.PayDividend(I, 10_001)),
                "with nothing pending, nothing to pay is checked first");
        run(exDate(300, 5));
        assertEquals(Rejection.INVALID_AMOUNT, refused(new Command.PayDividend(I, 10_001)));
        assertEquals(1, ex.pendingDividends().size(), "a refused payment leaves the dividend pending");
    }

    @Test
    void aRecordDateInThePastOrAPayDateBeforeTheRecordDateIsInvalid() {
        setUp(10, 1_000_000);
        long next = ts + 1; // the time the next command runs at
        assertEquals(Rejection.INVALID_AMOUNT,
                refused(new Command.DividendExDate(I, ISSUER, 300, next - 1, next + 5)));
        next = ts + 1;
        assertEquals(Rejection.INVALID_AMOUNT,
                refused(new Command.DividendExDate(I, ISSUER, 300, next + 5, next + 4)));
        assertEquals(List.of(), ex.pendingDividends());
    }

    @Test
    void theIssuerIsNeverEntitledToItsOwnDividend() {
        setUp(10, 1_000_000);
        run(new Command.Deposit(ISSUER, "SILK", 5));
        Outcome o = run(exDate(300, 5));
        assertEquals(10, of(o, Event.DividendExDate.class).getFirst().units());
        assertEquals(List.of("a"), of(o, Event.DividendEntitled.class).stream().map(Event.DividendEntitled::holder).toList());

        Outcome paid = run(new Command.PayDividend(I, 1_000));
        assertEquals(List.of("a"), of(paid, Event.DividendPaid.class).stream().map(Event.DividendPaid::holder).toList());
        assertEquals(1_000_000 - 3_000, ex.ledger().available(ISSUER, "SPARK"));
    }
}
