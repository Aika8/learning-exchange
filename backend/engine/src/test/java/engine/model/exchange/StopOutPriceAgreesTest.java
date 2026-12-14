package engine.model.exchange;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import engine.Command;
import engine.Event;
import engine.Exchange;
import engine.MarginView;
import engine.Order;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Intent 02, invariant 6, seen from both sides. The player is shown {@link MarginView#stopOutPrice()}; the margin
 * monitor in {@code Exchange.drain} decides on equity at each trade price. The two compute the same rule two ways, so
 * over random flows they must agree: a trade through the shown price stops the position out, and a stop-out only
 * follows such a trade.
 */
class StopOutPriceAgreesTest {

    private static final int SEEDS = 100;
    private static final int STEPS = 300;

    /** An OPEN position as the player saw it just before a command. */
    private record Seen(long id, String instrument, Order.Side side, Long stopOutPrice) {}

    @Test
    void aStopOutHappensExactlyWhenATradeCrossesTheShownPrice() {
        int[] stopOuts = {0};
        int[] crossings = {0};
        for (long seed = 1; seed <= SEEDS; seed++) {
            long sd = seed;
            List<Seen> open = new ArrayList<>();
            FlowGen.run(seed, STEPS, false, new FlowGen.Hook() {
                @Override
                public void before(Exchange ex, Command c) {
                    open.clear();
                    for (String person : FlowGen.PEOPLE) {
                        for (MarginView v : ex.positionsOf(person, Integer.MAX_VALUE)) {
                            if (v.status() == MarginView.Status.OPEN) {
                                open.add(new Seen(v.positionId(), v.instrument(), v.side(), v.stopOutPrice()));
                            }
                        }
                    }
                }

                @Override
                public void after(Exchange ex, FlowGen.Step s) {
                    List<Event> batch = s.outcome().events();
                    for (Seen p : open) {
                        MarginView now = ex.position(p.id()).orElseThrow();
                        if ("CLOSED".equals(now.closeReason())) {
                            continue; // closed by its owner, not a stop-out
                        }
                        String where = "seed " + sd + ", step " + s.index() + ", " + s.command() + ", position " + p;
                        int crossing = firstCrossing(batch, p);
                        int stopOut = stopOutIndex(batch, p.id());
                        if (crossing >= 0) {
                            crossings[0]++;
                            assertNotEquals(MarginView.Status.OPEN, now.status(),
                                    "a trade crossed the stop-out price but the position is still OPEN: " + where
                                            + ", batch " + batch);
                        }
                        if (stopOut >= 0) {
                            stopOuts[0]++;
                            assertNotNull(p.stopOutPrice(), "stopped out with no stop-out price shown: " + where);
                            assertTrue(crossing >= 0 && crossing < stopOut,
                                    "stopped out without an earlier trade through the stop-out price: " + where
                                            + ", batch " + batch);
                        }
                    }
                }
            });
        }
        System.out.println("StopOutPriceAgreesTest over " + SEEDS + " seeds x " + STEPS + " steps: " + stopOuts[0]
                + " stop-outs, " + crossings[0] + " crossings");
        assertTrue(stopOuts[0] > 20, "the property is nearly vacuous: only " + stopOuts[0] + " stop-outs");
    }

    /** Index of the first trade on the position's instrument at or through its stop-out price, or -1. */
    private static int firstCrossing(List<Event> batch, Seen p) {
        if (p.stopOutPrice() == null) {
            return -1;
        }
        long limit = p.stopOutPrice();
        for (int i = 0; i < batch.size(); i++) {
            if (batch.get(i) instanceof Event.TradeExecuted t && t.instrument().equals(p.instrument())
                    && (p.side() == Order.Side.BUY ? t.price() <= limit : t.price() >= limit)) {
                return i;
            }
        }
        return -1;
    }

    private static int stopOutIndex(List<Event> batch, long positionId) {
        for (int i = 0; i < batch.size(); i++) {
            if (batch.get(i) instanceof Event.MarginStopOut m && m.positionId() == positionId) {
                return i;
            }
        }
        return -1;
    }
}
