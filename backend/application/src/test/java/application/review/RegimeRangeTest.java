package application.review;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import application.Atr;
import application.CandleProjection.Candle;
import engine.Event;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class RegimeRangeTest {

    static final long EPOCH = 1_000_000;
    static final long DAY = 10_000;

    /** Day 0 gives only a previous close of 10_000. Calm days swing 100, storm days 3–5 swing 400–600. */
    static List<Candle> candles() {
        List<Candle> out = new ArrayList<>();
        out.add(new Candle(EPOCH, 10_000, 10_050, 9_950, 10_000, 1));
        long[][] hlc = {
                {10_050, 9_950, 10_000},   // day 1, calm: TR 100
                {10_100, 10_000, 10_050},  // day 2, calm: TR 100
                {10_300, 9_900, 10_200},   // day 3, storm: TR 400
                {10_500, 9_800, 9_900},    // day 4, storm: TR 700
                {9_900, 9_400, 9_500},     // day 5, storm: TR 500
                {9_550, 9_450, 9_500},     // day 6, calm: TR 100
                {9_700, 9_500, 9_650},     // day 7, calm: TR 200
        };
        for (int d = 0; d < hlc.length; d++) {
            long[] x = hlc[d];
            out.add(new Candle(EPOCH + (d + 1) * DAY, x[2], x[0], x[1], x[2], 1));
        }
        return out;
    }

    static Event.MarketRegimeChanged regime(long ts, String r) {
        return new Event.MarketRegimeChanged(ts, r, r.equals("STORM") ? 250 : 100);
    }

    @Test
    void stormDaysAndCalmDaysAreAveragedSeparately() {
        List<Candle> c = candles();
        List<Event.MarketRegimeChanged> changes = List.of(
                regime(EPOCH + 5 * DAY + DAY / 2, "CALM"), // out of order on purpose
                regime(EPOCH, "CALM"),
                regime(EPOCH + 3 * DAY + DAY / 2, "STORM"));

        RegimeRange.Result r = RegimeRange.of(c, changes, EPOCH, DAY);

        long[] stormTr = new long[3];
        long[] calmTr = new long[4];
        int[] calmDays = {1, 2, 6, 7};
        for (int i = 0; i < 3; i++) {
            stormTr[i] = Atr.trueRange(c.get(3 + i), c.get(2 + i).close());
        }
        for (int i = 0; i < 4; i++) {
            calmTr[i] = Atr.trueRange(c.get(calmDays[i]), c.get(calmDays[i] - 1).close());
        }
        assertEquals(3, r.storm().days());
        assertEquals((400 + 700 + 500 + 1) / 3, r.storm().meanRange()); // 533.33 → 533
        assertEquals((Arrays.stream(stormTr).sum() * 2 + 3) / 6, r.storm().meanRange());
        assertEquals(4, r.calm().days());
        assertEquals(125, r.calm().meanRange()); // (100 + 100 + 100 + 200) / 4
        assertEquals(Arrays.stream(calmTr).sum(), 500);

        // bps of each day's previous close, then averaged: 400/10_050, 700/10_200, 500/9_900 → 398, 686, 505
        assertEquals((398 + 686 + 505 + 1) / 3, r.storm().meanRangeBps());
        // 100/10_000, 100/10_000, 100/9_500, 200/9_500 → 100, 100, 105, 211
        assertEquals((100 + 100 + 105 + 211 + 2) / 4, r.calm().meanRangeBps());
    }

    @Test
    void noStormGivesNullForTheStormSide() {
        RegimeRange.Result r = RegimeRange.of(candles(), List.of(regime(EPOCH, "CALM")), EPOCH, DAY);

        assertEquals(0, r.storm().days());
        assertNull(r.storm().meanRange());
        assertNull(r.storm().meanRangeBps());
        assertEquals(7, r.calm().days());
    }

    @Test
    void noRegimeEventsMeansCalm() {
        RegimeRange.Result r = RegimeRange.of(candles(), List.of(), EPOCH, DAY);

        assertEquals(0, r.storm().days());
        assertEquals(7, r.calm().days());
    }

    @Test
    void firstCandleOnlyGivesAPreviousClose() {
        RegimeRange.Result r = RegimeRange.of(candles().subList(0, 1), List.of(regime(EPOCH, "STORM")), EPOCH, DAY);

        assertEquals(0, r.storm().days());
        assertEquals(0, r.calm().days());
        assertNull(r.calm().meanRange());
    }

    @Test
    void aStormAtAnyMomentOfTheDayMakesItAStormDay() {
        List<Event.MarketRegimeChanged> brief = List.of(
                regime(EPOCH + 4 * DAY + 100, "STORM"), regime(EPOCH + 4 * DAY + 200, "CALM"));
        assertTrue(RegimeRange.stormDuring(brief, EPOCH + 4 * DAY, EPOCH + 5 * DAY));
        assertFalse(RegimeRange.stormDuring(brief, EPOCH + 3 * DAY, EPOCH + 4 * DAY));
        assertFalse(RegimeRange.stormDuring(brief, EPOCH + 5 * DAY, EPOCH + 6 * DAY));

        // a storm that ends exactly at a day's start does not touch that day; one that starts at the last ms does
        List<Event.MarketRegimeChanged> edges = List.of(
                regime(EPOCH, "STORM"), regime(EPOCH + DAY, "CALM"), regime(EPOCH + 3 * DAY - 1, "STORM"));
        assertTrue(RegimeRange.stormDuring(edges, EPOCH, EPOCH + DAY));
        assertFalse(RegimeRange.stormDuring(edges, EPOCH + DAY, EPOCH + 2 * DAY));
        assertTrue(RegimeRange.stormDuring(edges, EPOCH + 2 * DAY, EPOCH + 3 * DAY));
        assertTrue(RegimeRange.stormDuring(edges, EPOCH + 3 * DAY, EPOCH + 4 * DAY)); // still STORM
    }

    @Test
    void theResultHasNoDirection() {
        for (var comp : RegimeRange.Side.class.getRecordComponents()) {
            String n = comp.getName().toLowerCase();
            assertFalse(n.contains("up") || n.contains("down") || n.contains("direction"), n);
        }
    }
}
