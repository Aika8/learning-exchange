package application.review;

import static application.review.TradingMistakes.Code.B10_REVENGE;
import static application.review.TradingMistakes.Code.B2_BEFORE_REPORT;
import static application.review.TradingMistakes.Code.B6_AVERAGING_DOWN;
import static application.review.TradingMistakes.Code.B7_NO_EXIT_PLAN;
import static application.review.TradingMistakes.Code.B8_SIZE_AFTER_LOSS;
import static org.junit.jupiter.api.Assertions.assertEquals;

import application.review.TradingMistakes.Code;
import application.review.TradingMistakes.Mistake;
import engine.Accounts;
import engine.Conditional;
import engine.Event;
import engine.Instrument;
import engine.Order;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * LE-318: edge cases of the first batch (B2, B6, B7, B8, B10) — boundaries of the windows and thresholds, fees,
 * conditionals, margin sub-accounts, self-trades and a session that starts with a position held.
 */
class TradingMistakesEdgeTest {

    private static final String ME = "me";
    private static final String MM = "mm";
    private static final String SILK = "SILK-SPARK";
    private static final String AMBER = "AMBER-SPARK";
    private static final long MIN = TradingMistakes.SIM_MINUTE;
    /** A bank day far longer than the after-loss window, so B2's days and B8/B10's minutes do not mix. */
    private static final long DAY = 100 * MIN;
    private static final long END = 1_000 * DAY;

    private final List<Event> events = new ArrayList<>();
    private long nextId = 1;

    private long buy(long ts, String instrument, long qty, long price) {
        return buy(ts, ME, instrument, qty, price, 0);
    }

    /** An own BUY that crosses a market maker's resting sell at once; {@code fee} is the buyer's fee. */
    private long buy(long ts, String account, String instrument, long qty, long price, long fee) {
        long mine = nextId++;
        long theirs = nextId++;
        events.add(new Event.OrderAccepted(ts, theirs, MM, instrument, Order.Side.SELL, Order.Type.LIMIT, price, qty, null));
        events.add(new Event.OrderAccepted(ts, mine, account, instrument, Order.Side.BUY, Order.Type.LIMIT, price, qty, null));
        events.add(new Event.TradeExecuted(ts, nextId++, instrument, mine, theirs, account, MM, price, qty, Order.Side.BUY,
                fee, 0, 0));
        return mine;
    }

    private void sell(long ts, String instrument, long qty, long price) {
        sell(ts, ME, instrument, qty, price);
    }

    private void sell(long ts, String account, String instrument, long qty, long price) {
        long mine = nextId++;
        long theirs = nextId++;
        events.add(new Event.OrderAccepted(ts, theirs, MM, instrument, Order.Side.BUY, Order.Type.LIMIT, price, qty, null));
        events.add(new Event.OrderAccepted(ts, mine, account, instrument, Order.Side.SELL, Order.Type.LIMIT, price, qty, null));
        events.add(new Event.TradeExecuted(ts, nextId++, instrument, theirs, mine, MM, account, price, qty, Order.Side.SELL,
                0, 0, 0));
    }

    private long conditional(long ts, String instrument, Conditional.Kind kind, Order.Side side, long qty, long trigger,
                             long activation, long offset) {
        long id = nextId++;
        events.add(new Event.ConditionalPlaced(ts, id, ME, instrument, kind, side, qty, trigger, 0, activation, offset, 0,
                null));
        return id;
    }

    private long stop(long ts, String instrument, long qty, long trigger) {
        return conditional(ts, instrument, Conditional.Kind.STOP_MARKET, Order.Side.SELL, qty, trigger, 0, 0);
    }

    private List<Mistake> find(long from) {
        return TradingMistakes.find(events, Instrument.ALL, ME, from, END, DAY);
    }

    private List<Mistake> find() {
        return find(0);
    }

    private static List<Mistake> only(List<Mistake> all, Code code) {
        return all.stream().filter(m -> m.code() == code).toList();
    }

    private static List<Code> codes(List<Mistake> all) {
        return all.stream().map(Mistake::code).distinct().sorted().toList();
    }

    // ---- an order a conditional generated is not an entry ----

