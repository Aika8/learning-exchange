package engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * A valid account id is one rule, in the engine: not null, not blank, no {@link Accounts#SEPARATOR}. The engine
 * replays journals and serves the REPL, so it must not depend on the application to keep sub-account ids unique.
 */
class AccountIdTest {

    private final Exchange ex = new Exchange(List.of(Instrument.SILK_SPARK));

    @Test
    void nullIdIsRefused() {
        assertRefused(null);
    }

    @Test
    void blankIdsAreRefused() {
        assertRefused("");
        assertRefused("   ");
        assertRefused("\t");
    }

    @Test
    void anIdWithTheSubAccountSeparatorIsRefused() {
        assertRefused("x~m1");
        assertRefused("~");
        assertRefused("acc-aika~s1");
    }

    @Test
    void aRefusedIdCannotLaterClashWithAMarginSubAccount() {
        assertRefused(Accounts.marginAccount("x", 1));
        Outcome open = ex.execute(new Command.OpenAccount("x", "x"), 0);

        assertTrue(open.accepted());
        assertFalse(ex.hasAccount(Accounts.marginAccount("x", 1)));
    }

    @Test
    void anOrdinaryIdIsStillAccepted() {
        Outcome o = ex.execute(new Command.OpenAccount("acc-aika", "Aika"), 0);

        assertTrue(o.accepted());
        assertTrue(ex.hasAccount("acc-aika"));
    }

    private void assertRefused(String id) {
        Outcome o = ex.execute(new Command.OpenAccount(id, "someone"), 0);

        assertFalse(o.accepted(), "accepted id " + id);
        assertEquals(Rejection.INVALID_NAME, o.rejection());
        assertTrue(o.events().isEmpty());
        if (id != null) {
            assertFalse(ex.hasAccount(id));
        }
    }
}
