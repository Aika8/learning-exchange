package engine.model.exchange;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import engine.Event;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

class FlowGenTest {

    @Test
    void theSameSeedGivesTheSameCommandsAndEvents() {
        for (long seed : new long[] {1, 7, -42, Long.MAX_VALUE}) {
            FlowGen.Flow a = FlowGen.run(seed, 400);
            FlowGen.Flow b = FlowGen.run(seed, 400, false, null);
            assertEquals(a.commands(), b.commands(), "seed " + seed);
            assertEquals(a.journal(), b.journal(), "seed " + seed);
            assertEquals(a.exchange().fingerprint(), b.exchange().fingerprint(), "seed " + seed);
        }
    }

    @Test
    void stepsBatchesAndCommandsLineUp() {
        List<long[]> times = new ArrayList<>();
        int[] hooked = new int[2];
        FlowGen.Flow f = FlowGen.run(3, 200, true, new FlowGen.Hook() {
            @Override
            public void before(engine.Exchange ex, engine.Command c) {
                hooked[0]++;
            }

            @Override
            public void after(engine.Exchange ex, FlowGen.Step s) {
                hooked[1]++;
                assertEquals(ex.fingerprint(), s.fingerprintAfter());
            }
        });
        int n = FlowGen.SETUP_STEPS + 200;
        assertEquals(n, f.steps().size());
        assertEquals(n, f.batches().size());
        assertEquals(n, f.commands().size());
        assertEquals(n, hooked[0]);
        assertEquals(n, hooked[1]);
        List<Event> flat = new ArrayList<>();
        long last = Long.MIN_VALUE;
        for (int i = 0; i < n; i++) {
            FlowGen.Step s = f.steps().get(i);
            assertEquals(i, s.index());
            assertEquals(s.command(), f.commands().get(i).command());
            assertEquals(s.ts(), f.commands().get(i).ts());
            assertEquals(s.outcome().events(), f.batches().get(i));
            assertTrue(s.ts() >= last, "time never goes backwards");
            last = s.ts();
            if (i > 0) {
                assertEquals(f.steps().get(i - 1).fingerprintAfter(), s.fingerprintBefore());
            }
            flat.addAll(f.batches().get(i));
        }
        assertEquals(flat, f.journal());
        assertTrue(FlowGen.run(3, 10, false, null).steps().stream().allMatch(s -> s.fingerprintBefore() == null && s.fingerprintAfter() == null));
    }

    @Test
    void thirtySeedsCoverEveryEventTypeButClockChangedQuickly() {
        long start = System.nanoTime();
        Set<Class<?>> seen = new HashSet<>();
        for (long seed = 1; seed <= 30; seed++) {
            for (Event e : FlowGen.run(seed, 400).journal()) {
                seen.add(e.getClass());
            }
        }
        long millis = (System.nanoTime() - start) / 1_000_000;

        Set<String> missing = new TreeSet<>();
        for (Class<?> type : records(Event.class)) {
            if (type != Event.ClockChanged.class && !seen.contains(type)) {
                missing.add(type.getSimpleName());
            }
        }
        assertEquals(Set.of(), missing);
        assertTrue(millis < 20_000, "30 × 400 steps took " + millis + " ms");
    }

    private static List<Class<?>> records(Class<?> sealed) {
        List<Class<?>> out = new ArrayList<>();
        for (Class<?> c : sealed.getPermittedSubclasses()) {
            if (c.isSealed()) {
                out.addAll(records(c));
            } else {
                out.add(c);
            }
        }
        return out;
    }
}
