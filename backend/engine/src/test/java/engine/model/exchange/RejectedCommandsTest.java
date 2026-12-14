package engine.model.exchange;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import engine.Rejection;
import java.util.EnumMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Intent 02: a refused command changes nothing and is not journalled ({@link Rejection}). Replay depends on it — a
 * refused command never reaches the journal, so if it had changed state the replayed exchange would differ.
 */
class RejectedCommandsTest {

    private static final int SEEDS = 100;
    private static final int STEPS = 300;

    @Test
    void aRefusedCommandChangesNothing() {
        Map<Rejection, Integer> seen = new EnumMap<>(Rejection.class);
        for (long seed = 1; seed <= SEEDS; seed++) {
            long s = seed;
            FlowGen.run(seed, STEPS, true, new FlowGen.Hook() {
                @Override
                public void after(engine.Exchange ex, FlowGen.Step step) {
                    if (step.outcome().accepted()) {
                        return;
                    }
                    String where = "seed " + s + ", step " + step.index() + ", command " + step.command()
                            + " -> " + step.outcome().rejection();
                    assertTrue(step.outcome().events().isEmpty(), "events on refusal: " + where);
                    assertEquals(0, step.outcome().orderId(), "orderId on refusal: " + where);
                    assertEquals(step.fingerprintBefore(), step.fingerprintAfter(), "state changed on refusal: " + where);
                    seen.merge(step.outcome().rejection(), 1, Integer::sum);
                }
            });
        }
        System.out.println("RejectedCommandsTest rejections over " + SEEDS + " seeds x " + STEPS + " steps: " + seen);
        assertTrue(seen.size() >= 6, "the property is vacuous, only these rejections occurred: " + seen);
    }
}