    /**
     * The setting in which a big cheap buy on Amber is B6, B8, B10 and B2 at once: three earlier orders of 10, a
     * position of 10 at 50 000, a loss on Amber a minute before and a report within a day. Returns the time of the buy.
     */
    private long everythingWouldFire() {
        for (int k = 0; k < 3; k++) {
            buy(k * 10 * MIN, AMBER, 10, 50_000);
            sell(k * 10 * MIN + MIN, AMBER, 10, 50_000);
        }
        buy(40 * MIN, AMBER, 10, 50_000);
        buy(41 * MIN, AMBER, 5, 50_000);
        sell(42 * MIN, AMBER, 5, 49_000); // a loss of 5 000 on Amber
        events.add(new Event.ConsensusPublished(42 * MIN, AMBER, 1, 43 * MIN + DAY, 1_000, 100, 10));
        return 43 * MIN;
    }

    @Test
    void aPlainBigBuyInThatSettingIsB2B6B8AndB10() {
        long t = everythingWouldFire();
        buy(t, AMBER, 25, 48_000);

        List<Mistake> atBuy = find().stream().filter(m -> m.at() == t).toList();
        assertEquals(List.of(B2_BEFORE_REPORT, B6_AVERAGING_DOWN, B8_SIZE_AFTER_LOSS, B10_REVENGE), codes(atBuy),
                atBuy.toString());
    }

    @Test
    void anOrderAConditionalGeneratedIsNotAnEntryNoB2B6B8OrB10() {
        long t = everythingWouldFire();
        long rule = conditional(41 * MIN, AMBER, Conditional.Kind.STOP_MARKET, Order.Side.BUY, 25, 48_500, 0, 0);
        long order = nextId++;
        long theirs = nextId++;
        events.add(new Event.OrderAccepted(t, theirs, MM, AMBER, Order.Side.SELL, Order.Type.LIMIT, 48_000, 25, null));
        events.add(new Event.ConditionalTriggered(t, rule, ME, 48_400, order, null));
        events.add(new Event.OrderAccepted(t, order, ME, AMBER, Order.Side.BUY, Order.Type.MARKET, 0, 25, null));
        events.add(new Event.TradeExecuted(t, nextId++, AMBER, order, theirs, ME, MM, 48_000, 25, Order.Side.BUY, 0, 0, 0));

        List<Mistake> atBuy = find().stream().filter(m -> m.at() == t).toList();
        assertEquals(List.of(), atBuy);
    }

    // ---- margin sub-accounts ----

    @Test
    void marginSubAccountTradesAreIgnoredNoB6NoLossNoExtraHolding() {
        String margin = Accounts.marginAccount(ME, 7);
        buy(1_000, SILK, 10, 10_000);
        stop(1_000, SILK, 10, 9_500);
        buy(MIN, margin, SILK, 10, 9_000, 0); // cheaper than the spot holding: B6 if it counted
        sell(2 * MIN, margin, SILK, 10, 8_000); // a margin loss: B10 for the next entry if it counted
        buy(3 * MIN, margin, SILK, 30, 8_000, 0); // three times the usual size, right after the loss, still open
        buy(3 * MIN, SILK, 1, 10_000); // an own spot entry right after the margin loss
        stop(3 * MIN, SILK, 1, 9_500);

        assertEquals(List.of(), find());
    }

    // ---- B6 ----

    @Test
    void b6APriceEqualToTheAverageCostBeforeFeesIsBelowItAfterFees() {
        buy(1_000, ME, SILK, 10, 10_000, 1_000); // cost 101 000: 10 100 a share with the fee
        buy(1_000 + MIN, SILK, 5, 10_000);
        stop(1_000 + MIN, SILK, 15, 9_500);

        assertEquals(List.of(new Mistake(B6_AVERAGING_DOWN, SILK, 1_000 + MIN, "price=10000 avgCost=10100 held=10 added=5")),
                find());
    }

    @Test
    void b6WithoutFeesAPriceEqualToTheAverageCostIsNotAveragingDown() {
        buy(1_000, SILK, 10, 10_000);
        buy(1_000 + MIN, SILK, 5, 10_000);
        stop(1_000 + MIN, SILK, 15, 9_500);

        assertEquals(List.of(), find());
    }

    // ---- B7 ----

    @Test
    void b7ATpSlCoversThePositionAndACancelledStopDoesNot() {
        buy(1_000, SILK, 10, 10_000);
        long cancelled = stop(1_000, SILK, 10, 9_500);
        events.add(new Event.ConditionalCancelled(2_000, cancelled, ME));
        conditional(2_000, SILK, Conditional.Kind.TP_SL, Order.Side.SELL, 10, 9_500, 11_000, 100);

        assertEquals(List.of(), find());
    }

    @Test
    void b7OnlyACancelledStopLeavesThePositionUncovered() {
        buy(1_000, SILK, 10, 10_000);
        long cancelled = stop(1_000, SILK, 10, 9_500);
        events.add(new Event.ConditionalCancelled(2_000, cancelled, ME));

        assertEquals(List.of(new Mistake(B7_NO_EXIT_PLAN, SILK, END, "held=10 covered=0")), find());
    }

