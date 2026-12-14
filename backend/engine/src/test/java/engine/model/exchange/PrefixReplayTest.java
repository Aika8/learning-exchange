package engine.model.exchange;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import engine.Event;
import engine.Exchange;
import engine.Instrument;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * A server that crashes replays whatever prefix of the journal reached the disk, so replaying the events of the first
 * k commands must give exactly the state after command k, at every command boundary — not only at the end of a flow
 * (intent 02, invariant 4).
 */
class PrefixReplayTest {

    private static final int SEEDS = 20;
    private static final int STEPS = 200;

    @Test
    void everyJournalPrefixReplaysToTheStateAtThatMoment() {
        long start = System.nanoTime();
        Set<Class<?>> seen = new HashSet<>();
        int boundaries = 0;
        for (long seed = 1; seed <= SEEDS; seed++) {
            FlowGen.Flow flow = FlowGen.run(seed, STEPS, true, null);
            List<Event> prefix = new ArrayList<>();
            for (int k = 0; k < flow.steps().size(); k++) {
                prefix.addAll(flow.batches().get(k));
                String replayed = Exchange.replay(Instrument.ALL, prefix).fingerprint();
                assertEquals(flow.steps().get(k).fingerprintAfter(), replayed,
                        "seed " + seed + ", replay of the events of steps 0.." + k);
                boundaries++;
            }
            for (Event e : flow.journal()) {
                seen.add(e.getClass());
            }
        }
        long millis = (System.nanoTime() - start) / 1_000_000;

        assertEquals(SEEDS * (FlowGen.SETUP_STEPS + STEPS), boundaries, "every command boundary checked");
        assertTrue(seen.size() >= 25, "prefixes cover at least 25 event classes, saw " + seen.size() + ": " + seen);
        assertTrue(millis < 60_000, "prefix replay of " + SEEDS + " seeds took " + millis + " ms");
    }
}
