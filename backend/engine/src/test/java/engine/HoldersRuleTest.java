package engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Who counts as a holder is one rule for coupons, redemptions and dividends: everyone holding the base asset except
 * the issuer and the exchange's own accounts (fees, bank, tax). LE-395.
 */
class HoldersRuleTest {

    private static final String ISSUER = "issuer-gbnd";
    private final Exchange ex = new Exchange(Instrument.ALL);
    private final List<Event> journal = new ArrayList<>();

    private Outcome ok(Command c) {
        Outcome o = ex.execute(c, journal.size());
        assertTrue(o.accepted(), () -> c + " -> " + o.rejection());
        journal.addAll(o.events());
        return o;
    }

    private void setUp() {
        for (String a : List.of("a", ISSUER, Ledger.TAX_ACCOUNT)) {
            ok(new Command.OpenAccount(a, a));
        }
        ok(new Command.Deposit("a", "GBND", 10));
        ok(new Command.Deposit(Ledger.TAX_ACCOUNT, "GBND", 5));
        ok(new Command.Deposit(ISSUER, "SPARK", 2_500));
    }

    @Test
    void aCouponSkipsTheTaxAccountAsADividendDoes() {
        setUp();
        Outcome o = ok(new Command.Payout("GBND-SPARK", Event.PayoutKind.COUPON, ISSUER, 100));
        Event.PayoutStarted started = (Event.PayoutStarted) o.events().getFirst();
        assertEquals(10, started.units());
        assertEquals(1_000, started.total());
        assertEquals(0, ex.ledger().available(Ledger.TAX_ACCOUNT, "SPARK"));
        assertEquals(1_000, ex.ledger().available("a", "SPARK"));
        assertEquals(1_500, ex.ledger().available(ISSUER, "SPARK"));
        assertTrue(o.events().stream().noneMatch(e -> e instanceof Event.PayoutPaid p
                && p.holder().equals(Ledger.TAX_ACCOUNT)));
    }

    @Test
    void aRedemptionLeavesTheTaxAccountsUnitsAlone() {
        setUp();
        ok(new Command.Payout("GBND-SPARK", Event.PayoutKind.REDEMPTION, ISSUER, 100));
        assertEquals(5, ex.ledger().available(Ledger.TAX_ACCOUNT, "GBND"));
        assertEquals(10, ex.ledger().available(ISSUER, "GBND"));
    }
}
