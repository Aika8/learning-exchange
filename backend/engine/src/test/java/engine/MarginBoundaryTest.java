package engine;

import static engine.Order.Side.BUY;
import static engine.Order.Side.SELL;
import static engine.Order.Type.LIMIT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Stop-out at exactly half the collateral (intent 02, invariant 6; DECISIONS.md M2a: "Stop-out when
 * {@code 2 × equity ≤ collateral}"). {@link MarginTest} crosses the line on AMBER with fees, so equality is never hit;
 * here a zero-fee ×4 instrument gives exact numbers, and each side is checked one tick (1 minor unit) before and at
 * the stop-out price.
 */
class MarginBoundaryTest {

    private static final Instrument FX0 = new Instrument("FX0-SPARK", "FX0", "SPARK", 0, 4);
    private static final String I = FX0.id();

    private Exchange ex;
    private long ts;

    /** An exchange whose bank can lend {@code bankSpark} SPARK and 1 000 FX0. */
    private void start(long bankSpark) {
        ex = new Exchange(List.of(FX0));
        ts = 0;
        run(new Command.Deposit(Ledger.BANK_ACCOUNT, "SPARK", bankSpark));
        run(new Command.Deposit(Ledger.BANK_ACCOUNT, "FX0", 1_000));
        for (String a : List.of("aika", "maker", "taker")) {
            run(new Command.OpenAccount(a, a));
            run(new Command.Deposit(a, "SPARK", 1_000_000));
            run(new Command.Deposit(a, "FX0", 1_000));
        }
    }

    @Test
    void longTimesTwoStopsOutAtSeventyFiveNotOneTickEarlier() {
        start(1_000_000);
        place("maker", SELL, 100, 2);
        long id = run(new Command.OpenMargin("aika", I, BUY, 2, 2)).orderId();

        MarginView p = ex.position(id).orElseThrow();
        assertEquals(100, p.collateral(), "200 / 2, no fee");
        assertEquals(100, p.loanQuote());
        assertEquals(100, p.entryPrice());
        // equity = 2p − 100;  2·(2p − 100) ≤ 100  ⇔  p ≤ 75
        assertEquals(75L, p.stopOutPrice());

        place("taker", BUY, 70, 10); // bids the stop-out will sell into

        trade(76); // equity 52: 104 > 100
        assertEquals(MarginView.Status.OPEN, ex.position(id).orElseThrow().status());

        Outcome o = trade(75); // equity 50: exactly half
        Event.MarginStopOut stopOut = stopOut(o);
        assertEquals(50, stopOut.equity());
        assertEquals(100, stopOut.collateral());
        assertEquals(75, stopOut.lastPrice());
        MarginView closed = ex.position(id).orElseThrow();
        assertEquals(MarginView.Status.CLOSED, closed.status());
        assertEquals("STOP_OUT", closed.closeReason());
        assertEquals(2 * 70 - 100, closed.returned(), "sold 2 at 70, repaid 100");
        assertEquals(0, closed.badDebt());
    }

    @Test
    void shortTimesTwoStopsOutAtOneHundredTwentyFiveNotOneTickEarlier() {
        start(1_000_000);
        place("taker", BUY, 100, 2);
        long id = run(new Command.OpenMargin("aika", I, SELL, 2, 2)).orderId();

        MarginView p = ex.position(id).orElseThrow();
        // Sold 2 borrowed FX0 at 100: proceeds 200, collateral ceil(200 / 2) = 100, loan 2 FX0.
        // The sub-account holds 100 + 200 = 300 SPARK and owes 2 FX0: equity = 300 − 2p.
        // 2·(300 − 2p) ≤ 100  ⇔  600 − 4p ≤ 100  ⇔  p ≥ 125.
        assertEquals(100, p.collateral());
        assertEquals(2, p.loanBase());
        assertEquals(0, p.loanQuote());
        assertEquals(125L, p.stopOutPrice());

        place("maker", SELL, 130, 10); // asks the stop-out will buy back from

        trade(124); // equity 52: 104 > 100
        assertEquals(MarginView.Status.OPEN, ex.position(id).orElseThrow().status());

        Outcome o = trade(125); // equity 50: exactly half
        Event.MarginStopOut stopOut = stopOut(o);
        assertEquals(50, stopOut.equity());
        assertEquals(100, stopOut.collateral());
        MarginView closed = ex.position(id).orElseThrow();
        assertEquals(MarginView.Status.CLOSED, closed.status());
        assertEquals("STOP_OUT", closed.closeReason());
        assertEquals(300 - 2 * 130, closed.returned(), "bought 2 back at 130 from 300");
        assertEquals(0, closed.badDebt());
    }

    @Test
    void leverageOneBorrowsNothingAndStopsOutWhenThePriceHalves() {
        start(1_000_000);
        place("maker", SELL, 100, 2);
        long id = run(new Command.OpenMargin("aika", I, BUY, 2, 1)).orderId();

        MarginView p = ex.position(id).orElseThrow();
        assertEquals(200, p.collateral());
        assertEquals(0, p.loanQuote());
        assertEquals(0, p.loanBase());
        // equity = 2p;  2·2p ≤ 200  ⇔  p ≤ 50
        assertEquals(50L, p.stopOutPrice());

        place("taker", BUY, 40, 10);
        trade(51);
        assertEquals(MarginView.Status.OPEN, ex.position(id).orElseThrow().status());
        assertEquals(100, stopOut(trade(50)).equity());
        assertEquals(MarginView.Status.CLOSED, ex.position(id).orElseThrow().status());
    }

    @Test
    void leverageOutsideOneToFourIsRefusedAndChangesNothing() {
        start(1_000_000);
        place("maker", SELL, 100, 10);
        refused(new Command.OpenMargin("aika", I, BUY, 2, 0), Rejection.LEVERAGE_NOT_ALLOWED);
        refused(new Command.OpenMargin("aika", I, BUY, 2, 5), Rejection.LEVERAGE_NOT_ALLOWED);
    }

    @Test
    void zeroQuantityIsRefusedAndChangesNothing() {
        start(1_000_000);
        place("maker", SELL, 100, 10);
        refused(new Command.OpenMargin("aika", I, BUY, 0, 2), Rejection.INVALID_ORDER);
    }

    @Test
    void aBookThinnerThanTheQuantityIsRefusedAndChangesNothing() {
        start(1_000_000);
        place("maker", SELL, 100, 1);
        place("taker", BUY, 90, 1);
        refused(new Command.OpenMargin("aika", I, BUY, 2, 2), Rejection.NO_LIQUIDITY);
        refused(new Command.OpenMargin("aika", I, SELL, 2, 2), Rejection.NO_LIQUIDITY);
    }

    @Test
    void aBankWithoutEnoughToLendIsRefusedAndChangesNothing() {
        start(99); // the long below needs a loan of 100 SPARK
        place("maker", SELL, 100, 2);
        refused(new Command.OpenMargin("aika", I, BUY, 2, 2), Rejection.INSUFFICIENT_FUNDS);
    }

    private void refused(Command c, Rejection expected) {
        String before = ex.fingerprint();
        Outcome o = ex.execute(c, ++ts);
        assertEquals(expected, o.rejection(), c.toString());
        assertTrue(o.events().isEmpty());
        assertEquals(before, ex.fingerprint(), "a refusal changes nothing");
    }

    private static Event.MarginStopOut stopOut(Outcome o) {
        return (Event.MarginStopOut) o.events().stream()
                .filter(e -> e instanceof Event.MarginStopOut).findFirst().orElseThrow();
    }

    /** One trade of 1 FX0 at {@code price} between the maker and the taker. */
    private Outcome trade(long price) {
        place("maker", SELL, price, 1);
        return place("taker", BUY, price, 1);
    }

    private Outcome place(String account, Order.Side side, long price, long qty) {
        return run(new Command.PlaceOrder(account, I, side, LIMIT, price, qty, null));
    }

    private Outcome run(Command c) {
        Outcome o = ex.execute(c, ++ts);
        assertTrue(o.accepted(), c + " → " + o.rejection());
        return o;
    }
}
