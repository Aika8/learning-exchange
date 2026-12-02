package bots;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import application.ExchangeService;
import application.InMemoryJournal;
import application.ManualClock;
import engine.Instrument;
import engine.Order;
import engine.OrderView;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** ADR-0041: in the first quarter of a sim day the market maker quotes K× wider and 1/K the size. */
class DawnLiquidityTest {

    private static MarketView view(boolean dawn, long baseTotal) {
        return new MarketView("X", null, null, null, 10_000, List.of(), baseTotal, 1_000_000, baseTotal, List.of(), null, 0,
                dawn);
    }

    private static List<Intent.Place> places(List<Intent> intents) {
        return intents.stream().filter(i -> i instanceof Intent.Place).map(i -> (Intent.Place) i).toList();
    }

    @Test
    void dawnIsTheFirstQuarterOfEachDayCountedFromTheEpoch() {
        long day = 60_000;
        for (long epoch : new long[] {0, 1_234, 987_654_321}) {
            for (int d = 0; d < 5; d++) {
                long start = epoch + d * day;
                assertTrue(DayPhase.isDawn(start, epoch, day));
                assertTrue(DayPhase.isDawn(start + day / 4 - 1, epoch, day));
                assertFalse(DayPhase.isDawn(start + day / 4, epoch, day));
                assertFalse(DayPhase.isDawn(start + day - 1, epoch, day));
            }
        }
        assertFalse(DayPhase.isDawn(5, 0, 0));
    }

    @Test
    void atDawnTheMakerQuotesKTimesWiderAndOneKthTheSizeForAnySeed() {
        for (int k : new int[] {1, 2, 3, 5}) {
            MarketMaker mm = new MarketMaker(10, 5, 6, 12, 100, 0.5, k);
            for (long seed = 0; seed < 200; seed++) {
                Random dayRandom = new Random(seed);
                Random dawnRandom = new Random(seed);
                List<Intent.Place> day = places(mm.decide(view(false, 140), dayRandom));
                List<Intent.Place> dawn = places(mm.decide(view(true, 140), dawnRandom));
                assertEquals(day.size(), dawn.size());
                // the same random draws in the same order: the streams stay in step
                assertEquals(dayRandom.nextLong(), dawnRandom.nextLong(), "seed " + seed);
                long centre = 10_000 - Math.round((140 - 100) * 0.5);
                for (int i = 0; i < day.size(); i++) {
                    Intent.Place a = day.get(i);
                    Intent.Place b = dawn.get(i);
                    assertEquals(a.side(), b.side());
                    long dayOff = Math.abs(a.price() - centre);
                    long dawnOff = Math.abs(b.price() - centre);
                    assertEquals(dayOff + (k - 1) * 10, dawnOff, "seed " + seed + " level " + i);
                    assertEquals(Math.max(1, a.qty() / k), b.qty(), "seed " + seed + " level " + i);
                }
                if (k == 1) {
                    assertEquals(day, dawn);
                }
            }
        }
    }

    @Test
    void dawnFactorComesFromBotsYamlWithDefaultThree() {
        String bots = "markets:\n  - instrument: SILK-SPARK\n    fairValue: { start: 10000 }\n"
                + "    bots:\n      - { name: mm, strategy: market-maker, params: { halfSpread: 10 } }\n";
        BotConfig absent = BotFactory.parse(new StringReader("seed: 1\n" + bots));
        assertEquals(3, absent.dawnFactor());
        BotConfig off = BotFactory.parse(new StringReader("seed: 1\ndawnFactor: 1\n" + bots));
        assertEquals(1, off.dawnFactor());
        assertThrows(IllegalArgumentException.class, () -> BotFactory.parse(new StringReader("dawnFactor: 0\n" + bots)));
        BotConfig.BotSpec spec = absent.market().bots().getFirst();
        assertEquals(5, ((MarketMaker) BotFactory.strategy(spec, 5)).dawnFactor());
    }

    @Test
    void onTheExchangeTheMakersBookIsWideAndThinAtDawnAndNormalInTheDay() throws Exception {
        for (long seed : new long[] {1, 42, 777}) {
            String yaml = "seed: " + seed + "\ndawnFactor: 3\nmarkets:\n  - instrument: SILK-SPARK\n"
                    + "    fairValue: { start: 10000, volatilityBps: 2, floor: 100 }\n"
                    + "    bots:\n      - name: mm\n        strategy: market-maker\n"
                    + "        capital: { SPARK: 100000000, SILK: 10000 }\n"
                    + "        params: { halfSpread: 10, step: 5, levels: 3, qty: 12, targetBase: 10000, skewPerUnit: 0 }\n";
            InMemoryJournal journal = new InMemoryJournal();
            ManualClock clock = new ManualClock(5_000);
            List<long[]> dawnQuotes = new ArrayList<>();
            List<long[]> dayQuotes = new ArrayList<>();
            try (ExchangeService s = new ExchangeService(Instrument.ALL, journal, clock, Map.of("SPARK", 1_000_000L))) {
                BotRunner runner = BotFactory.runner(BotFactory.parse(new StringReader(yaml)), s, clock);
                s.runEconomy(); // publishes the economy's epoch, as the timer does at start
                long epoch = runner.world().epoch().orElseThrow();
                long day = s.savingsProduct().dayMillis();
                String mm = runner.bots().getFirst().accountId();
                for (int i = 0; i < 80; i++) { // two days in steps of 1/40 day
                    clock.advance(day / 40);
                    s.runEconomy();
                    runner.tick();
                    List<OrderView> mine = s.orders(mm, true, 200);
                    long bid = mine.stream().filter(o -> o.side() == Order.Side.BUY).mapToLong(OrderView::price).max().orElse(0);
                    long ask = mine.stream().filter(o -> o.side() == Order.Side.SELL).mapToLong(OrderView::price).min().orElse(0);
                    long maxQty = mine.stream().mapToLong(OrderView::qty).max().orElse(0);
                    if (bid == 0 || ask == 0) {
                        continue;
                    }
                    long[] q = {ask - bid, maxQty};
                    (DayPhase.isDawn(clock.now(), epoch, day) ? dawnQuotes : dayQuotes).add(q);
                }
            }
            assertTrue(dawnQuotes.size() >= 10, "seed " + seed + ": dawn ticks " + dawnQuotes.size());
            assertTrue(dayQuotes.size() >= 30, "seed " + seed + ": day ticks " + dayQuotes.size());
            // day: 2 × halfSpread + jitter (0–2 each side); dawn: 2 × 3 × halfSpread + jitter
            dayQuotes.forEach(q -> assertTrue(q[0] >= 20 && q[0] <= 24, "seed " + seed + " day spread " + q[0]));
            dawnQuotes.forEach(q -> assertTrue(q[0] >= 60 && q[0] <= 64, "seed " + seed + " dawn spread " + q[0]));
            // day sizes are 12 − 3 + [0, 6) = 9..14; at dawn a third of that, 3..4
            dayQuotes.forEach(q -> assertTrue(q[1] >= 9 && q[1] <= 14, "seed " + seed + " day size " + q[1]));
            dawnQuotes.forEach(q -> assertTrue(q[1] >= 3 && q[1] <= 4, "seed " + seed + " dawn size " + q[1]));
        }
    }
}
