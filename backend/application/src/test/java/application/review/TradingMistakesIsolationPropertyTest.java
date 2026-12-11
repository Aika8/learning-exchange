package application.review;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import application.review.TradingMistakes.Code;
import application.review.TradingMistakes.Mistake;
import application.review.TradingMistakes.Quote;
import engine.Accounts;
import engine.Conditional;
import engine.Event;
import engine.Instrument;
import engine.Order;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;

/**
 * LE-317: another account's events never change the person's mistakes. A random but valid journal for {@code me}
 * (buys and sells against a market maker, stop conditionals that wait, get cancelled or fire, notes, consensus reports)
 * is interleaved with a random journal for {@code other} (its own orders, trades with the market maker, losses,
 * conditionals). B1 reads the market's price, which every trade moves, so with {@code other} on the same instruments
 * it is compared without B1; with {@code other} only on instruments {@code me} never touches, the whole list must be
 * equal (DECISIONS.md, LE-317).
 */
class TradingMistakesIsolationPropertyTest {

    private static final String ME = "me";
    private static final String OTHER = "other";
    private static final String MM = "mm";
    private static final long MIN = TradingMistakes.SIM_MINUTE;
    private static final long DAY = 60_000;
    private static final long FROM = 100 * MIN;
    private static final long TO = 700 * MIN;
    private static final long END = 760 * MIN; // the journal runs on past the session: those events must not count
    private static final List<String> MINE = List.of("SILK-SPARK", "AMBER-SPARK", "FORGE-SPARK");
    private static final List<String> THEIRS_ONLY = List.of("IDX-SPARK", "HBND-SPARK");

    @Property(tries = 200)
    void anotherAccountNeverChangesMine(@ForAll long seed) {
        Random rnd = new Random(seed);
        List<Event> market = market(new Random(rnd.nextLong()));
        List<Event> mine = journal(new Random(rnd.nextLong()), ME, MINE, 1_000_000L);
        List<Event> sharedOther = journal(new Random(rnd.nextLong()), OTHER, union(MINE, THEIRS_ONLY), 5_000_000L);
        List<Event> apartOther = journal(new Random(rnd.nextLong()), OTHER, THEIRS_ONLY, 9_000_000L);
        List<Quote> quotes = quotes(new Random(rnd.nextLong()));
        Random order = new Random(rnd.nextLong());

        List<Event> alone = merge(order, market, mine);
        List<Mistake> expected = find(alone, quotes);

        // (2) the same events give the same list twice
        assertEquals(expected, find(alone, quotes), "seed " + seed);
        assertEquals(expected, find(new ArrayList<>(alone), quotes), "seed " + seed);

        // (1) other on instruments of its own only: nothing at all changes
        assertEquals(expected, find(merge(order, alone, apartOther), quotes), "seed " + seed);
        // (1) other on my instruments too: only the market's price (B1) may move
        assertEquals(withoutB1(expected), withoutB1(find(merge(order, alone, sharedOther), quotes)), "seed " + seed);

        // (3) every finding is inside the session and on an instrument the person traded
        Set<String> traded = traded(alone);
        for (Mistake m : expected) {
            assertTrue(m.at() >= FROM && m.at() <= TO, "seed " + seed + ": " + m);
            assertTrue(traded.contains(m.instrument()), "seed " + seed + ": " + m);
        }
    }

    private static List<Mistake> find(List<Event> events, List<Quote> quotes) {
        return TradingMistakes.find(events, Instrument.ALL, ME, FROM, TO, DAY, quotes,
                TradingMistakes.afterLossWindow(DAY));
    }

    private static List<Mistake> withoutB1(List<Mistake> found) {
        return found.stream().filter(m -> m.code() != Code.B1_CHASING_A_MOVE).toList();
    }

    private static Set<String> traded(List<Event> events) {
        Set<String> out = new HashSet<>();
        for (Event e : events) {
            if (e instanceof Event.TradeExecuted t
                    && (Accounts.owner(t.buyer()).equals(ME) || Accounts.owner(t.seller()).equals(ME))) {
                out.add(t.instrument());
            }
        }
        return out;
    }

