package engine.model.exchange;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import engine.Command;
import engine.Exchange;
import engine.Instrument;
import engine.Ledger;
import engine.Outcome;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

/**
 * The journal stores events only, so a command that is accepted but returns no events is never replayed. That is
 * correct only if it changed nothing (intent 02, invariant 4): for every such step the exchange fingerprint before
 * and after must be equal.
 */
class SilentCommandsTest {

    private static final int SEEDS = 100;
    private static final int STEPS = 300;

    static final String RETRY = "repeated idempotency key";
    static final String SAME_STATUS = "SetTradingStatus to the current status";
    static final String NOTHING_DUE = "AccrueInterest with nothing due";
    static final String ROUNDS_TO_ZERO = "AccrueInterest whose interest rounds to zero";

    @Test
    void anAcceptedCommandWithoutEventsChangesNothing() {
        Map<String, Integer> silentByClass = new TreeMap<>();
        Map<String, Integer> kinds = new TreeMap<>();
        for (long seed = 1; seed <= SEEDS; seed++) {
            Set<String> usedKeys = new HashSet<>();
            for (FlowGen.Step s : FlowGen.run(seed, STEPS, true, null).steps()) {
                String key = scopedKey(s.command());
                boolean silent = s.outcome().accepted() && s.outcome().events().isEmpty();
                if (silent) {
                    assertEquals(s.fingerprintBefore(), s.fingerprintAfter(),
                            "seed " + seed + " step " + s.index() + ": silent " + s.command() + " changed the state");
                    silentByClass.merge(s.command().getClass().getSimpleName(), 1, Integer::sum);
                    String kind = kind(s.command(), key != null && usedKeys.contains(key));
                    if (kind != null) {
                        kinds.merge(kind, 1, Integer::sum);
                    }
                }
                if (key != null && s.outcome().accepted()) {
                    usedKeys.add(key);
                }
            }
        }
        roundsToZero(kinds);
        for (String kind : new String[] {RETRY, SAME_STATUS, NOTHING_DUE, ROUNDS_TO_ZERO}) {
            assertTrue(kinds.getOrDefault(kind, 0) > 0,
                    "no silent command of kind '" + kind + "' over seeds 1.." + SEEDS + "; seen " + kinds
                            + ", by class " + silentByClass);
        }
    }

    /**
     * FlowGen never sends a silent AccrueInterest while a deposit has whole days due, so this case is built by hand:
     * a tiny deposit at a low rate whose daily interest rounds to zero. The deposit keeps its last accrual time on
     * purpose (DECISIONS.md, M2a Deposits), and nothing else may change either.
     */
    private static void roundsToZero(Map<String, Integer> kinds) {
        long day = FlowGen.DAY;
        Exchange ex = new Exchange(Instrument.ALL);
        long ts = 0;
        for (Command c : new Command[] {
                new Command.Deposit(Ledger.BANK_ACCOUNT, "SPARK", 10_000_000L),
                new Command.OpenAccount("p-tiny", "p-tiny"),
                new Command.Deposit("p-tiny", "SPARK", 1_000),
                new Command.OpenSavings("p-tiny", "SPARK", 100, 1, day)}) {
            assertTrue(ex.execute(c, ts++).accepted(), "setup " + c);
        }
        for (long days : new long[] {1, 3, 30}) {
            String before = ex.fingerprint();
            Outcome o = ex.execute(new Command.AccrueInterest(), days * day + day / 2);
            assertTrue(o.accepted() && o.events().isEmpty(), days + " days: " + o);
            assertEquals(before, ex.fingerprint(), days + " days: silent AccrueInterest changed the state");
            kinds.merge(ROUNDS_TO_ZERO, 1, Integer::sum);
        }
    }

    /** Which of the three expected silent kinds a silent step is, or {@code null} for any other. */
    private static String kind(Command c, boolean keySeenBefore) {
        if (keySeenBefore) {
            return RETRY;
        }
        return switch (c) {
            case Command.SetTradingStatus ignored -> SAME_STATUS;
            case Command.AccrueInterest ignored -> NOTHING_DUE;
            default -> null;
        };
    }

    /** The idempotency key scoped the way the exchange scopes it (kind of command and account), or {@code null}. */
    private static String scopedKey(Command c) {
        String[] k = switch (c) {
            case Command.PlaceOrder p -> new String[] {"O", p.account(), p.idempotencyKey()};
            case Command.PlaceConditional p -> new String[] {"C", p.account(), p.idempotencyKey()};
            case Command.OpenMargin p -> new String[] {"M", p.account(), p.idempotencyKey()};
            case Command.OpenSavings p -> new String[] {"S", p.account(), p.idempotencyKey()};
            default -> null;
        };
        return k == null || k[2] == null || k[2].isBlank() ? null : k[0] + "|" + k[1] + "|" + k[2];
    }
}
