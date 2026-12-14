package engine.model.exchange;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import engine.Event;
import engine.Exchange;
import engine.Instrument;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * {@link Exchange#replay} re-executes decisions and checks consequences (ADR-0005; DECISIONS.md, M2a "Replay rule
 * changed"). A damaged journal must fail loudly, while clock events between commands change nothing.
 */
class TamperedJournalTest {

    private static final int SEEDS = 30;
    private static final int MIN_SEEDS_USED = 25;

    @Test
    void aChangedConsequenceFieldDiverges() {
        int used = forEachSeed(batches -> {
            for (int b = 0; b < batches.size(); b++) {
                List<Event> batch = batches.get(b);
                for (int i = 1; i < batch.size(); i++) {
                    if (batch.get(i) instanceof Event.TradeExecuted t) {
                        List<Event> changed = new ArrayList<>(batch);
                        changed.set(i, new Event.TradeExecuted(t.ts(), t.tradeId(), t.instrument(), t.buyOrderId(),
                                t.sellOrderId(), t.buyer(), t.seller(), t.price() + 1, t.qty(), t.aggressorSide(),
                                t.buyerFee(), t.sellerFee(), t.mid()));
                        return withBatch(batches, b, changed);
                    }
                }
            }
            return null;
        }, "replay diverged");
        assertTrue(used >= MIN_SEEDS_USED, "seeds used: " + used);
    }

    @Test
    void aJournalCutInsideABatchEndsTooEarly() {
        int used = forEachSeed(batches -> {
            for (int b = 0; b < batches.size(); b++) {
                List<Event> batch = batches.get(b);
                if (batch.size() >= 2) {
                    List<Event> journal = new ArrayList<>();
                    for (int k = 0; k < b; k++) {
                        journal.addAll(batches.get(k));
                    }
                    journal.addAll(batch.subList(0, batch.size() - 1));
                    return journal;
                }
            }
            return null;
        }, "journal ends before");
        assertTrue(used >= MIN_SEEDS_USED, "seeds used: " + used);
    }

    @Test
    void tradesWithoutTheirOrderAcceptedDiverge() {
        int used = forEachSeed(batches -> {
            for (int b = 0; b < batches.size(); b++) {
                List<Event> batch = batches.get(b);
                if (batch.size() >= 2 && batch.get(0) instanceof Event.OrderAccepted
                        && batch.get(1) instanceof Event.TradeExecuted) {
                    return withBatch(batches, b, batch.subList(1, batch.size()));
                }
            }
            return null;
        }, "replay diverged");
        assertTrue(used >= MIN_SEEDS_USED, "seeds used: " + used);
    }

    @Test
    void swappedConsequencesDiverge() {
        int used = forEachSeed(batches -> {
            for (int b = 0; b < batches.size(); b++) {
                List<Event> batch = batches.get(b);
                for (int i = 1; i + 1 < batch.size(); i++) {
                    if (!batch.get(i).equals(batch.get(i + 1))) {
                        List<Event> swapped = new ArrayList<>(batch);
                        swapped.set(i, batch.get(i + 1));
                        swapped.set(i + 1, batch.get(i));
                        return withBatch(batches, b, swapped);
                    }
                }
            }
            return null;
        }, "replay diverged");
        assertTrue(used >= MIN_SEEDS_USED, "seeds used: " + used);
    }

    @Test
    void clockEventsBetweenCommandsChangeNothing() {
        for (long seed = 1; seed <= SEEDS; seed++) {
            FlowGen.Flow flow = FlowGen.run(seed, 300, false, null);
            List<List<Event>> batches = flow.batches();
            List<Event> journal = new ArrayList<>();
            for (int b = 0; b < batches.size(); b++) {
                if (b > 0) {
                    journal.add(new Event.ClockChanged(flow.steps().get(b).ts(), true, 1));
                }
                journal.addAll(batches.get(b));
            }
            String untouched = Exchange.replay(Instrument.ALL, flow.journal()).fingerprint();
            assertEquals(flow.exchange().fingerprint(), untouched, "seed " + seed);
            assertEquals(untouched, Exchange.replay(Instrument.ALL, journal).fingerprint(), "seed " + seed);
        }
    }

    /**
     * Runs {@code damage} on the batches of every seed; a non-null journal it returns must make replay throw an
     * {@link IllegalStateException} whose message contains {@code message}. Returns how many seeds were used.
     */
    private static int forEachSeed(Function<List<List<Event>>, List<Event>> damage, String message) {
        int used = 0;
        for (long seed = 1; seed <= SEEDS; seed++) {
            FlowGen.Flow flow = FlowGen.run(seed, 300, false, null);
            List<Event> journal = damage.apply(flow.batches());
            if (journal == null) {
                continue;
            }
            used++;
            IllegalStateException e = assertThrows(IllegalStateException.class,
                    () -> Exchange.replay(Instrument.ALL, journal), "seed " + seed);
            assertTrue(e.getMessage().contains(message), "seed " + seed + ": " + e.getMessage());
        }
        return used;
    }

    /** The journal of all batches with batch {@code index} replaced. */
    private static List<Event> withBatch(List<List<Event>> batches, int index, List<Event> replacement) {
        List<Event> journal = new ArrayList<>();
        for (int b = 0; b < batches.size(); b++) {
            journal.addAll(b == index ? replacement : batches.get(b));
        }
        return journal;
    }
}
