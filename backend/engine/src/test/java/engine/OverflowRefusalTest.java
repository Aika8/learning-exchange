package engine;

import static engine.Order.Side.BUY;
import static engine.Order.Side.SELL;
import static engine.Order.Type.LIMIT;
import static engine.Order.Type.MARKET;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Money is {@code long} minor units: every arithmetic edge a command can reach with huge numbers is a refusal with a
 * named code — never an exception, never an event, never a state change (LE-115).
 */
class OverflowRefusalTest {

    private static final long HUGE = Long.MAX_VALUE / 2;
    private static final String ISSUER = "issuer";
    private Exchange ex;
    private long ts;

    @BeforeEach
    void setUp() {
        ex = new Exchange(Instrument.ALL);
        ok(new Command.Deposit(Ledger.BANK_ACCOUNT, "SPARK", 1_000_000_000_000L));
        ok(new Command.Deposit(Ledger.BANK_ACCOUNT, "AMBER", 1_000_000));
        for (String a : List.of("buyer", "seller", ISSUER)) {
            ok(new Command.OpenAccount(a, a));
            ok(new Command.Deposit(a, "SPARK", 1_000_000_000_000L));
        }
        ok(new Command.Deposit("seller", "SILK", 1_000));
        ok(new Command.Deposit("seller", "AMBER", 1_000));
        ok(new Command.Deposit("seller", "GBND", 10));
        ok(new Command.Deposit("buyer", "GBND", 5));
    }

    @Test
    void limitBuyWhoseNotionalOverflowsIsRefused() {
        refused(new Command.PlaceOrder("buyer", "SILK-SPARK", BUY, LIMIT, HUGE, 3, null), Rejection.INVALID_ORDER);
    }

    @Test
    void limitBuyWhoseNotionalFitsButFeeOverflowsIsRefused() {
        // price × qty fits; the fee (notional × 10 bps) and notional + fee do not
        long price = Long.MAX_VALUE / 5;
        refused(new Command.PlaceOrder("buyer", "SILK-SPARK", BUY, LIMIT, price, 1, null), Rejection.INVALID_ORDER);
        long nearMax = Long.MAX_VALUE - 1;
        refused(new Command.PlaceOrder("buyer", "SILK-SPARK", BUY, LIMIT, nearMax, 1, null), Rejection.INVALID_ORDER);
    }

    @Test
    void marketBuyWalkingHugeAsksIsRefused() {
        ok(new Command.PlaceOrder("seller", "SILK-SPARK", SELL, LIMIT, HUGE, 3, null));
        refused(new Command.PlaceOrder("buyer", "SILK-SPARK", BUY, MARKET, 0, 3, null), Rejection.INVALID_ORDER);
    }

    @Test
    void marginOpenAgainstHugeAsksIsRefused() {
        ok(new Command.PlaceOrder("seller", "AMBER-SPARK", SELL, LIMIT, HUGE, 3, null));
        refused(new Command.OpenMargin("buyer", "AMBER-SPARK", BUY, 3, 4), Rejection.INVALID_ORDER);
    }

    @Test
    void payoutWhoseTotalOverflowsIsRefused() {
        // 15 GBND held × HUGE per unit
        refused(new Command.Payout("GBND-SPARK", Event.PayoutKind.COUPON, ISSUER, HUGE), Rejection.INVALID_AMOUNT);
    }

    @Test
    void dividendThatCanNeverBePaidIsNotDeclared() {
        // 1 000 SILK held × HUGE per share overflows: refused at the ex-date, so PayDividend has nothing to throw on
        refused(new Command.DividendExDate("SILK-SPARK", ISSUER, HUGE, ts + 10, ts + 20), Rejection.INVALID_AMOUNT);
        refused(new Command.PayDividend("SILK-SPARK", 0), Rejection.NOTHING_TO_PAY);
    }

    private void ok(Command c) {
        Outcome o = ex.execute(c, ++ts);
        assertTrue(o.accepted(), () -> c + " -> " + o.rejection());
    }

    private void refused(Command c, Rejection expected) {
        String before = ex.fingerprint();
        Outcome o = ex.execute(c, ++ts);
        assertEquals(expected, o.rejection(), c::toString);
        assertEquals(List.of(), o.events());
        assertEquals(before, ex.fingerprint());
    }
}
