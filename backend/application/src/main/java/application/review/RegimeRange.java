package application.review;

import application.Atr;
import application.CandleProjection;
import engine.Event;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Daily range on storm days and on calm days (field guide idea A12, docs/teaching/field-guide-lessons.md): a storm
 * widens the day's true range both ways. A pure function of day candles and the journalled regime changes: no clock,
 * no I/O. It measures how wide the days were, never which way they went: the result has no up/down field.
 *
 * <p>The true range is {@link Atr#trueRange}; this class only splits the days and averages.
 */
public final class RegimeRange {

    static final String STORM = "STORM";

    /**
     * One side (storm or calm).
     *
     * @param days        number of days on this side that have a previous close
     * @param meanRange   mean true range in quote minor units, rounded half up; null when {@code days == 0}
     * @param meanRangeBps mean of each day's true range as basis points of its previous close, rounded half up; null
     *                    when {@code days == 0}
     */
    public record Side(int days, Long meanRange, Long meanRangeBps) {}

    public record Result(Side storm, Side calm) {}

    private RegimeRange() {
    }

    /**
     * @param dayCandles    one candle per day, oldest first; the first only gives a previous close
     * @param regimeChanges regime events in any order; before the first one the regime is CALM (as
     *                      {@code EconomySchedule} publishes CALM at the epoch)
     * @param epoch         simulation time of day 0's start
     * @param dayMillis     length of a day in simulation milliseconds
     */
    public static Result of(List<CandleProjection.Candle> dayCandles, List<Event.MarketRegimeChanged> regimeChanges,
                            long epoch, long dayMillis) {
        if (dayMillis <= 0) {
            throw new IllegalArgumentException("dayMillis must be positive");
        }
        List<Event.MarketRegimeChanged> changes = new ArrayList<>(regimeChanges);
        changes.sort(Comparator.comparingLong(Event.MarketRegimeChanged::ts));
        Acc storm = new Acc();
        Acc calm = new Acc();
        for (int i = 1; i < dayCandles.size(); i++) {
            CandleProjection.Candle c = dayCandles.get(i);
            long prevClose = dayCandles.get(i - 1).close();
            long dayStart = epoch + Math.floorDiv(c.start() - epoch, dayMillis) * dayMillis;
            (stormDuring(changes, dayStart, dayStart + dayMillis) ? storm : calm).add(Atr.trueRange(c, prevClose), prevClose);
        }
        return new Result(storm.side(), calm.side());
    }

    /** True when the regime was STORM at any moment of {@code [from, to)}. */
    static boolean stormDuring(List<Event.MarketRegimeChanged> sorted, long from, long to) {
        String regime = "CALM";
        for (Event.MarketRegimeChanged r : sorted) {
            if (r.ts() >= to) {
                break;
            }
            if (r.ts() > from && STORM.equals(regime)) {
                return true; // it was STORM from `from` until this change
            }
            regime = r.regime();
            if (r.ts() >= from && STORM.equals(regime)) {
                return true;
            }
        }
        return STORM.equals(regime);
    }

    private static final class Acc {
        int days;
        long sumRange;
        long sumBps;

        void add(long trueRange, long prevClose) {
            days++;
            sumRange += trueRange;
            sumBps += prevClose > 0 ? divRound(trueRange * 10_000, prevClose) : 0;
        }

        Side side() {
            return days == 0 ? new Side(0, null, null) : new Side(days, divRound(sumRange, days), divRound(sumBps, days));
        }
    }

    private static long divRound(long a, long b) {
        return (a + b / 2) / b;
    }
}