    private static List<String> union(List<String> a, List<String> b) {
        List<String> out = new ArrayList<>(a);
        out.addAll(b);
        return out;
    }

    /** Events that belong to nobody: regime changes and scheduled reports. Present in every variant. */
    private static List<Event> market(Random rnd) {
        List<Event> out = new ArrayList<>();
        String[] regimes = {"CALM", "TREND", "STORM"};
        for (long ts = rnd.nextInt(5) * MIN; ts < END; ts += (5 + rnd.nextInt(60)) * MIN) {
            if (rnd.nextBoolean()) {
                out.add(new Event.MarketRegimeChanged(ts, regimes[rnd.nextInt(regimes.length)], 10 + rnd.nextInt(50)));
            } else {
                String instrument = MINE.get(rnd.nextInt(MINE.size()));
                out.add(new Event.ConsensusPublished(ts, instrument, 1, ts + rnd.nextInt(4) * DAY + rnd.nextInt(60) * MIN,
                        1_000_000, 100_000, 50));
            }
        }
        return out;
    }

    private static List<Quote> quotes(Random rnd) {
        List<Quote> out = new ArrayList<>();
        for (int i = 0; i < 80; i++) {
            long bid = 9_000 + rnd.nextInt(2_000);
            long spread = rnd.nextInt(10) == 0 ? 50 + rnd.nextInt(200) : 1 + rnd.nextInt(20);
            out.add(new Quote(rnd.nextLong(END), MINE.get(rnd.nextInt(MINE.size())), bid, bid + spread));
        }
        return out;
    }

    /**
     * One account's journal in time order, ids from {@code firstId} so two journals never share one. Spot only and
     * long-only: a sale never exceeds what the account holds. Fees are small and random.
     */
    private static List<Event> journal(Random rnd, String account, List<String> instruments, long firstId) {
        List<Event> out = new ArrayList<>();
        long[] id = {firstId};
        Map<String, Long> held = new HashMap<>();
        Map<String, Long> price = new HashMap<>();
        instruments.forEach(i -> price.put(i, 9_000L + rnd.nextInt(2_000)));
        List<Event.ConditionalPlaced> waiting = new ArrayList<>();
        List<Long> ownOrders = new ArrayList<>();
        for (long ts = rnd.nextInt(3) * MIN; ts < END; ts += (1 + rnd.nextInt(4)) * MIN) {
            String instrument = instruments.get(rnd.nextInt(instruments.size()));
            long p = Math.max(1_000, price.get(instrument) + rnd.nextInt(601) - 300);
            price.put(instrument, p);
            long have = held.getOrDefault(instrument, 0L);
            int action = rnd.nextInt(10);
            if (action < 4 || have == 0 && action < 7) {
                long qty = 1 + rnd.nextInt(rnd.nextInt(8) == 0 ? 40 : 10);
                long mine = id[0]++;
                fill(out, ts, mine, id[0]++, id[0]++, account, instrument, Order.Side.BUY, p, qty, rnd);
                held.put(instrument, have + qty);
                ownOrders.add(mine);
            } else if (action < 7) {
                long qty = 1 + rnd.nextInt((int) Math.min(have, 30));
                long mine = id[0]++;
                fill(out, ts, mine, id[0]++, id[0]++, account, instrument, Order.Side.SELL, p, qty, rnd);
                held.put(instrument, have - qty);
                ownOrders.add(mine);
            } else if (action == 7) {
                Conditional.Kind kind = rnd.nextBoolean() ? Conditional.Kind.STOP_MARKET : Conditional.Kind.STOP_LIMIT;
                long qty = 1 + rnd.nextInt(20);
                long trigger = p - 1 - rnd.nextInt(500);
                Event.ConditionalPlaced c = new Event.ConditionalPlaced(ts, id[0]++, account, instrument, kind,
                        Order.Side.SELL, qty, trigger, kind == Conditional.Kind.STOP_LIMIT ? trigger - 10 : 0, 0, 0, 0, null);
                out.add(c);
                waiting.add(c);
            } else if (action == 8 && !waiting.isEmpty()) {
                Event.ConditionalPlaced c = waiting.remove(rnd.nextInt(waiting.size()));
                long left = held.getOrDefault(c.instrument(), 0L);
                if (rnd.nextBoolean()) {
                    out.add(new Event.ConditionalCancelled(ts, c.conditionalId(), account));
                } else if (left == 0) {
                    out.add(new Event.ConditionalTriggered(ts, c.conditionalId(), account, c.triggerPrice(), 0,
                            "INSUFFICIENT_FUNDS"));
                } else {
                    long generated = id[0]++;
                    long qty = Math.min(left, c.qty());
                    out.add(new Event.ConditionalTriggered(ts, c.conditionalId(), account, c.triggerPrice(), generated, null));
                    fill(out, ts, generated, id[0]++, id[0]++, account, c.instrument(), Order.Side.SELL, c.triggerPrice(),
                            qty, rnd);
                    held.put(c.instrument(), left - qty);
                }
            } else if (!ownOrders.isEmpty()) {
                long orderId = ownOrders.get(rnd.nextInt(ownOrders.size()));
                String why = rnd.nextBoolean() ? "breakout on volume" : " ";
                out.add(new Event.OrderAnnotated(ts, orderId, account, why, "calm", "steady", rnd.nextInt(500)));
            }
        }
        return out;
    }

