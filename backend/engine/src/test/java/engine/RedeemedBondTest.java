package engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * A redeemed bond is over (ADR-0021): its units went back to the issuer, so reopening its market means nothing.
 * {@code SetTradingStatus(open=true)} after {@code REDEEMED} is ignored: accepted, no event, state unchanged (LE-396).
 */
class RedeemedBondTest {

    private static final String ISSUER = "issuer-gbnd";
    private static final String BOND = "GBND-SPARK";
    private final Exchange ex = new Exchange(Instrument.ALL);
    private final List<Event> journal = new ArrayList<>();

    private Outcome ok(Command c) {
        Outcome o = ex.execute(c, journal.size());
        assertTrue(o.accepted(), () -> c + " -> " + o.rejection());
        journal.addAll(o.events());
        return o;
    }

    private void redeem() {
        for (String a : List.of("a", ISSUER)) {
            ok(new Command.OpenAccount(a, a));
        }
        ok(new Command.Deposit("a", "GBND", 10));
        ok(new Command.Deposit(ISSUER, "SPARK", 1_000));
        ok(new Command.Payout(BOND, Event.PayoutKind.REDEMPTION, ISSUER, 100));
        assertFalse(ex.isOpen(BOND));
    }

    @Test
    void reopeningARedeemedBondChangesNothingAndJournalsNothing() {
        redeem();
        String before = ex.fingerprint();
        int journalled = journal.size();

        Outcome reopen = ok(new Command.SetTradingStatus(BOND, true, "OPEN"));

        assertEquals(List.of(), reopen.events());
        assertEquals(journalled, journal.size());
        assertFalse(ex.isOpen(BOND));
        assertEquals(before, ex.fingerprint());
        assertEquals(Rejection.MARKET_CLOSED, ex.execute(new Command.PlaceOrder("a", BOND, Order.Side.BUY,
                Order.Type.LIMIT, 90_000, 1, null), journal.size()).rejection());
    }

    @Test
    void replayOfARedeemedBondWithAnIgnoredReopenGivesTheSameState() {
        redeem();
        ok(new Command.SetTradingStatus(BOND, true, "OPEN"));

        Exchange replayed = Exchange.replay(Instrument.ALL, journal);

        assertEquals(ex.fingerprint(), replayed.fingerprint());
        assertFalse(replayed.isOpen(BOND));
        assertTrue(replayed.execute(new Command.SetTradingStatus(BOND, true, "OPEN"), journal.size()).events().isEmpty(),
                "the replayed engine remembers the redemption too");
    }

    @Test
    void aHaltedBondThatWasNotRedeemedStillReopens() {
        ok(new Command.SetTradingStatus(BOND, false, "REPORT"));
        Outcome reopen = ok(new Command.SetTradingStatus(BOND, true, "OPEN"));
        assertEquals(1, reopen.events().size());
        assertTrue(ex.isOpen(BOND));
    }
}
