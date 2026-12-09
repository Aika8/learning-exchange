package application.review;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import application.review.StopFills.Cause;
import application.review.StopFills.Row;
import engine.Conditional;
import engine.Event;
import engine.Order;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Stops filled worse than set (LE-304), from hand-written journal events shaped as the engine writes them. */
class StopFillsTest {

    private static final String ME = "me";
    private static final String MM = "mm";
    private static final String SILK = "SILK-SPARK";
    private static final long FROM = 1_000;
    private static final long TO = 100_000;

    private final List<Event> events = new ArrayList<>();
    private long nextId = 1;

    private long stop(long ts, Conditional.Kind kind, long qty, long trigger, long limit) {
        long id = nextId++;
        events.add(new Event.ConditionalPlaced(ts, id, ME, SILK, kind, Order.Side.SELL, qty, trigger, limit, 0, 0, 0, null));
        return id;
    }

    /** A resting bid of the market maker. */
    private long bid(long ts, long price, long qty) {
        long id = nextId++;
        events.add(new Event.OrderAccepted(ts, id, MM, SILK, Order.Side.BUY, Order.Type.LIMIT, price, qty, null));
        return id;
    }

    /** Someone else's sale hitting a bid: the trade that fires a stop. */
    private void tradeAt(long ts, long price) {
        long theirs = bid(ts, price, 1);
        long seller = nextId++;
        events.add(new Event.OrderAccepted(ts, seller, MM, SILK, Order.Side.SELL, Order.Type.MARKET, 0, 1, null));
        trade(ts, theirs, seller, MM, MM, price, 1);
    }

    private void trade(long ts, long buyId, long sellId, String buyer, String seller, long price, long qty) {
        events.add(new Event.TradeExecuted(ts, nextId++, SILK, buyId, sellId, buyer, seller, price, qty,
                Order.Side.SELL, 0, 0, 0));
    }

    /** The trigger, then its generated order (as the engine journals them); returns the order id. */
    private long fire(long ts, long conditionalId, long last, Order.Type type, long price, long qty) {
        long order = nextId++;
        events.add(new Event.ConditionalTriggered(ts, conditionalId, ME, last, order, null));
        events.add(new Event.OrderAccepted(ts, order, ME, SILK, Order.Side.SELL, type, price, qty, null));
        return order;
    }

    private void status(long ts, boolean open, String reason) {
        events.add(new Event.TradingStatusChanged(ts, SILK, open, reason));
    }

    private List<Row> measure() {
        return StopFills.measure(events, ME, FROM, TO);
    }

    @Test
    void stopFilledAtItsTriggerHasNoSlip() {
        long id = stop(500, Conditional.Kind.STOP_MARKET, 10, 9_000, 0);
        long b = bid(2_000, 9_000, 50);
        tradeAt(3_000, 9_000);
        long order = fire(3_000, id, 9_000, Order.Type.MARKET, 0, 10);
        trade(3_000, b, order, MM, ME, 9_000, 10);

        Row r = measure().getFirst();
        assertEquals(new Row(id, SILK, Conditional.Kind.STOP_MARKET, Order.Side.SELL, 3_000, 9_000, 0, order, 10, 9_000,
                0, 0, Cause.FAST_MOVE, null), r);
    }

    @Test
    void stopFilledBelowItInNormalTradingSlipsByTheGapTimesTheFill() {
        long id = stop(500, Conditional.Kind.STOP_MARKET, 10, 9_000, 0);
        long b1 = bid(2_000, 8_900, 4);
        long b2 = bid(2_000, 8_800, 20);
        tradeAt(3_000, 8_950);
        long order = fire(3_000, id, 8_950, Order.Type.MARKET, 0, 10);
        trade(3_000, b1, order, MM, ME, 8_900, 4);
        trade(3_000, b2, order, MM, ME, 8_800, 6);

        Row r = measure().getFirst();
        // notional 4×8900 + 6×8800 = 88 400; at the trigger it would be 90 000
        assertEquals(10, r.filledQty());
        assertEquals(8_840, r.avgFill());
        assertEquals(1_600, r.slip());
        assertEquals(0, r.unfilledQty());
        assertEquals(Cause.FAST_MOVE, r.cause());
    }