    @Test
    void b7AStopThatCoversOnlyPartOfThePositionIsNoExitPlan() {
        buy(1_000, SILK, 10, 10_000);
        stop(1_000, SILK, 6, 9_500);

        assertEquals(List.of(new Mistake(B7_NO_EXIT_PLAN, SILK, END, "held=10 covered=6")), find());
    }

    // ---- B8 ----

    /** Three earlier Amber orders of 10, then a loss of 10 000 on Silk at {@code 100 * MIN + MIN}. */
    private long threeUsualOrdersThenALoss() {
        for (int k = 0; k < TradingMistakes.MIN_EARLIER_ORDERS; k++) {
            buy(1_000 + k * 10 * MIN, AMBER, 10, 50_000);
            sell(1_000 + k * 10 * MIN + MIN, AMBER, 10, 50_000);
        }
        buy(100 * MIN, SILK, 10, 10_000);
        sell(101 * MIN, SILK, 10, 9_000);
        return 101 * MIN;
    }

    @Test
    void b8ExactlyMinEarlierOrdersAndExactlyTwiceTheMedianIsASizeJump() {
        long loss = threeUsualOrdersThenALoss();
        buy(loss + MIN, AMBER, 20, 50_000);
        stop(loss + MIN, AMBER, 20, 48_000);

        assertEquals(List.of(new Mistake(B8_SIZE_AFTER_LOSS, AMBER, loss + MIN,
                "qty=20 median=10 lossAgoMs=" + MIN + " loss=-10000")), find());
    }

    @Test
    void b8OneLessThanTwiceTheMedianIsNotASizeJump() {
        long loss = threeUsualOrdersThenALoss();
        buy(loss + MIN, AMBER, 19, 50_000);
        stop(loss + MIN, AMBER, 19, 48_000);

        assertEquals(List.of(), find());
    }

    @Test
    void b8WithOneEarlierOrderLessThanMinEarlierOrdersThereIsNoUsualSize() {
        for (int k = 0; k < TradingMistakes.MIN_EARLIER_ORDERS - 1; k++) {
            buy(1_000 + k * 10 * MIN, AMBER, 10, 50_000);
            sell(1_000 + k * 10 * MIN + MIN, AMBER, 10, 50_000);
        }
        buy(100 * MIN, SILK, 10, 10_000);
        sell(101 * MIN, SILK, 10, 9_000);
        buy(102 * MIN, AMBER, 40, 50_000);
        stop(102 * MIN, AMBER, 40, 48_000);

        assertEquals(List.of(), find());
    }

    // ---- B10 ----

    @Test
    void b10AnEntryAtExactlyAfterLossWindowIsStillRevenge() {
        buy(1_000, SILK, 10, 10_000);
        sell(1_000 + MIN, SILK, 10, 9_000);
        long at = 1_000 + MIN + TradingMistakes.AFTER_LOSS_WINDOW;
        buy(at, SILK, 5, 9_000);
        sell(at + 1, SILK, 5, 9_000);

        assertEquals(List.of(new Mistake(B10_REVENGE, SILK, at,
                "lossAgoMs=" + TradingMistakes.AFTER_LOSS_WINDOW + " loss=-10000")), find());
    }

    @Test
    void b10AnEntryOneMillisecondAfterTheWindowIsNotRevenge() {
        buy(1_000, SILK, 10, 10_000);
        sell(1_000 + MIN, SILK, 10, 9_000);
        long at = 1_000 + MIN + TradingMistakes.AFTER_LOSS_WINDOW + 1;
        buy(at, SILK, 5, 9_000);
        sell(at + 1, SILK, 5, 9_000);

        assertEquals(List.of(), find());
    }

    // ---- B2 ----

    private long scheduleReport() {
        long report = 30 * DAY;
        events.add(new Event.ConsensusPublished(report - 5 * DAY, SILK, 1, report, 1_000, 100, 10));
        return report;
    }

    @Test
    void b2AnEntryExactlyTwoDaysBeforeTheReportCounts() {
        long report = scheduleReport();
        long at = report - TradingMistakes.DAYS_BEFORE_REPORT * DAY;
        buy(at, SILK, 1, 10_000);
        sell(at + 1, SILK, 1, 10_000);

        assertEquals(List.of(new Mistake(B2_BEFORE_REPORT, SILK, at, "reportAt=" + report + " daysBefore=2")), find());
    }

