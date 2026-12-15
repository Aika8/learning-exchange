package engine;

import static engine.Order.Side.BUY;
import static engine.Order.Side.SELL;
import static engine.Order.Type.LIMIT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The two rare endings of a leveraged position (DECISIONS.md M2a, "Leverage and stop-out"): a book too thin to close
 * leaves the position CLOSING until a later trade, and a short that cannot afford to buy back all the AMBER leaves
 * the rest as bad debt with the bank. AMBER-SPARK: price 50 000 = 500.00 SPARK per AMBER, fee 5 bps.
 */
class MarginClosingTest {

    private static final String FX = "AMBER-SPARK";
    private static final long BANK_SPARK = 1_000_000_000;
    private static final long BANK_AMBER = 1_000_000;
    private static final long PERSON_SPARK = 100_000_000;
    private static final long PERSON_AMBER = 10_000;
    private static final List<String> PEOPLE = List.of("aika", "maker", "taker");

    private Exchange ex;
    private long ts;

    @BeforeEach
    void setUp() {
        ex = new Exchange(Instrument.ALL);
        run(new Command.Deposit(Ledger.BANK_ACCOUNT, "SPARK", BANK_SPARK));
        run(new Command.Deposit(Ledger.BANK_ACCOUNT, "AMBER", BANK_AMBER));
        for (String a : PEOPLE) {
            run(new Command.OpenAccount(a, a));
            run(new Command.Deposit(a, "SPARK", PERSON_SPARK));
            run(new Command.Deposit(a, "AMBER", PERSON_AMBER));
        }
    }

    @Test
    void aLongStoppedOutOnAnEmptyBidSideWaitsForTheNextTradeToClose() {
        place("maker", SELL, 50_000, 100);
        long id = run(new Command.OpenMargin("aika", FX, BUY, 100, 4)).orderId();
        assertEquals(43_762L, ex.position(id).orElseThrow().stopOutPrice());
        long ownerSpark = ex.ledger().available("aika", "SPARK");
        String sub = Accounts.marginAccount("aika", id);

        // The trade at 430.00 crosses the stop-out and takes the only bid: nothing left to sell into.
        place("taker", BUY, 43_000, 1);
        Outcome stop = place("maker", SELL, 43_000, 1);

        Event.MarginStopOut stopOut = only(stop, Event.MarginStopOut.class);
        assertEquals(43_000, stopOut.lastPrice());
        assertEquals(100L * 43_000 - 3_750_000, stopOut.equity());
        assertEquals(1_252_500, stopOut.collateral());
        assertEquals(0, count(stop, Event.MarginPositionClosed.class));
        assertEquals(MarginView.Status.CLOSING, ex.position(id).orElseThrow().status());
        assertEquals(100, ex.ledger().available(sub, "AMBER"));

        // A new bid is a quote, not a trade: no retry (invariant 5 — trades are the only price source).
        Outcome bid = place("taker", BUY, 42_000, 200);
        assertEquals(0, count(bid, Event.TradeExecuted.class));
        assertEquals(0, count(bid, Event.MarginPositionClosed.class));
        assertEquals(MarginView.Status.CLOSING, ex.position(id).orElseThrow().status());
        assertEquals(100, ex.ledger().available(sub, "AMBER"));

        // The next trade on AMBER (at 450.00, above the bid) retries the close against the 420.00 bid.
        place("maker", SELL, 45_000, 1);
        Outcome next = place("taker", BUY, 45_000, 1);

        Event.MarginPositionClosed closed = only(next, Event.MarginPositionClosed.class);
        long proceeds = 42_000L * 100 - Instrument.AMBER_SPARK.fee(42_000L * 100); // 4 200 000 − 2 100
        assertEquals(4_197_900, proceeds);
        assertEquals("STOP_OUT", closed.reason());
        assertEquals(proceeds - 3_750_000, closed.returnedQuote());
        assertEquals(0, closed.returnedBase());
        assertEquals(0, closed.badDebtQuote());
        assertEquals(0, closed.badDebtBase());
        long soldByPosition = next.events().stream()
                .filter(e -> e instanceof Event.TradeExecuted t && t.seller().equals(sub) && t.price() == 42_000)
                .mapToLong(e -> ((Event.TradeExecuted) e).qty()).sum();
        assertEquals(100, soldByPosition);

        MarginView p = ex.position(id).orElseThrow();
        assertEquals(MarginView.Status.CLOSED, p.status());
        assertEquals(447_900L, p.returned());
        assertEquals(0L, p.badDebt());
        assertEquals(ownerSpark + 447_900, ex.ledger().available("aika", "SPARK"));
        assertSubAccountEmpty(sub);
        assertNothingCreated();
    }

