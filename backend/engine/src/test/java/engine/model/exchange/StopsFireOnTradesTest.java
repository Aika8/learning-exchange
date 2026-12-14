package engine.model.exchange;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import engine.Conditional;
import engine.Event;
import engine.Order;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Intent 02, invariant 5: a conditional order watches the last <b>trade</b> price, never book quotes and never a
 * reference price moved without a trade ({@code ReferencePriceAdjusted} at an ex-dividend date, M2c). Journal-only:
 * every batch (the events of one command) is checked on its own.
 */
class StopsFireOnTradesTest {

    private static final int SEEDS = 100;
    private static final int STEPS = 300;

    @Test
    void stopsFireOnlyOnAnEarlierTradeOfTheSameCommand() {
        int triggered = 0;
        int stopsChecked = 0;
        int adjustedWhileStopsWaited = 0;
        for (long seed = 1; seed <= SEEDS; seed++) {
            FlowGen.Flow flow = FlowGen.run(seed, STEPS, false, null);
            Map<Long, Event.ConditionalPlaced> placed = new HashMap<>();
            Set<Long> live = new HashSet<>();
            for (int b = 0; b < flow.batches().size(); b++) {
                List<Event> batch = flow.batches().get(b);
                String where = "seed " + seed + ", step " + b;
                Map<String, Set<Long>> tradePrices = new HashMap<>();
                boolean refAdjustedUnderStop = false;
                for (Event e : batch) {
                    switch (e) {
                        case Event.ConditionalPlaced p -> {
                            placed.put(p.conditionalId(), p);
                            live.add(p.conditionalId());
                        }
                        case Event.ConditionalCancelled c -> live.remove(c.conditionalId());
                        case Event.TradeExecuted t ->
                                tradePrices.computeIfAbsent(t.instrument(), k -> new HashSet<>()).add(t.price());
                        case Event.ReferencePriceAdjusted r -> {
                            for (long id : live) {
                                Event.ConditionalPlaced p = placed.get(id);
                                if (p.instrument().equals(r.instrument()) && isStop(p.kind())) {
                                    refAdjustedUnderStop = true;
                                }
                            }
                        }
                        case Event.ConditionalArmed a -> {
                            Event.ConditionalPlaced p = placed.get(a.conditionalId());
                            assertNotNull(p, where + ": armed without being placed: " + a);
                            assertTradedEarlier(tradePrices, p, a.lastPrice(), where + ": " + a);
                        }
                        case Event.ConditionalTriggered t -> {
                            Event.ConditionalPlaced p = placed.get(t.conditionalId());
                            assertNotNull(p, where + ": triggered without being placed: " + t);
                            assertTradedEarlier(tradePrices, p, t.lastPrice(), where + ": " + t);
                            if (isStop(p.kind())) {
                                boolean hit = p.side() == Order.Side.SELL
                                        ? t.lastPrice() <= p.triggerPrice()
                                        : t.lastPrice() >= p.triggerPrice();
                                assertTrue(hit, where + ": stop condition does not hold at " + t.lastPrice() + " for " + p);
                                stopsChecked++;
                            }
                            live.remove(t.conditionalId());
                            triggered++;
                        }
                        default -> { }
                    }
                }
                if (refAdjustedUnderStop) {
                    adjustedWhileStopsWaited++;
                }
            }
        }
        assertTrue(triggered > 0, "the flows fire some conditionals");
        assertTrue(stopsChecked > 0, "the flows fire some stops");
        assertTrue(adjustedWhileStopsWaited > 0, "ex-dividend adjustments are seen while stops wait");
    }

    @Test
    void aBatchWithoutTradesNeitherArmsNorTriggers() {
        for (long seed = 1; seed <= SEEDS; seed++) {
            FlowGen.Flow flow = FlowGen.run(seed, STEPS, false, null);
            for (int b = 0; b < flow.batches().size(); b++) {
                List<Event> batch = flow.batches().get(b);
                if (batch.stream().anyMatch(e -> e instanceof Event.TradeExecuted)) {
                    continue;
                }
                long fired = batch.stream()
                        .filter(e -> e instanceof Event.ConditionalArmed || e instanceof Event.ConditionalTriggered)
                        .count();
                assertEquals(0, fired, "seed " + seed + ", step " + b + ": no trade, yet " + batch);
            }
        }
    }

    private static boolean isStop(Conditional.Kind kind) {
        return kind == Conditional.Kind.STOP_LIMIT || kind == Conditional.Kind.STOP_MARKET;
    }

    private static void assertTradedEarlier(Map<String, Set<Long>> tradePrices, Event.ConditionalPlaced p, long price,
                                            String what) {
        assertTrue(tradePrices.getOrDefault(p.instrument(), Set.of()).contains(price),
                what + " fired at " + price + " but no earlier trade of " + p.instrument() + " in this batch had that price");
    }
}
