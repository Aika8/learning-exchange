package engine.model.exchange;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import engine.ConditionalView;
import engine.Event;
import engine.Exchange;
import engine.MarginView;
import engine.SavingsView;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * {@code Exchange.replay} executes each decision at {@code event.ts()} and the engine never reads a clock. So every
 * event of a command, cascades included, carries the time of that command; the journal never goes back in time; and
 * the times the views report for a trigger or a close are the times of the events that did it.
 */
class EventTimeTest {

    private static final int SEEDS = 100;
    private static final int STEPS = 300;

    @Test
    void everyEventCarriesTheTimeOfItsCommandAndTheJournalNeverGoesBack() {
        int events = 0;
        for (long seed = 1; seed <= SEEDS; seed++) {
            FlowGen.Flow flow = FlowGen.run(seed, STEPS, false, null);
            assertEquals(flow.steps().size(), flow.batches().size(), "seed " + seed + ": one batch per step");
            for (int s = 0; s < flow.steps().size(); s++) {
                FlowGen.Step step = flow.steps().get(s);
                for (Event e : flow.batches().get(s)) {
                    assertEquals(step.ts(), e.ts(), "seed " + seed + ", step " + s + " (" + step.command()
                            + "): event carries another time: " + e);
                    events++;
                }
            }
            List<Event> journal = flow.journal();
            for (int i = 1; i < journal.size(); i++) {
                Event prev = journal.get(i - 1);
                Event e = journal.get(i);
                assertTrue(e.ts() >= prev.ts(), "seed " + seed + ", journal index " + i
                        + ": time goes back from " + prev + " to " + e);
            }
        }
        assertTrue(events > 0, "the flows produce events");
    }

    @Test
    void viewTimesAreTheTimesOfTheEventsThatTriggeredOrClosed() {
        int triggered = 0;
        int marginClosed = 0;
        int savingsClosed = 0;
        for (long seed = 1; seed <= SEEDS; seed++) {
            FlowGen.Flow flow = FlowGen.run(seed, STEPS, false, null);
            Exchange ex = flow.exchange();
            for (int s = 0; s < flow.batches().size(); s++) {
                String where = "seed " + seed + ", step " + s + ": ";
                for (Event e : flow.batches().get(s)) {
                    switch (e) {
                        case Event.ConditionalTriggered t -> {
                            ConditionalView v = ex.conditional(t.conditionalId())
                                    .orElseGet(() -> fail(where + "no view for " + t));
                            assertEquals(Long.valueOf(t.ts()), v.triggeredTs(), where + t + " vs " + v);
                            triggered++;
                        }
                        case Event.MarginPositionClosed c -> {
                            MarginView v = ex.position(c.positionId())
                                    .orElseGet(() -> fail(where + "no view for " + c));
                            assertEquals(Long.valueOf(c.ts()), v.closedTs(), where + c + " vs " + v);
                            marginClosed++;
                        }
                        case Event.SavingsClosed c -> {
                            SavingsView v = ex.deposit(c.depositId())
                                    .orElseGet(() -> fail(where + "no view for " + c));
                            assertEquals(Long.valueOf(c.ts()), v.closedTs(), where + c + " vs " + v);
                            savingsClosed++;
                        }
                        default -> { }
                    }
                }
            }
        }
        assertTrue(triggered > 0, "the flows trigger some conditionals");
        assertTrue(marginClosed > 0, "the flows close some margin positions");
        assertTrue(savingsClosed > 0, "the flows close some savings deposits");
    }
}