    @Test
    void b2AnEntryOneMillisecondMoreThanTwoDaysBeforeTheReportDoesNotCount() {
        long report = scheduleReport();
        long at = report - TradingMistakes.DAYS_BEFORE_REPORT * DAY - 1;
        buy(at, SILK, 1, 10_000);
        sell(at + 1, SILK, 1, 10_000);

        assertEquals(List.of(), find());
    }

    @Test
    void b2AnEntryAtTheReportTimeOrRightAfterItIsNotBeforeTheReport() {
        long report = scheduleReport();
        buy(report, SILK, 1, 10_000);
        sell(report + 1, SILK, 1, 10_000);
        buy(report + 2, SILK, 1, 10_000);
        sell(report + 3, SILK, 1, 10_000);

        assertEquals(List.of(), find());
    }

    // ---- self-trade ----

    /** Before the session: 10 Silk at 10 000. In it: an own sell of 5 rests, an own buy of 5 crosses it. */
    private long selfTrade(long fee) {
        buy(1_000, SILK, 10, 10_000);
        long t = 10 * MIN;
        long sellId = nextId++;
        long buyId = nextId++;
        events.add(new Event.OrderAccepted(t, sellId, ME, SILK, Order.Side.SELL, Order.Type.LIMIT, 10_000, 5, null));
        events.add(new Event.OrderAccepted(t, buyId, ME, SILK, Order.Side.BUY, Order.Type.LIMIT, 10_000, 5, null));
        events.add(new Event.TradeExecuted(t, nextId++, SILK, buyId, sellId, ME, ME, 10_000, 5, Order.Side.BUY, fee, fee, 0));
        return t;
    }

    @Test
    void aSelfTradeWithoutFeesIsAnEntryAndASaleThatCancelOutNoB6NoLoss() {
        long t = selfTrade(0);
        stop(t, SILK, 10, 9_500);
        buy(t + MIN, SILK, 5, 10_000);
        stop(t + MIN, SILK, 5, 9_500);

        assertEquals(List.of(), find(5 * MIN));
    }

    @Test
    void aSelfTradeIsAnEntrySoTheWholeHeldPositionNeedsAnExitPlan() {
        selfTrade(0);

        assertEquals(List.of(new Mistake(B7_NO_EXIT_PLAN, SILK, END, "held=10 covered=0")), find(5 * MIN));
    }

    @Test
    void aSelfTradeWithFeesIsALossOfTheFeesAndTheNextEntryInTheInstrumentIsRevenge() {
        long t = selfTrade(100);
        stop(t, SILK, 10, 9_500);
        buy(t + MIN, SILK, 5, 10_100); // above the average cost the fees raised: not B6
        stop(t + MIN, SILK, 5, 9_500);

        List<Mistake> all = find(5 * MIN);
        assertEquals(Set.of(B10_REVENGE), Set.copyOf(codes(all)), all.toString());
        assertEquals(t + MIN, only(all, B10_REVENGE).getFirst().at());
    }

    // ---- a session that starts with a position held ----

    @Test
    void aPositionHeldFromBeforeTheSessionWithNoEntryInItIsNotB7() {
        buy(1_000, SILK, 10, 10_000);
        long from = 10 * MIN;
        events.add(new Event.ConsensusPublished(from + 1, AMBER, 1, from + 5 * DAY, 1_000, 100, 10)); // something in it

        assertEquals(List.of(), find(from));
    }

    @Test
    void anEntryOnTopOfAPositionHeldFromBeforeIsB6AndB7CountsTheWholePosition() {
        buy(1_000, SILK, 10, 10_000);
        long from = 10 * MIN;
        buy(from + MIN, SILK, 5, 9_000);

        assertEquals(List.of(
                new Mistake(B6_AVERAGING_DOWN, SILK, from + MIN, "price=9000 avgCost=10000 held=10 added=5"),
                new Mistake(B7_NO_EXIT_PLAN, SILK, END, "held=15 covered=0")), find(from));
    }

    @Test
    void aLossOnAPositionHeldFromBeforeTheSessionStartsTheRevengeWindow() {
        buy(1_000, SILK, 10, 10_000);
        long from = 10 * MIN;
        sell(from + MIN, SILK, 10, 9_000);
        buy(from + 2 * MIN, SILK, 5, 9_000);
        sell(from + 3 * MIN, SILK, 5, 9_000);

        assertEquals(List.of(new Mistake(B10_REVENGE, SILK, from + 2 * MIN, "lossAgoMs=" + MIN + " loss=-10000")),
                find(from));
    }
}