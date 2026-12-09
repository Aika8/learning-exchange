package application.review;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import application.review.StopDistance.Row;
import engine.Conditional;
import engine.Event;
import engine.Instrument;
import engine.Order;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Stops measured in day ranges, from hand-written journal events. Each market day trades at 950, 1050 and closes at
 * 1000, so every true range is 100 and ATR(14) is 100 once 15 day candles exist.
 */
class StopDistanceTest {

    private static final String ME = "me";
    private static final String MM = "mm";
    private static final String SILK = "SILK-SPARK";
    private static final long DAY = 60_000;
    private static final long SESSION_START = 14 * DAY;
    private static final long SESSION_END = 20 * DAY;

    private final List<Event> events = new ArrayList<>();
    private long nextId = 1;

    private void trade(long ts, long price) {
        events.add(new Event.TradeExecuted(ts, nextId++, SILK, nextId++, nextId++, "a", "b", price, 1, Order.Side.BUY, 0, 0, 0));
    }

    private void buy(long ts, long price) {
        long mine = nextId++;
        long theirs = nextId++;
        events.add(new Event.OrderAccepted(ts, theirs, MM, SILK, Order.Side.SELL, Order.Type.LIMIT, price, 10, null));
        events.add(new Event.OrderAccepted(ts, mine, ME, SILK, Order.Side.BUY, Order.Type.LIMIT, price, 10, null));
        events.add(new Event.TradeExecuted(ts, nextId++, SILK, mine, theirs, ME, MM, price, 10, Order.Side.BUY, 0, 0, 0));
    }

    private long stop(long ts, Conditional.Kind kind, Order.Side side, long trigger) {
        long id = nextId++;
        events.add(new Event.ConditionalPlaced(ts, id, ME, SILK, kind, side, 10, trigger,
                kind == Conditional.Kind.STOP_LIMIT ? trigger - 5 : 0, kind == Conditional.Kind.TP_SL ? 1200 : 0, 0, 0, null));
        return id;
    }

    private long fire(long ts, long conditionalId, long lastPrice) {
        long orderId = nextId++;
        events.add(new Event.ConditionalTriggered(ts, conditionalId, ME, lastPrice, orderId, null));
        return orderId;
    }

    /** Market days {@code 0 .. lastDay - 1} fully, and day {@code lastDay} up to its close, which is my entry at 1000. */
    private void historyThenEntry(int lastDay) {
        historyThenEntry(lastDay, 950, 1050);
    }

    /** The same with each day trading at {@code low} and {@code high}: ATR = high − low once ready. */
    private void historyThenEntry(int lastDay, long low, long high) {
        for (int d = 0; d < lastDay; d++) {
            trade(d * DAY + 1, low);
            trade(d * DAY + 2, high);
            trade(d * DAY + 3, 1000);
        }
        trade(lastDay * DAY + 1, low);
        trade(lastDay * DAY + 2, high);
        buy(lastDay * DAY + 3, 1000);
    }

    private List<Row> measure() {
        return StopDistance.measure(events, Instrument.ALL, ME, SESSION_START, SESSION_END, DAY);
    }

    @Test
    void stopsAtHalfOneAndTwoDayRanges() {
        historyThenEntry(14);
        stop(14 * DAY + 10, Conditional.Kind.STOP_MARKET, Order.Side.SELL, 950);
        stop(14 * DAY + 11, Conditional.Kind.STOP_LIMIT, Order.Side.SELL, 900);
        stop(14 * DAY + 12, Conditional.Kind.TP_SL, Order.Side.SELL, 800);

        List<Row> rows = measure();

        assertEquals(3, rows.size());
        for (Row r : rows) {
            assertEquals(1000L, r.reference());
            assertEquals(100L, r.atr());
            assertFalse(r.fired());
            assertFalse(r.noise());
        }
        assertEquals(50L, rows.get(0).distanceAtr100());
        assertTrue(rows.get(0).insideOneRange());
        assertEquals(100L, rows.get(1).distanceAtr100());
        assertFalse(rows.get(1).insideOneRange(), "exactly one range is not inside it");
        assertEquals(200L, rows.get(2).distanceAtr100());
        assertFalse(rows.get(2).insideOneRange());
    }

