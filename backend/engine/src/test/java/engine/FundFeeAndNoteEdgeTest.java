package engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Edges of fund fees and trade-journal notes (M2c, ADR-0022): zero fees, refusals, reserved cash, replayed notes. */
class FundFeeAndNoteEdgeTest {

    private static final String FUND = "IDX-SPARK";
    private static final String CUSTODY = "fund-idx";
    private static final String MANAGER = "manager-idx";

    private final Exchange ex = new Exchange(Instrument.ALL);
    private final List<Event> journal = new ArrayList<>();
    private long ts;

    private Outcome ok(Command c) {
        Outcome o = ex.execute(c, ++ts);
        assertTrue(o.accepted(), () -> c + " -> " + o.rejection());
        journal.addAll(o.events());
        return o;
    }

    private void refusedWithoutChange(Command c, Rejection expected) {
        String before = ex.fingerprint();
        Outcome o = ex.execute(c, ++ts);
        assertEquals(expected, o.rejection(), c::toString);
        assertTrue(o.events().isEmpty());
        assertEquals(before, ex.fingerprint(), () -> c + " changed state");
    }

    private void custodyWithCash(long amount) {
        ok(new Command.OpenAccount(CUSTODY, CUSTODY));
        ok(new Command.Deposit(CUSTODY, "SPARK", amount));
    }

    private static Command.ChargeFundFee fee(String custody, long amount, int days) {
        return new Command.ChargeFundFee(FUND, custody, MANAGER, "SPARK", amount, days, 100_000, 100_000);
    }

    @Test
    void aZeroFeeIsJournalledMovesNoMoneyAndOpensTheManagerAlsoOnReplay() {
        custodyWithCash(1_000);
        assertFalse(ex.hasAccount(MANAGER));
        Outcome o = ok(fee(CUSTODY, 0, 1));
        assertEquals(new Event.FundFeeCharged(ts, FUND, CUSTODY, MANAGER, "SPARK", 0, 1, 100_000, 100_000),
                o.events().getFirst());
        assertTrue(ex.hasAccount(MANAGER));
        assertEquals(1_000, ex.ledger().available(CUSTODY, "SPARK"));
        assertEquals(0, ex.ledger().available(MANAGER, "SPARK"));
        Exchange replayed = Exchange.replay(Instrument.ALL, journal);
        assertTrue(replayed.hasAccount(MANAGER));
        assertEquals(ex.fingerprint(), replayed.fingerprint());
    }

    @Test
    void anUnknownCustodyIsRefusedAndChangesNothing() {
        custodyWithCash(1_000);
        refusedWithoutChange(fee("no-such-custody", 10, 1), Rejection.INVALID_AMOUNT);
        assertFalse(ex.hasAccount(MANAGER));
    }

    @Test
    void zeroDaysIsRefusedAndChangesNothing() {
        custodyWithCash(1_000);
        refusedWithoutChange(fee(CUSTODY, 10, 0), Rejection.INVALID_AMOUNT);
        assertFalse(ex.hasAccount(MANAGER));
    }

    @Test
    void aFeeAboveTheAvailableCashIsRefusedAndChangesNothing() {
        custodyWithCash(1_000);
        refusedWithoutChange(fee(CUSTODY, 1_001, 1), Rejection.INSUFFICIENT_FUNDS);
        assertFalse(ex.hasAccount(MANAGER));
    }

    @Test
    void theCustodysReservedCashIsNotUsedForTheFee() {
        custodyWithCash(30_000);
        // a resting buy reserves 2 x 100.00 = 20_000 of the custody's cash; 10_000 stays available
        ok(new Command.PlaceOrder(CUSTODY, "SILK-SPARK", Order.Side.BUY, Order.Type.LIMIT, 10_000, 2, null));
        long reserved = ex.ledger().reserved(CUSTODY, "SPARK");
        long available = ex.ledger().available(CUSTODY, "SPARK");
        assertTrue(reserved > 0);
        refusedWithoutChange(fee(CUSTODY, available + 1, 1), Rejection.INSUFFICIENT_FUNDS);
        ok(fee(CUSTODY, available, 1));
        assertEquals(0, ex.ledger().available(CUSTODY, "SPARK"));
        assertEquals(reserved, ex.ledger().reserved(CUSTODY, "SPARK"));
        assertEquals(available, ex.ledger().available(MANAGER, "SPARK"));
    }

    private long sellOrder() {
        for (String a : List.of("a", "b")) {
            ok(new Command.OpenAccount(a, a));
        }
        ok(new Command.Deposit("a", "SILK", 10));
        ok(new Command.Deposit("b", "SPARK", 10_000_000));
        return ok(new Command.PlaceOrder("a", "SILK-SPARK", Order.Side.SELL, Order.Type.LIMIT, 10_000, 2, null)).orderId();
    }

    @Test
    void aNoteOnAnotherOwnersOrderIsRefused() {
        long id = sellOrder();
        refusedWithoutChange(new Command.AnnotateOrder("b", id, "x", null, null, 0), Rejection.NOT_OWNER);
    }

    @Test
    void aNegativePlannedRiskIsRefused() {
        long id = sellOrder();
        refusedWithoutChange(new Command.AnnotateOrder("a", id, "x", null, null, -1), Rejection.INVALID_AMOUNT);
        ok(new Command.AnnotateOrder("a", id, "x", null, null, 0)); // the refusal did not use up the one note
    }

    @Test
    void aNoteOnACancelledOrderIsAllowed() {
        long id = sellOrder();
        ok(new Command.CancelOrder("a", id));
        ok(new Command.AnnotateOrder("a", id, "changed my mind", "RANGE", "CALM", 0));
    }

    @Test
    void aNoteOnAFilledOrderIsAllowed() {
        long id = sellOrder();
        ok(new Command.PlaceOrder("b", "SILK-SPARK", Order.Side.BUY, Order.Type.MARKET, 0, 2, null));
        assertEquals(0, ex.ledger().reserved("a", "SILK"));
        ok(new Command.AnnotateOrder("a", id, "took profit", "TREND_UP", "CALM", 100));
    }

    @Test
    void aSecondNoteIsRefusedAlsoAfterReplay() {
        long id = sellOrder();
        ok(new Command.AnnotateOrder("a", id, "first", null, null, 0));
        Command second = new Command.AnnotateOrder("a", id, "second", null, null, 0);
        refusedWithoutChange(second, Rejection.ALREADY_ANNOTATED);
        Exchange replayed = Exchange.replay(Instrument.ALL, journal);
        assertEquals(ex.fingerprint(), replayed.fingerprint());
        Outcome o = replayed.execute(second, ++ts);
        assertEquals(Rejection.ALREADY_ANNOTATED, o.rejection());
        assertTrue(o.events().isEmpty());
    }
}
