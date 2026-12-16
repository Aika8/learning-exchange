package engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * AUTO-20261215-6. A fund fee with no fund, or with a negative NAV or basket value, is refused with
 * {@code INVALID_AMOUNT}, journals nothing and leaves the state unchanged; a well-formed fee is still accepted.
 */
class FundFeeMalformedTest {

    private static final String CUSTODY = "fund-idx";
    private static final String MANAGER = "manager-idx";

    private final Exchange ex = new Exchange(Instrument.ALL);
    private long ts;

    FundFeeMalformedTest() {
        ok(new Command.OpenAccount(CUSTODY, CUSTODY));
        ok(new Command.Deposit(CUSTODY, "SPARK", 100_000_000));
    }

    private Outcome ok(Command c) {
        Outcome o = ex.execute(c, ++ts);
        assertTrue(o.accepted(), c + " → " + o.rejection());
        return o;
    }

    private static Command.ChargeFundFee fee(String fund, long nav, long basketValue) {
        return new Command.ChargeFundFee(fund, CUSTODY, MANAGER, "SPARK", 100, 1, nav, basketValue);
    }

    private void assertRefusedWithoutATrace(Command.ChargeFundFee c) {
        String before = ex.fingerprint();
        Outcome o = ex.execute(c, ++ts);
        assertEquals(Rejection.INVALID_AMOUNT, o.rejection(), c.toString());
        assertTrue(o.events().isEmpty(), "journalled on refusal: " + o.events());
        assertEquals(before, ex.fingerprint(), "state changed on refusal");
    }

    @Test
    void aFeeWithNoFundIsRefused() {
        assertRefusedWithoutATrace(fee(null, 1_000, 1_000));
    }

    @Test
    void aFeeWithABlankFundIsRefused() {
        assertRefusedWithoutATrace(fee("", 1_000, 1_000));
        assertRefusedWithoutATrace(fee("   ", 1_000, 1_000));
    }

    @Test
    void aFeeWithANegativeNavIsRefused() {
        assertRefusedWithoutATrace(fee("IDX-SPARK", -1, 1_000));
        assertRefusedWithoutATrace(fee("IDX-SPARK", Long.MIN_VALUE, 1_000));
    }

    @Test
    void aFeeWithANegativeBasketValueIsRefused() {
        assertRefusedWithoutATrace(fee("IDX-SPARK", 1_000, -1));
        assertRefusedWithoutATrace(fee("IDX-SPARK", 1_000, Long.MIN_VALUE));
    }

    @Test
    void aWellFormedFeeIsAccepted() {
        Outcome o = ok(fee("IDX-SPARK", 1_000, 2_000));
        Event.FundFeeCharged e = (Event.FundFeeCharged) o.events().get(0);
        assertEquals("IDX-SPARK", e.fund());
        assertEquals(1_000, e.nav());
        assertEquals(2_000, e.basketValue());
        assertTrue(ok(fee("IDX-SPARK", 0, 0)).accepted(), "nav 0 and basket 0 are allowed");
    }
}
