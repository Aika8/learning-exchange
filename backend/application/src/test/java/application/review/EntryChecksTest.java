package application.review;

import static application.review.EntryChecks.Check.FALLING_KNIFE;
import static application.review.EntryChecks.Check.ILLIQUID;
import static application.review.EntryChecks.Check.LOTTERY_VOLATILITY;
import static application.review.EntryChecks.Check.PARABOLIC;
import static application.review.EntryChecks.Check.REPORT_SOON;
import static org.junit.jupiter.api.Assertions.assertEquals;

import application.CandleProjection.Candle;
import application.review.EntryChecks.Check;
import application.review.EntryChecks.Failed;
import application.review.EntryChecks.Level;
import application.review.EntryChecks.State;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Each check fires on its own case and stays quiet just below its threshold; a calm instrument fails none. */
class EntryChecksTest {

    private static final String SILK = "SILK-SPARK";
    private static final long DAY = 60_000;
    private static final long NOW = 100 * DAY;

    /** Day candles from closes: opens at the previous close, high and low one minor unit around the close. */
    private static List<Candle> candles(List<Long> closes) {
        List<Candle> out = new ArrayList<>();
        long prev = closes.getFirst();
        for (int i = 0; i < closes.size(); i++) {
            long c = closes.get(i);
            out.add(new Candle(i * DAY, prev, Math.max(prev, c) + 1, Math.min(prev, c) - 1, c, 10));
            prev = c;
        }
        return out;
    }

    /** Twenty flat days at 1000, then {@code tail}. */
    private static List<Candle> flatThen(Long... tail) {
        List<Long> closes = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            closes.add(1_000L);
        }
        closes.addAll(List.of(tail));
        return candles(closes);
    }

    private static State calm(List<Candle> candles) {
        return new State(SILK, NOW, DAY, candles, 999L, 1_001L, 2, null);
    }

    private static List<Check> checks(State s) {
        return EntryChecks.check(s).stream().map(Failed::check).toList();
    }

    @Test
    void aCalmInstrumentFailsNoCheck() {
        assertEquals(List.of(), EntryChecks.check(calm(flatThen())));
    }

    @Test
    void reportWithinTwoBankDaysIsRed() {
        State s = new State(SILK, NOW, DAY, flatThen(), 999L, 1_001L, 2, NOW + 2 * DAY);
        List<Failed> failed = EntryChecks.check(s);
        assertEquals(List.of(REPORT_SOON), failed.stream().map(Failed::check).toList());
        assertEquals(Level.RED, failed.getFirst().level());
    }

    @Test
    void reportJustPastTwoBankDaysIsNotChecked() {
        assertEquals(List.of(), checks(new State(SILK, NOW, DAY, flatThen(), 999L, 1_001L, 2, NOW + 2 * DAY + 1)));
    }

    @Test
    void reportAlreadyPastIsNotChecked() {
        assertEquals(List.of(), checks(new State(SILK, NOW, DAY, flatThen(), 999L, 1_001L, 2, NOW - 1)));
    }

    @Test
    void anEmptySideOfTheBookIsIlliquid() {
        assertEquals(List.of(ILLIQUID), checks(new State(SILK, NOW, DAY, flatThen(), null, 1_001L, 2, null)));
        assertEquals(List.of(ILLIQUID), checks(new State(SILK, NOW, DAY, flatThen(), 999L, null, 2, null)));
    }

    @Test
    void aSpreadOfThreeTimesTheUsualIsIlliquid() {
        List<Failed> failed = EntryChecks.check(new State(SILK, NOW, DAY, flatThen(), 997L, 1_003L, 2, null));
        assertEquals(List.of(ILLIQUID), failed.stream().map(Failed::check).toList());
        assertEquals(Level.RED, failed.getFirst().level());
    }

    @Test
    void aSpreadJustBelowThreeTimesTheUsualIsNotIlliquid() {
        assertEquals(List.of(), checks(new State(SILK, NOW, DAY, flatThen(), 998L, 1_003L, 2, null)));
    }

    @Test
    void risesThatGrowEveryDayAreParabolic() {
        List<Failed> failed = EntryChecks.check(calm(flatThen(1_010L, 1_030L, 1_060L)));
        assertEquals(List.of(PARABOLIC), failed.stream().map(Failed::check).toList());
        assertEquals(Level.YELLOW, failed.getFirst().level());
    }

    @Test
    void risesWhoseLastIsNotTheLargestAreNotParabolic() {
        assertEquals(List.of(), checks(calm(flatThen(1_010L, 1_040L, 1_060L))));
        assertEquals(List.of(), checks(calm(flatThen(1_010L, 1_030L, 1_050L)))); // a tie is not "the largest"
    }

    @Test
    void aTenPercentFallToTheLowestCloseIsAFallingKnife() {
        List<Failed> failed = EntryChecks.check(calm(flatThen(980L, 960L, 940L, 920L, 900L)));
        assertEquals(List.of(FALLING_KNIFE), failed.stream().map(Failed::check).toList());
        assertEquals(Level.YELLOW, failed.getFirst().level());
    }

    @Test
    void aFallJustUnderTenPercentIsNotAFallingKnife() {
        assertEquals(List.of(), checks(calm(flatThen(980L, 960L, 940L, 920L, 901L))));
    }

    @Test
    void aFallThatBouncedOffALowerCloseIsNotAFallingKnife() {
        assertEquals(List.of(), checks(calm(flatThen(980L, 960L, 880L, 920L, 900L))));
    }

    private static List<Candle> swinging(long up, long down) {
        List<Candle> out = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            out.add(new Candle(i * DAY, 1_000, 1_000 + up, 1_000 - down, 1_000, 10));
        }
        return out;
    }

    @Test
    void anAverageSwingOfTenPercentIsLotteryVolatility() {
        List<Failed> failed = EntryChecks.check(calm(swinging(50, 50)));
        assertEquals(List.of(LOTTERY_VOLATILITY), failed.stream().map(Failed::check).toList());
        assertEquals(Level.YELLOW, failed.getFirst().level());
    }

    @Test
    void anAverageSwingJustUnderTenPercentIsNotLotteryVolatility() {
        assertEquals(List.of(), checks(calm(swinging(50, 49))));
    }

    @Test
    void tooFewCandlesCheckOnlyTheBook() {
        assertEquals(List.of(), checks(calm(candles(List.of(1_000L, 1_010L)))));
        assertEquals(List.of(), checks(calm(List.of())));
    }

    @Test
    void redsComeBeforeYellows() {
        State s = new State(SILK, NOW, DAY, flatThen(1_010L, 1_030L, 1_060L), null, null, 2, NOW + DAY);
        assertEquals(List.of(REPORT_SOON, ILLIQUID, PARABOLIC), checks(s));
    }
}