    @Test
    void stopBeforeAtrIsReadyHasNoDistance() {
        historyThenEntry(5); // six day candles: ATR(14) needs fifteen
        long id = stop(5 * DAY + 10, Conditional.Kind.STOP_MARKET, Order.Side.SELL, 950);

        List<Row> rows = StopDistance.measure(events, Instrument.ALL, ME, 0, SESSION_END, DAY);

        assertEquals(1, rows.size());
        Row r = rows.get(0);
        assertEquals(id, r.conditionalId());
        assertEquals(1000L, r.reference());
        assertNull(r.atr());
        assertNull(r.distanceAtr100());
        assertFalse(r.insideOneRange());
    }

    @Test
    void stopThatFiredAndWasCrossedBackIsNoise() {
        historyThenEntry(14);
        long id = stop(14 * DAY + 10, Conditional.Kind.STOP_MARKET, Order.Side.SELL, 950);
        trade(15 * DAY + 1, 940);
        fire(15 * DAY + 1, id, 940);
        trade(15 * DAY + 2, 1010);

        Row r = measure().get(0);

        assertEquals(50L, r.distanceAtr100());
        assertTrue(r.fired());
        assertTrue(r.noise());
    }

    @Test
    void stopThatFiredAndStayedBelowIsNotNoise() {
        historyThenEntry(14);
        long id = stop(14 * DAY + 10, Conditional.Kind.STOP_MARKET, Order.Side.SELL, 950);
        trade(15 * DAY + 1, 940);
        fire(15 * DAY + 1, id, 940);
        trade(15 * DAY + 2, 1000); // back to the entry, not above it
        trade(SESSION_END + 1, 1100); // above, but after the session

        Row r = measure().get(0);

        assertTrue(r.fired());
        assertFalse(r.noise());
    }

    @Test
    void onlyOwnSellStopsPlacedInTheSessionCount() {
        historyThenEntry(14);
        stop(13 * DAY + 10, Conditional.Kind.STOP_MARKET, Order.Side.SELL, 950); // before the session
        stop(14 * DAY + 10, Conditional.Kind.STOP_MARKET, Order.Side.BUY, 1050); // buy-side
        stop(14 * DAY + 11, Conditional.Kind.TRAILING_TP, Order.Side.SELL, 0); // no fixed stop price
        events.add(new Event.ConditionalPlaced(14 * DAY + 12, nextId++, "other", SILK, Conditional.Kind.STOP_MARKET,
                Order.Side.SELL, 10, 950, 0, 0, 0, 0, null));
        long mine = stop(14 * DAY + 13, Conditional.Kind.STOP_MARKET, Order.Side.SELL, 975);

        List<Row> rows = measure();

        assertEquals(1, rows.size());
        assertEquals(mine, rows.get(0).conditionalId());
        assertEquals(25L, rows.get(0).distanceAtr100());
    }

    @Test
    void stopWithoutAnEntryHasNoReference() {
        for (int d = 0; d <= 14; d++) {
            trade(d * DAY + 1, 950);
            trade(d * DAY + 2, 1050);
            trade(d * DAY + 3, 1000);
        }
        stop(14 * DAY + 10, Conditional.Kind.STOP_MARKET, Order.Side.SELL, 950);

        Row r = measure().get(0);

        assertNull(r.reference());
        assertEquals(100L, r.atr());
        assertNull(r.distanceAtr100());
        assertFalse(r.noise());
    }

    @Test
    void tpSlThatTookProfitDidNotFireItsStop() {
        historyThenEntry(14);
        long id = stop(14 * DAY + 10, Conditional.Kind.TP_SL, Order.Side.SELL, 900); // take-profit activation 1200
        trade(15 * DAY + 1, 1210);
        events.add(new Event.ConditionalArmed(15 * DAY + 1, id, ME, 1210));
        trade(15 * DAY + 2, 1150);
        fire(15 * DAY + 2, id, 1150); // the trailing take-profit leg
        trade(15 * DAY + 3, 1160);

        Row r = measure().get(0);

        assertEquals(100L, r.distanceAtr100());
        assertFalse(r.fired(), "a take-profit exit is not the stop firing");
        assertFalse(r.noise());
    }

    @Test
    void atrUsesOnlyTradesStrictlyBeforeTheStop() {
        historyThenEntry(14);
        trade(14 * DAY + 10, 2000); // same timestamp as the stop: would widen the day's range if counted
        stop(14 * DAY + 10, Conditional.Kind.STOP_MARKET, Order.Side.SELL, 950);

        Row r = measure().get(0);

        assertEquals(100L, r.atr());
        assertEquals(50L, r.distanceAtr100());
    }

