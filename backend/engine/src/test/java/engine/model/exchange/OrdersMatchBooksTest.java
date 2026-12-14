package engine.model.exchange;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import engine.Event;
import engine.Exchange;
import engine.Instrument;
import engine.Order;
import engine.OrderBook;
import engine.OrderView;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

/**
 * {@link Exchange} keeps its own order states beside one {@code OrderBook} per instrument. After every step of every
 * flow they must agree: each book level holds exactly the remaining quantity and the number of the open orders at that
 * instrument, side and price, and no open order is missing from the levels. No open order is a MARKET order (intent
 * 01, invariant 4), and every order's {@code filledQty} is the sum of its trades in the journal so far and never more
 * than its {@code qty} (intent 01, invariant 7).
 */
class OrdersMatchBooksTest {

    private static final int SEEDS = 100;
    private static final int STEPS = 300;

    /** Instrument, side and price of a book level. */
    private record LevelKey(String instrument, Order.Side side, long price) {}

    private static final Comparator<LevelKey> BY_LEVEL = Comparator.comparing(LevelKey::instrument)
            .thenComparing(LevelKey::side).thenComparingLong(LevelKey::price);

    /** What the open orders add up to at one level. */
    private record Sum(long qty, int orders) {}

    @Test
    void theOrderTableAndTheBooksAgreeAfterEveryStep() {
        long checkedOpen = 0;
        long checkedTrades = 0;
        for (long seed = 1; seed <= SEEDS; seed++) {
            Checker checker = new Checker(seed);
            FlowGen.run(seed, STEPS, false, checker);
            checkedOpen += checker.openSeen;
            checkedTrades += checker.filled.size();
        }
        assertTrue(checkedOpen > 0, "no open order was ever checked against a book");
        assertTrue(checkedTrades > 0, "no traded order was ever checked against the journal");
    }

    private static final class Checker implements FlowGen.Hook {
        private final long seed;
        /** Sum of traded qty per order id, from the journal so far. */
        private final Map<Long, Long> filled = new HashMap<>();
        /** Every order id the journal has named so far. */
        private final Set<Long> known = new HashSet<>();
        long openSeen;

        Checker(long seed) {
            this.seed = seed;
        }

        @Override
        public void after(Exchange ex, FlowGen.Step s) {
            for (Event e : s.outcome().events()) {
                switch (e) {
                    case Event.OrderAccepted a -> known.add(a.orderId());
                    case Event.TradeExecuted t -> {
                        filled.merge(t.buyOrderId(), t.qty(), Long::sum);
                        filled.merge(t.sellOrderId(), t.qty(), Long::sum);
                        known.add(t.buyOrderId());
                        known.add(t.sellOrderId());
                    }
                    default -> { }
                }
            }
            String where = "seed " + seed + " step " + s.index() + " (" + s.command() + "): ";
            booksMatchOpenOrders(ex, where);
            fillsMatchJournal(ex, where);
        }

        private void booksMatchOpenOrders(Exchange ex, String where) {
            Map<LevelKey, Sum> expected = new TreeMap<>(BY_LEVEL);
            for (String account : ex.ledger().accountIds()) {
                for (OrderView o : ex.ordersOf(account, true, Integer.MAX_VALUE)) {
                    assertTrue(o.open(), where + "ordersOf(open) returned a closed order " + o);
                    assertNotEquals(Order.Type.MARKET, o.type(), where + "an open MARKET order " + o);
                    assertTrue(o.remainingQty() > 0, where + "an open order with nothing left " + o);
                    expected.merge(new LevelKey(o.instrument(), o.side(), o.price()), new Sum(o.remainingQty(), 1),
                            (x, y) -> new Sum(x.qty() + y.qty(), x.orders() + y.orders()));
                    openSeen++;
                }
            }
            Map<LevelKey, Sum> actual = new TreeMap<>(BY_LEVEL);
            for (Instrument i : ex.instruments()) {
                levels(actual, i.id(), Order.Side.BUY, ex.bids(i.id(), Integer.MAX_VALUE), where);
                levels(actual, i.id(), Order.Side.SELL, ex.asks(i.id(), Integer.MAX_VALUE), where);
            }
            assertEquals(expected, actual, where + "book levels differ from the open orders");
        }

        private static void levels(Map<LevelKey, Sum> out, String instrument, Order.Side side,
                                   List<OrderBook.Level> levels, String where) {
            for (OrderBook.Level l : levels) {
                Sum prev = out.put(new LevelKey(instrument, side, l.price()), new Sum(l.qty(), l.orders()));
                assertNull(prev, where + instrument + " " + side + " has two levels at " + l.price());
            }
        }

        private void fillsMatchJournal(Exchange ex, String where) {
            for (long id : known) {
                OrderView o = ex.order(id).orElse(null);
                assertNotNull(o, where + "the journal names order " + id + " but the exchange has none");
                assertEquals(filled.getOrDefault(id, 0L), o.filledQty(),
                        where + "filledQty of " + o + " differs from its trades in the journal");
                assertTrue(o.filledQty() <= o.qty(), where + "filled more than its qty: " + o);
            }
        }
    }
}
