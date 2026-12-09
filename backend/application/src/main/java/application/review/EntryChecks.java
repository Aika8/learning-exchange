package application.review;

import application.Atr;
import application.CandleProjection;
import java.util.ArrayList;
import java.util.List;

/**
 * Checks before an entry, from the field guide's idea A6 (docs/teaching/field-guide-lessons.md): "why not" before
 * "why yes". Red checks are reasons not to enter at all; yellow ones are reasons to look twice. A pure function of the
 * {@link State} handed in: no clock, no I/O, money in minor units.
 *
 * <p>Idea A7: an empty list means "no known reason not to", never that the entry is approved or a good investment.
 * The guide's red check "a price pinned by a pending takeover" has no counterpart in the simulation and is not here
 * (DECISIONS.md, LE-301).
 */
public final class EntryChecks {

    public enum Level { RED, YELLOW }

    public enum Check {
        /** RED: a scheduled report within {@code TradingMistakes.DAYS_BEFORE_REPORT} bank days (as B2). */
        REPORT_SOON,
        /** RED: an empty side of the book, or a spread of at least {@code TradingMistakes.SPREAD_FACTOR} × usual (as B4). */
        ILLIQUID,
        /** YELLOW: the last {@code PARABOLIC_DAYS} closes each rose, and the last rise is the largest of them. */
        PARABOLIC,
        /** YELLOW: down at least {@code KNIFE_FALL_BPS} over {@code KNIFE_DAYS} days, the last close the window's lowest. */
        FALLING_KNIFE,
        /** YELLOW: Wilder ATR({@code ATR_PERIOD}) at least {@code LOTTERY_ATR_BPS} of the last close. */
        LOTTERY_VOLATILITY
    }

    /** One check that fired. {@code detail}: the numbers, key=value. */
    public record Failed(Level level, Check check, String detail) {}

    /**
     * What the checks look at.
     *
     * @param now          simulation time of the intended entry
     * @param dayMillis    one bank day in simulation milliseconds
     * @param candles      day candles, oldest first
     * @param bid          best bid, or null (an empty side)
     * @param ask          best ask, or null (an empty side)
     * @param usualSpread  the usual spread in minor units; 0 or less: unknown, only empty sides count for ILLIQUID
     * @param nextReportAt simulation time of the next scheduled report, or null
     */
    public record State(String instrument, long now, long dayMillis, List<CandleProjection.Candle> candles, Long bid,
                        Long ask, long usualSpread, Long nextReportAt) {

        public State {
            candles = List.copyOf(candles);
        }
    }

    /** PARABOLIC: this many day-over-day rises in a row (needs one more candle). */
    static final int PARABOLIC_DAYS = 3;
    /** FALLING_KNIFE: the window, in day-over-day steps (needs one more candle). */
    static final int KNIFE_DAYS = 5;
    /** FALLING_KNIFE: a fall of 10% over the window. */
    static final long KNIFE_FALL_BPS = 1_000;
    /** LOTTERY_VOLATILITY: the ATR period of the position-size helper. */
    static final int ATR_PERIOD = 14;
    /** LOTTERY_VOLATILITY: an average daily swing of 10% of the price. */
    static final long LOTTERY_ATR_BPS = 1_000;

    private EntryChecks() {
    }

    /** The checks that fired: reds first, then yellows, each in {@link Check} order. Empty: no known reason not to. */
    public static List<Failed> check(State s) {
        List<Failed> out = new ArrayList<>();
        reportSoon(s, out);
        illiquid(s, out);
        List<Long> closes = s.candles().stream().map(CandleProjection.Candle::close).toList();
        parabolic(closes, out);
        fallingKnife(closes, out);
        lotteryVolatility(s.candles(), closes, out);
        return List.copyOf(out);
    }

    private static void reportSoon(State s, List<Failed> out) {
        Long report = s.nextReportAt();
        if (report != null && s.now() < report && report - s.now() <= TradingMistakes.DAYS_BEFORE_REPORT * s.dayMillis()) {
            out.add(new Failed(Level.RED, Check.REPORT_SOON, "reportAt=" + report
                    + " daysBefore=" + Math.floorDiv(report - s.now(), s.dayMillis())));
        }
    }

    private static void illiquid(State s, List<Failed> out) {
        boolean noBid = s.bid() == null || s.bid() <= 0;
        boolean noAsk = s.ask() == null || s.ask() <= 0;
        if (noBid || noAsk) {
            out.add(new Failed(Level.RED, Check.ILLIQUID, "bid=" + s.bid() + " ask=" + s.ask()));
            return;
        }
        long spread = s.ask() - s.bid();
        if (s.usualSpread() > 0 && spread >= TradingMistakes.SPREAD_FACTOR * s.usualSpread()) {
            out.add(new Failed(Level.RED, Check.ILLIQUID, "spread=" + spread + " usual=" + s.usualSpread()));
        }
    }

    private static void parabolic(List<Long> closes, List<Failed> out) {
        int n = closes.size();
        if (n < PARABOLIC_DAYS + 1) {
            return;
        }
        long last = closes.get(n - 1) - closes.get(n - 2);
        for (int i = n - PARABOLIC_DAYS; i < n; i++) {
            long rise = closes.get(i) - closes.get(i - 1);
            if (rise <= 0 || (i < n - 1 && rise >= last)) {
                return;
            }
        }
        out.add(new Failed(Level.YELLOW, Check.PARABOLIC, "days=" + PARABOLIC_DAYS + " lastRise=" + last
                + " close=" + closes.get(n - 1)));
    }

    private static void fallingKnife(List<Long> closes, List<Failed> out) {
        int n = closes.size();
        if (n < KNIFE_DAYS + 1) {
            return;
        }
        long start = closes.get(n - 1 - KNIFE_DAYS);
        long last = closes.get(n - 1);
        if (start <= 0 || (start - last) * 10_000 < KNIFE_FALL_BPS * start) {
            return;
        }
        for (int i = n - 1 - KNIFE_DAYS; i < n - 1; i++) {
            if (closes.get(i) < last) {
                return;
            }
        }
        out.add(new Failed(Level.YELLOW, Check.FALLING_KNIFE, "from=" + start + " close=" + last
                + " fallBps=" + (start - last) * 10_000 / start + " days=" + KNIFE_DAYS));
    }

    private static void lotteryVolatility(List<CandleProjection.Candle> candles, List<Long> closes, List<Failed> out) {
        Atr.Result atr = Atr.wilder(candles, ATR_PERIOD);
        if (!atr.ready()) {
            return;
        }
        long last = closes.getLast();
        if (last > 0 && atr.atr() * 10_000 >= LOTTERY_ATR_BPS * last) {
            out.add(new Failed(Level.YELLOW, Check.LOTTERY_VOLATILITY, "atr=" + atr.atr() + " close=" + last
                    + " atrBps=" + atr.atr() * 10_000 / last));
        }
    }
}