    @Test
    void distanceIsRoundedHalfUp() {
        historyThenEntry(14, 980, 1020); // ATR 40
        stop(14 * DAY + 10, Conditional.Kind.STOP_MARKET, Order.Side.SELL, 991); //  900 / 40 =  22.5
        stop(14 * DAY + 11, Conditional.Kind.STOP_MARKET, Order.Side.SELL, 989); // 1100 / 40 =  27.5
        stop(14 * DAY + 12, Conditional.Kind.STOP_MARKET, Order.Side.SELL, 1009); // -900 / 40 = -22.5
        stop(14 * DAY + 13, Conditional.Kind.STOP_MARKET, Order.Side.SELL, 993); //  700 / 40 =  17.5
        stop(14 * DAY + 14, Conditional.Kind.STOP_MARKET, Order.Side.SELL, 995); //  500 / 40 =  12.5

        List<Row> rows = measure();

        assertEquals(40L, rows.get(0).atr());
        assertEquals(23L, rows.get(0).distanceAtr100());
        assertEquals(28L, rows.get(1).distanceAtr100());
        assertEquals(-22L, rows.get(2).distanceAtr100(), "half up is towards +infinity");
        assertEquals(18L, rows.get(3).distanceAtr100());
        assertEquals(13L, rows.get(4).distanceAtr100());
    }

    @Test
    void stopAboveTheEntryWhosePricesStayAboveItIsNotNoise() {
        historyThenEntry(14);
        trade(14 * DAY + 20, 1100);
        long id = stop(14 * DAY + 30, Conditional.Kind.STOP_MARKET, Order.Side.SELL, 1050); // raised above the entry
        trade(15 * DAY + 1, 1050);
        fire(15 * DAY + 1, id, 1050);
        trade(15 * DAY + 1, 1045); // the stop's own market sell
        trade(15 * DAY + 2, 1030); // between the reference and the trigger

        Row r = measure().get(0);

        assertTrue(r.distanceAtr100() < 0);
        assertTrue(r.fired());
        assertFalse(r.noise(), "the price never went below the entry, so it did not come back above it");
    }

    @Test
    void stopAboveTheEntryThatFellThroughItAndCameBackIsNoise() {
        historyThenEntry(14);
        trade(14 * DAY + 20, 1100);
        long id = stop(14 * DAY + 30, Conditional.Kind.STOP_MARKET, Order.Side.SELL, 1050);
        trade(15 * DAY + 1, 1050);
        fire(15 * DAY + 1, id, 1050);
        trade(15 * DAY + 2, 990); // below the entry
        trade(15 * DAY + 3, 1010); // and above it again

        assertTrue(measure().get(0).noise());
    }

    @Test
    void rejectedTriggerDidNotFire() {
        historyThenEntry(14);
        long id = stop(14 * DAY + 10, Conditional.Kind.STOP_MARKET, Order.Side.SELL, 950);
        trade(15 * DAY + 1, 940);
        events.add(new Event.ConditionalTriggered(15 * DAY + 1, id, ME, 940, 0, "insufficient position"));
        trade(15 * DAY + 2, 1010);

        Row r = measure().get(0);

        assertFalse(r.fired(), "a trigger that produced no order did not fire");
        assertFalse(r.noise());
    }

    @Test
    void triggerAtOrAfterTheSessionEndDidNotFire() {
        historyThenEntry(14);
        long atEnd = stop(14 * DAY + 10, Conditional.Kind.STOP_MARKET, Order.Side.SELL, 950);
        long after = stop(14 * DAY + 11, Conditional.Kind.STOP_MARKET, Order.Side.SELL, 940);
        fire(SESSION_END, atEnd, 940);
        fire(SESSION_END + 1, after, 930);

        List<Row> rows = measure();

        assertFalse(rows.get(0).fired());
        assertFalse(rows.get(1).fired());
    }

    @Test
    void buyFilledByAConditionalOrderIsNotTheReference() {
        historyThenEntry(14);
        long buyStop = stop(14 * DAY + 10, Conditional.Kind.STOP_MARKET, Order.Side.BUY, 1040);
        long generated = fire(14 * DAY + 11, buyStop, 1040);
        events.add(new Event.TradeExecuted(14 * DAY + 11, nextId++, SILK, generated, nextId++, ME, MM, 1040, 10,
                Order.Side.BUY, 0, 0, 0));
        stop(14 * DAY + 12, Conditional.Kind.STOP_MARKET, Order.Side.SELL, 950);

        Row r = measure().get(0);

        assertEquals(1000L, r.reference(), "the last entry made by the person's own order, not the conditional's");
    }
}
