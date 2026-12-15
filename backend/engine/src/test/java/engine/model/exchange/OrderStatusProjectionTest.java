package engine.model.exchange;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import engine.Event;
import engine.Exchange;
import engine.OrderView;
import java.util.EnumMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * ADR-0005 read side: clients rebuild "my orders" from events. After every step of every seeded flow, each order
 * ever accepted must look the same in {@link OrderStatusProjection} (built from the events alone) as in
 * {@link Exchange#order(long)}: account, instrument, side, type, price, qty, filled and status. A difference means an
 * order changed without an event that says so.
 */
class OrderStatusProjectionTest {

    private static final int SEEDS = 100;
    private static final int STEPS = 300;

    @Test
    void everyOrderStatusFollowsFromTheEvents() {
        Map<OrderView.Status, Integer> seen = new EnumMap<>(OrderView.Status.class);
        for (long seed = 1; seed <= SEEDS; seed++) {
            long s = seed;
            OrderStatusProjection projection = new OrderStatusProjection();
            Exchange[] last = new Exchange[1];
            FlowGen.run(seed, STEPS, false, new FlowGen.Hook() {
                @Override
                public void after(Exchange ex, FlowGen.Step step) {
                    for (Event e : step.outcome().events()) {
                        projection.apply(e);
                    }
                    compare(ex, projection, "seed " + s + " step " + step.index() + " (" + step.command() + ")");
                    last[0] = ex;
                }
            });
            for (long id : projection.ids()) {
                seen.merge(last[0].order(id).orElseThrow().status(), 1, Integer::sum);
            }
        }
        for (OrderView.Status status : OrderView.Status.values()) {
            assertTrue(seen.getOrDefault(status, 0) > 0, "flows too thin, no order ends " + status + ": " + seen);
        }
    }

    private static void compare(Exchange ex, OrderStatusProjection projection, String where) {
        for (long id : projection.ids()) {
            OrderStatusProjection.Projected p = projection.order(id).orElseThrow();
            OrderView v = ex.order(id).orElseThrow(() -> new AssertionError(where + ": engine lost order " + id));
            String what = where + ": order " + id;
            assertEquals(v.account(), p.account(), what + " account");
            assertEquals(v.instrument(), p.instrument(), what + " instrument");
            assertEquals(v.side(), p.side(), what + " side");
            assertEquals(v.type(), p.type(), what + " type");
            assertEquals(v.price(), p.price(), what + " price");
            assertEquals(v.qty(), p.qty(), what + " qty");
            assertEquals(v.filledQty(), p.filledQty(), what + " filled");
            assertEquals(v.status(), p.status(), what + " status");
        }
    }
}