    @Test
    void aShortSqueezedByAGapBuysBackWhatItCanAndTheBankCarriesTheRest() {
        place("taker", BUY, 50_000, 100);
        long id = run(new Command.OpenMargin("aika", FX, SELL, 100, 4)).orderId();
        String sub = Accounts.marginAccount("aika", id);
        MarginView open = ex.position(id).orElseThrow();
        assertEquals(100, open.loanBase());
        assertEquals(1_250_000, open.collateral());
        // Collateral + proceeds of the short sale (5 000 000 − fee 2 500): all the cash it has to buy back with.
        long cash = 1_250_000 + 5_000_000 - 2_500;
        assertEquals(cash, ex.ledger().available(sub, "SPARK"));

        // The only asks are at 1000.00, twice the entry: a gap far through the stop-out price.
        place("maker", SELL, 100_000, 200);
        Outcome gap = place("taker", BUY, 100_000, 1);

        Event.MarginStopOut stopOut = only(gap, Event.MarginStopOut.class);
        assertEquals(100_000, stopOut.lastPrice());
        assertEquals(cash - 100L * 100_000, stopOut.equity());
        // 62 × 100 000 + fee 3 100 = 6 203 100 ≤ 6 247 500 < 63 × 100 000 + fee 3 150.
        long boughtBack = gap.events().stream()
                .filter(e -> e instanceof Event.TradeExecuted t && t.buyer().equals(sub))
                .mapToLong(e -> ((Event.TradeExecuted) e).qty()).sum();
        assertEquals(62, boughtBack);

        Event.MarginPositionClosed closed = only(gap, Event.MarginPositionClosed.class);
        assertEquals("STOP_OUT", closed.reason());
        assertEquals(38, closed.badDebtBase());
        assertTrue(closed.badDebtBase() > 0);
        assertEquals(0, closed.badDebtQuote());
        assertEquals(0, closed.returnedBase());
        assertTrue(closed.returnedQuote() < 100_000 + Instrument.AMBER_SPARK.fee(100_000),
                "only change too small for one more AMBER can be left over");
        assertEquals(MarginView.Status.CLOSED, ex.position(id).orElseThrow().status());

        assertEquals(BANK_AMBER - closed.badDebtBase(), ex.ledger().available(Ledger.BANK_ACCOUNT, "AMBER"));
        assertEquals(BANK_SPARK, ex.ledger().available(Ledger.BANK_ACCOUNT, "SPARK"));
        assertSubAccountEmpty(sub);
        assertNothingCreated();
    }

    @Test
    void aSqueezedShortShowsTheBankLossInItsViewValuedAtTheClosingTradePrice() {
        place("taker", BUY, 50_000, 100);
        long id = run(new Command.OpenMargin("aika", FX, SELL, 100, 4)).orderId();
        place("maker", SELL, 100_000, 200);
        Outcome gap = place("taker", BUY, 100_000, 1);

        Event.MarginPositionClosed closed = only(gap, Event.MarginPositionClosed.class);
        assertEquals(38, closed.badDebtBase());
        MarginView p = ex.position(id).orElseThrow();
        assertEquals(MarginView.Status.CLOSED, p.status());
        // 38 AMBER the bank never got back, valued in SPARK at the last trade price at close (1000.00).
        assertEquals(100_000L, p.lastPrice());
        assertEquals(38L * 100_000, p.badDebt());
        assertTrue(p.badDebt() > 0);

        // The figure is fixed at close: later trades at another price do not revalue it.
        place("maker", SELL, 50_000, 1);
        place("taker", BUY, 50_000, 1);
        assertEquals(50_000L, ex.position(id).orElseThrow().lastPrice());
        assertEquals(38L * 100_000, ex.position(id).orElseThrow().badDebt());
    }

    private void assertSubAccountEmpty(String sub) {
        for (String asset : List.of("SPARK", "AMBER")) {
            assertEquals(0, ex.ledger().available(sub, asset), sub + " " + asset);
            assertEquals(0, ex.ledger().reserved(sub, asset), sub + " reserved " + asset);
        }
    }

    /** Invariant 1: trades and margin move money between accounts, they never create or destroy it. */
    private void assertNothingCreated() {
        assertEquals(BANK_SPARK + PEOPLE.size() * PERSON_SPARK, ex.ledger().totalOf("SPARK"));
        assertEquals(BANK_AMBER + PEOPLE.size() * PERSON_AMBER, ex.ledger().totalOf("AMBER"));
    }

    private static <E extends Event> E only(Outcome o, Class<E> type) {
        List<E> found = o.events().stream().filter(type::isInstance).map(type::cast).toList();
        assertEquals(1, found.size(), type.getSimpleName() + " in " + o.events());
        return found.get(0);
    }

    private static long count(Outcome o, Class<? extends Event> type) {
        return o.events().stream().filter(type::isInstance).count();
    }

    private Outcome place(String account, Order.Side side, long price, long qty) {
        return run(new Command.PlaceOrder(account, FX, side, LIMIT, price, qty, null));
    }

    private Outcome run(Command c) {
        Outcome o = ex.execute(c, ++ts);
        assertTrue(o.accepted(), c + " → " + o.rejection());
        return o;
    }
}
