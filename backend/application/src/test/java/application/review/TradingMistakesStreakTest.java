package application.review;

import static application.review.TradingMistakes.Code.B8_SIZE_AFTER_STREAK;
import static org.junit.jupiter.api.Assertions.assertEquals;

import application.review.TradingMistakes.Mistake;
import engine.Event;
import engine.Instrument;
import engine.Order;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** B8, streak half (LE-324): a size jump right after {@link TradingMistakes#STREAK} winning sales in a row. */
class TradingMistakesStreakTest {

    private static final String ME = "me";
    private static final String MM = "mm";
    private static final String SILK = "SILK-SPARK";
    private static final long MIN = TradingMistakes.SIM_MINUTE;
    private static final long DAY = 60_000;

    private final List<Event> events = new ArrayList<>();
    private long nextId = 1;
    private long now = 1_000;

    private void buy(long ts, long qty, long price) {
        long mine = nextId++;
        long theirs = nextId++;
        events.add(new Event.OrderAccepted(ts, theirs, MM, SILK, Order.Side.SELL, Order.Type.LIMIT, price, qty, null));
        events.add(new Event.OrderAccepted(ts, mine, ME, SILK, Order.Side.BUY, Order.Type.LIMIT, price, qty, null));
        events.add(new Event.TradeExecuted(ts, nextId++, SILK, mine, theirs, ME, MM, price, qty, Order.Side.BUY, 0, 0, 0));
    }

    private void sell(long ts, long qty, long price) {
        long mine = nextId++;
        long theirs = nextId++;
        events.add(new Event.OrderAccepted(ts, theirs, MM, SILK, Order.Side.BUY, Order.Type.LIMIT, price, qty, null));
        events.add(new Event.OrderAccepted(ts, mine, ME, SILK, Order.Side.SELL, Order.Type.LIMIT, price, qty, null));
        events.add(new Event.TradeExecuted(ts, nextId++, SILK, theirs, mine, MM, ME, price, qty, Order.Side.SELL, 0, 0, 0));
    }

    /** A round trip of 10 at 10 000, sold at {@code exit}: a win above, a loss below, zero at 10 000 (no fees). */
    private void roundTrip(long exit) {
        buy(now, 10, 10_000);
        sell(now + MIN / 2, 10, exit);
        now += MIN;
    }

    private void wins(int n) {
        for (int i = 0; i < n; i++) {
            roundTrip(11_000);
        }
    }

    private List<Mistake> streakFindings() {
        return TradingMistakes.find(events, Instrument.ALL, ME, 0, 1_000 * DAY, DAY).stream()
                .filter(m -> m.code() == B8_SIZE_AFTER_STREAK)
                .toList();
    }

    @Test
    void aJumpRightAfterTheStreakIsFound() {
        wins(TradingMistakes.STREAK);
        buy(now, 20, 10_000);

        List<Mistake> found = streakFindings();
        assertEquals(1, found.size());
        Mistake m = found.getFirst();
        assertEquals(SILK, m.instrument());
        assertEquals(now, m.at());
        assertEquals("qty=20 median=10 streak=" + TradingMistakes.STREAK + " streakAgoMs=" + MIN / 2, m.detail());
    }

    @Test
    void oneWinShortOfTheStreakIsNotFound() {
        buy(now, 10, 10_000); // an earlier size, so "usual size" is known after STREAK − 1 round trips too
        now += MIN;
        wins(TradingMistakes.STREAK - 1);
        buy(now, 20, 10_000);

        assertEquals(List.of(), streakFindings());
    }

    @Test
    void aLossInBetweenResetsTheStreak() {
        wins(TradingMistakes.STREAK - 1);
        roundTrip(9_000);
        wins(TradingMistakes.STREAK - 1);
        buy(now, 20, 10_000);

        assertEquals(List.of(), streakFindings());
    }

    @Test
    void aSaleAtZeroNeitherExtendsNorResetsTheStreak() {
        wins(TradingMistakes.STREAK - 1);
        roundTrip(10_000);
        buy(now, 20, 10_000);
        assertEquals(List.of(), streakFindings(), "zero does not extend");

        roundTrip(11_000); // the STREAK-th win: the zero in between did not reset the run
        buy(now, 40, 10_000);
        List<Mistake> found = streakFindings();
        assertEquals(1, found.size());
        assertEquals(now, found.getFirst().at());
    }

    @Test
    void oneSellOrderFilledInPiecesIsOneSale() {
        for (int i = 0; i < TradingMistakes.STREAK; i++) {
            buy(now, 10, 10_000);
            now += MIN;
        }
        long mine = nextId++;
        events.add(new Event.OrderAccepted(now, mine, ME, SILK, Order.Side.SELL, Order.Type.LIMIT, 11_000,
                10L * TradingMistakes.STREAK, null));
        for (int i = 0; i < TradingMistakes.STREAK; i++) { // STREAK fills of ONE sell order, each at a profit
            long theirs = nextId++;
            events.add(new Event.OrderAccepted(now, theirs, MM, SILK, Order.Side.BUY, Order.Type.LIMIT, 11_000, 10, null));
            events.add(new Event.TradeExecuted(now, nextId++, SILK, theirs, mine, MM, ME, 11_000, 10, Order.Side.BUY, 0, 0, 0));
        }
        now += MIN;
        buy(now, 20, 10_000);

        assertEquals(List.of(), streakFindings());
    }

    @Test
    void aJumpLongAfterTheStreakIsNotFound() {
        wins(TradingMistakes.STREAK);
        buy(now + TradingMistakes.AFTER_LOSS_WINDOW + MIN, 20, 10_000);

        assertEquals(List.of(), streakFindings());
    }
}
