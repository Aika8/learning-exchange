package engine.model.exchange;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import engine.Command;
import engine.Event;
import engine.Exchange;
import engine.Instrument;
import engine.Ledger;
import engine.MarginView;
import engine.Order;
import engine.Outcome;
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

    private static final String FX = "AMBER-SPARK";

    /**
     * The boundary itself, which random prices around 50 000 almost never hit. For each side and a range of entry
     * prices: a trade one minor unit on the safe side of the shown price leaves the position OPEN, a trade exactly at
     * it stops the position out. Some entries make the rule an equality at the shown price ({@code 2 × equity =
     * collateral}, which pins {@code <=} in the monitor), others leave a remainder (which pins the rounding direction
     * of the shown price); both kinds must occur on both sides, or the case proves nothing.
     */
    @Test
    void theShownPriceIsTheFirstTradePriceThatStopsOut() {
        for (Order.Side side : Order.Side.values()) {
            int exact = 0;
            int rounded = 0;
            for (long entry = 40_000; entry < 40_040; entry++) {
                Boundary b = new Boundary(side, entry);
                long safe = side == Order.Side.BUY ? b.shown + 1 : b.shown - 1;
                String where = side + " entered at " + entry + ", shown stop-out price " + b.shown;

                Outcome before = b.trade(safe);
                assertEquals(-1, stopOutIndex(before.events(), b.id), "stopped out one unit on the safe side: " + where);
                assertEquals(MarginView.Status.OPEN, b.status(), "not OPEN after a trade at " + safe + ": " + where);

                Outcome at = b.trade(b.shown);
                int i = stopOutIndex(at.events(), b.id);
                assertTrue(i >= 0, "no stop-out on a trade exactly at the shown price: " + where);
                Event.MarginStopOut m = (Event.MarginStopOut) at.events().get(i);
                assertEquals(b.shown, m.lastPrice(), where);
                assertTrue(2 * m.equity() <= m.collateral(), where);
                if (2 * m.equity() == m.collateral()) {
                    exact++;
                } else {
                    rounded++;
                }
            }
            assertTrue(exact > 0, side + ": no entry put 2 × equity exactly on the collateral");
            assertTrue(rounded > 0, side + ": no entry left a remainder at the shown price");
        }
    }

    /** One fresh exchange with one ×4 position of 100 AMBER opened at {@code entry}. */
    private static final class Boundary {
        private final Exchange ex = new Exchange(Instrument.ALL);
        private long ts;
        final long id;
        final long shown;

        Boundary(Order.Side side, long entry) {
            run(new Command.Deposit(Ledger.BANK_ACCOUNT, "SPARK", 1_000_000_000));
            run(new Command.Deposit(Ledger.BANK_ACCOUNT, "AMBER", 1_000_000));
            for (String a : List.of("aika", "maker", "taker")) {
                run(new Command.OpenAccount(a, a));
                run(new Command.Deposit(a, "SPARK", 100_000_000));
                run(new Command.Deposit(a, "AMBER", 10_000));
            }
            String counterparty = side == Order.Side.BUY ? "maker" : "taker";
            Order.Side other = side == Order.Side.BUY ? Order.Side.SELL : Order.Side.BUY;
            run(new Command.PlaceOrder(counterparty, FX, other, Order.Type.LIMIT, entry, 100, null));
            id = run(new Command.OpenMargin("aika", FX, side, 100, 4)).orderId();
            Long s = ex.position(id).orElseThrow().stopOutPrice();
            assertNotNull(s, "a fresh ×4 position shows a stop-out price");
            shown = s;
        }

        /** One trade of 1 AMBER at {@code price} between the maker and the taker. */
        Outcome trade(long price) {
            run(new Command.PlaceOrder("maker", FX, Order.Side.SELL, Order.Type.LIMIT, price, 1, null));
            return run(new Command.PlaceOrder("taker", FX, Order.Side.BUY, Order.Type.LIMIT, price, 1, null));
        }

        MarginView.Status status() {
            return ex.position(id).orElseThrow().status();
        }

        private Outcome run(Command c) {
            Outcome o = ex.execute(c, ++ts);
            assertTrue(o.accepted(), c + " → " + o.rejection());
            return o;
        }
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