    @Test
    void stopGappedThroughOverAReportNightIsAReportNight() {
        long id = stop(500, Conditional.Kind.STOP_MARKET, 10, 9_000, 0);
        status(2_000, false, StopFills.EARNINGS_NIGHT);
        status(10_000, true, "OPEN");
        long b = bid(10_000, 7_500, 50);
        tradeAt(10_500, 7_600); // the first trade after the reopen opens far below the stop
        long order = fire(10_500, id, 7_600, Order.Type.MARKET, 0, 10);
        trade(10_500, b, order, MM, ME, 7_500, 10);

        Row r = measure().getFirst();
        assertEquals(Cause.REPORT_NIGHT, r.cause());
        assertEquals(15_000, r.slip());
        assertEquals(7_500, r.avgFill());
    }

    @Test
    void anotherHaltIsOtherHalt() {
        long id = stop(500, Conditional.Kind.STOP_MARKET, 10, 9_000, 0);
        status(2_000, false, "CIRCUIT_BREAKER");
        status(10_000, true, "OPEN");
        tradeAt(10_500, 8_000);
        fire(10_500, id, 8_000, Order.Type.MARKET, 0, 10);

        assertEquals(Cause.OTHER_HALT, measure().getFirst().cause());
    }

    @Test
    void firingDaysAfterTheReopenIsAFastMove() {
        long id = stop(500, Conditional.Kind.STOP_MARKET, 10, 9_000, 0);
        status(2_000, false, StopFills.EARNINGS_NIGHT);
        status(10_000, true, "OPEN");
        tradeAt(10_500, 9_500);
        tradeAt(20_000, 8_900);
        fire(20_000, id, 8_900, Order.Type.MARKET, 0, 10);

        assertEquals(Cause.FAST_MOVE, measure().getFirst().cause());
    }

    @Test
    void aHaltBeforeTheRuleWasPlacedDoesNotCount() {
        status(200, false, StopFills.EARNINGS_NIGHT);
        long id = stop(500, Conditional.Kind.STOP_MARKET, 10, 9_000, 0);
        status(10_000, true, "OPEN");
        tradeAt(10_500, 8_000);
        fire(10_500, id, 8_000, Order.Type.MARKET, 0, 10);

        assertEquals(Cause.FAST_MOVE, measure().getFirst().cause());
    }

    @Test
    void stopLimitLeftUnfilledBeyondItsLimit() {
        long id = stop(500, Conditional.Kind.STOP_LIMIT, 10, 9_000, 8_900);
        status(2_000, false, StopFills.EARNINGS_NIGHT);
        status(10_000, true, "OPEN");
        long b = bid(10_000, 8_900, 3);
        tradeAt(10_500, 8_950);
        long order = fire(10_500, id, 8_950, Order.Type.LIMIT, 8_900, 10);
        trade(10_500, b, order, MM, ME, 8_900, 3); // three at the limit, the rest waits above a market at 8 000
        tradeAt(11_000, 8_000);

        Row r = measure().getFirst();
        assertEquals(8_900, r.limit());
        assertEquals(3, r.filledQty());
        assertEquals(7, r.unfilledQty());
        assertEquals(300, r.slip());
        assertEquals(Cause.REPORT_NIGHT, r.cause());
    }

    @Test
    void stopLimitWithNothingFilledHasNoSlip() {
        long id = stop(500, Conditional.Kind.STOP_LIMIT, 10, 9_000, 8_900);
        tradeAt(3_000, 8_000);
        fire(3_000, id, 8_000, Order.Type.LIMIT, 8_900, 10);

        Row r = measure().getFirst();
        assertEquals(0, r.filledQty());
        assertEquals(0, r.avgFill());
        assertEquals(0, r.slip());
        assertEquals(10, r.unfilledQty());
    }

    @Test
    void refusedTriggerShowsItsRejection() {
        long id = stop(500, Conditional.Kind.STOP_MARKET, 10, 9_000, 0);
        tradeAt(3_000, 8_900);
        events.add(new Event.ConditionalTriggered(3_000, id, ME, 8_900, 0, "INSUFFICIENT_FUNDS"));

        Row r = measure().getFirst();
        assertEquals(0, r.orderId());
        assertEquals("INSUFFICIENT_FUNDS", r.rejection());
        assertEquals(0, r.slip());
        assertEquals(10, r.unfilledQty());
    }