    /** The account's order, the market maker's opposite order, and the trade between them, all at {@code ts}. */
    private static void fill(List<Event> out, long ts, long mine, long theirs, long tradeId, String account,
                             String instrument, Order.Side side, long price, long qty, Random rnd) {
        Order.Side opposite = side == Order.Side.BUY ? Order.Side.SELL : Order.Side.BUY;
        out.add(new Event.OrderAccepted(ts, theirs, MM, instrument, opposite, Order.Type.LIMIT, price, qty, null));
        out.add(new Event.OrderAccepted(ts, mine, account, instrument, side, Order.Type.LIMIT, price, qty, null));
        long fee = rnd.nextInt(5);
        if (side == Order.Side.BUY) {
            out.add(new Event.TradeExecuted(ts, tradeId, instrument, mine, theirs, account, MM, price, qty, side, fee, 0, 0));
        } else {
            out.add(new Event.TradeExecuted(ts, tradeId, instrument, theirs, mine, MM, account, price, qty, side, 0, fee, 0));
        }
    }

    /**
     * Two time-ordered journals into one, in time order. Each keeps its own order; at equal times the side is drawn,
     * one whole run of equal-time events at a time, so an order and its trade are never split by the other journal.
     */
    private static List<Event> merge(Random rnd, List<Event> a, List<Event> b) {
        List<Event> out = new ArrayList<>(a.size() + b.size());
        int i = 0;
        int j = 0;
        while (i < a.size() || j < b.size()) {
            boolean takeA;
            if (i == a.size()) {
                takeA = false;
            } else if (j == b.size()) {
                takeA = true;
            } else {
                long ta = a.get(i).ts();
                long tb = b.get(j).ts();
                takeA = ta < tb || ta == tb && rnd.nextBoolean();
            }
            List<Event> from = takeA ? a : b;
            int k = takeA ? i : j;
            long ts = from.get(k).ts();
            while (k < from.size() && from.get(k).ts() == ts) {
                out.add(from.get(k++));
            }
            if (takeA) {
                i = k;
            } else {
                j = k;
            }
        }
        assertTrue(isSorted(out));
        return out;
    }

    private static boolean isSorted(List<Event> events) {
        return events.stream().map(Event::ts).sorted(Comparator.naturalOrder()).toList()
                .equals(events.stream().map(Event::ts).toList());
    }
}
