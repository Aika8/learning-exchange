package engine;

import static engine.Order.Side.BUY;
import static engine.Order.Side.SELL;
import static engine.Order.Type.LIMIT;
import static engine.Order.Type.MARKET;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import org.junit.jupiter.api.Test;

/**
 * The statement's "spread paid" uses {@code TradeExecuted.mid} (DECISIONS.md, M2a "Statement"): floor((best bid +
 * best ask) / 2) of the book just before the aggressive order arrived, 0 if a side was empty. A random flow of limit
 * and market orders and cancels on SILK-SPARK only — no stops, no margin, so no cascade — checks it on every trade.
 */
class TradeMidPropertyTest {

    private static final String SILK = Instrument.SILK_SPARK.id();
    private static final List<String> ACCOUNTS = List.of("aika", "bota", "dana", "erlan", "farid");
    private static final int ORDERS = 300;

    @Property(tries = 200)
    void everyTradeCarriesTheMidOfTheBookBeforeTheOrder(@ForAll long seed) {
        Random rnd = new Random(seed);
        Exchange ex = funded();
        long ts = 100;
        List<long[]> open = new ArrayList<>(); // {account index, order id}
        int placed = 0;
        int trades = 0;
        while (placed < ORDERS) {
            ts++;
            if (!open.isEmpty() && rnd.nextInt(5) == 0) {
                long[] o = open.remove(rnd.nextInt(open.size()));
                ex.execute(new Command.CancelOrder(ACCOUNTS.get((int) o[0]), o[1]), ts);
                continue;
            }
            int who = rnd.nextInt(ACCOUNTS.size());
            Order.Side side = rnd.nextBoolean() ? BUY : SELL;
            boolean market = rnd.nextInt(4) == 0;
            long price = market ? 0 : 90 + rnd.nextInt(21);
            long qty = 1 + rnd.nextInt(30);

            long expected = midOf(ex);
            Outcome out = ex.execute(new Command.PlaceOrder(ACCOUNTS.get(who), SILK, side,
                    market ? MARKET : LIMIT, price, qty, null), ts);
            placed++;
            for (Event e : out.events()) {
                if (e instanceof Event.TradeExecuted t) {
                    trades++;
                    assertEquals(expected, t.mid(), "seed " + seed + ", order " + placed + ": " + t);
                }
            }
            if (out.accepted() && !market) {
                open.add(new long[] {who, out.orderId()});
            }
        }
        assertTrue(trades > 0, "seed " + seed + " traded nothing");
    }

    @Test
    void aMarketOrderIntoABookWithOneEmptySideHasMidZero() {
        Exchange ex = funded();
        ex.execute(new Command.PlaceOrder("aika", SILK, SELL, LIMIT, 100, 5, null), 1);
        ex.execute(new Command.PlaceOrder("bota", SILK, SELL, LIMIT, 104, 5, null), 2);
        assertTrue(ex.bids(SILK, 1).isEmpty());

        Outcome out = ex.execute(new Command.PlaceOrder("dana", SILK, BUY, MARKET, 0, 8, null), 3);

        List<Event.TradeExecuted> trades = out.events().stream()
                .filter(Event.TradeExecuted.class::isInstance).map(Event.TradeExecuted.class::cast).toList();
        assertEquals(2, trades.size(), out.events().toString());
        assertTrue(trades.stream().allMatch(t -> t.mid() == 0), trades.toString());
    }

    @Test
    void allTradesOfOneSweepShareTheMidBeforeIt() {
        Exchange ex = funded();
        ex.execute(new Command.PlaceOrder("aika", SILK, BUY, LIMIT, 95, 5, null), 1);
        ex.execute(new Command.PlaceOrder("bota", SILK, SELL, LIMIT, 100, 5, null), 2);
        ex.execute(new Command.PlaceOrder("bota", SILK, SELL, LIMIT, 103, 5, null), 3);

        Outcome out = ex.execute(new Command.PlaceOrder("dana", SILK, BUY, LIMIT, 103, 10, null), 4);

        List<Long> mids = out.events().stream().filter(Event.TradeExecuted.class::isInstance)
                .map(e -> ((Event.TradeExecuted) e).mid()).toList();
        assertEquals(List.of(97L, 97L), mids); // floor((95 + 100) / 2), though the second trade is at 103
    }

    private static long midOf(Exchange ex) {
        List<OrderBook.Level> bid = ex.bids(SILK, 1);
        List<OrderBook.Level> ask = ex.asks(SILK, 1);
        return bid.isEmpty() || ask.isEmpty() ? 0 : Math.floorDiv(bid.get(0).price() + ask.get(0).price(), 2);
    }

    private static Exchange funded() {
        Exchange ex = new Exchange(Instrument.ALL);
        for (String a : ACCOUNTS) {
            ex.execute(new Command.OpenAccount(a, a), 0);
            ex.execute(new Command.Deposit(a, "SILK", 1_000_000_000L), 0);
            ex.execute(new Command.Deposit(a, "SPARK", 1_000_000_000_000L), 0);
        }
        return ex;
    }
}