    @Test
    void onlyOwnTriggersInsideTheSessionAndFillsBeforeItsEnd() {
        long early = stop(100, Conditional.Kind.STOP_MARKET, 5, 9_000, 0);
        tradeAt(500, 8_900);
        fire(500, early, 8_900, Order.Type.MARKET, 0, 5); // before the session
        long theirs = nextId++;
        events.add(new Event.ConditionalPlaced(600, theirs, MM, SILK, Conditional.Kind.STOP_MARKET, Order.Side.SELL, 5,
                9_000, 0, 0, 0, 0, null));
        long mine = stop(700, Conditional.Kind.STOP_LIMIT, 10, 9_000, 8_900);
        tradeAt(5_000, 8_950);
        events.add(new Event.ConditionalTriggered(5_000, theirs, MM, 8_950, nextId++, null));
        long order = fire(5_000, mine, 8_950, Order.Type.LIMIT, 8_900, 10);
        long late = bid(TO, 8_900, 10);
        trade(TO, late, order, MM, ME, 8_900, 10); // after the session: not counted

        List<Row> rows = measure();
        assertEquals(1, rows.size());
        assertEquals(mine, rows.getFirst().conditionalId());
        assertEquals(0, rows.getFirst().filledQty());
        assertNull(rows.getFirst().rejection());
    }

    @Test
    void trailingExitIsMeasuredFromThePriceThatFiredIt() {
        long id = nextId++;
        events.add(new Event.ConditionalPlaced(500, id, ME, SILK, Conditional.Kind.TRAILING_TP, Order.Side.SELL, 10,
                0, 0, 9_500, 200, 50, null));
        events.add(new Event.ConditionalArmed(2_000, id, ME, 9_500));
        long b = bid(3_000, 9_200, 10);
        tradeAt(3_000, 9_250);
        long order = fire(3_000, id, 9_250, Order.Type.LIMIT, 9_200, 10);
        trade(3_000, b, order, MM, ME, 9_200, 10);

        Row r = measure().getFirst();
        assertEquals(9_250, r.trigger());
        assertEquals(500, r.slip());
    }

    /** A TP_SL whose take-profit armed and then fired on the trail: measured from the price that fired it. */
    @Test
    void armedTpSlIsMeasuredFromThePriceThatFiredIt() {
        long id = nextId++;
        events.add(new Event.ConditionalPlaced(500, id, ME, SILK, Conditional.Kind.TP_SL, Order.Side.SELL, 10,
                8_500, 0, 9_500, 200, 0, null));
        events.add(new Event.ConditionalArmed(2_000, id, ME, 9_500));
        long b = bid(3_000, 9_200, 10);
        tradeAt(3_000, 9_250);
        long order = fire(3_000, id, 9_250, Order.Type.MARKET, 0, 10);
        trade(3_000, b, order, MM, ME, 9_200, 10);

        Row r = measure().getFirst();
        assertEquals(9_250, r.trigger());
        assertEquals(500, r.slip());
    }

    /** A TP_SL whose stop fired before the take-profit armed: measured from the placed stop level. */
    @Test
    void tpSlStopBeforeArmingIsMeasuredFromThePlacedLevel() {
        long id = nextId++;
        events.add(new Event.ConditionalPlaced(500, id, ME, SILK, Conditional.Kind.TP_SL, Order.Side.SELL, 10,
                8_500, 0, 9_500, 200, 0, null));
        long b = bid(3_000, 8_300, 10);
        tradeAt(3_000, 8_400);
        long order = fire(3_000, id, 8_400, Order.Type.MARKET, 0, 10);
        trade(3_000, b, order, MM, ME, 8_300, 10);

        Row r = measure().getFirst();
        assertEquals(8_500, r.trigger());
        assertEquals(2_000, r.slip());
    }

    /** A buy stop (covering a short) that fills above its trigger: worse for a buyer, so the slip is positive. */
    @Test
    void buyStopFilledAboveItsTriggerSlipsPositive() {
        long id = nextId++;
        events.add(new Event.ConditionalPlaced(500, id, ME, SILK, Conditional.Kind.STOP_MARKET, Order.Side.BUY, 10,
                10_000, 0, 0, 0, 0, null));
        long ask = nextId++;
        events.add(new Event.OrderAccepted(2_000, ask, MM, SILK, Order.Side.SELL, Order.Type.LIMIT, 10_300, 50, null));
        tradeAt(3_000, 10_100);
        long order = nextId++;
        events.add(new Event.ConditionalTriggered(3_000, id, ME, 10_100, order, null));
        events.add(new Event.OrderAccepted(3_000, order, ME, SILK, Order.Side.BUY, Order.Type.MARKET, 0, 10, null));
        events.add(new Event.TradeExecuted(3_000, nextId++, SILK, order, ask, ME, MM, 10_300, 10,
                Order.Side.BUY, 0, 0, 0));

        Row r = measure().getFirst();
        assertEquals(Order.Side.BUY, r.side());
        assertEquals(10_000, r.trigger());
        assertEquals(10, r.filledQty());
        assertEquals(10_300, r.avgFill());
        assertEquals(3_000, r.slip());
    }
}
