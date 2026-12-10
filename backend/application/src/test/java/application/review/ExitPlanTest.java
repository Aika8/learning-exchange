package application.review;

import static application.review.ExitPlan.ExitClass.CHANGED;
import static application.review.ExitPlan.ExitClass.OVERRIDDEN;
import static application.review.ExitPlan.ExitClass.PLANNED;
import static application.review.ExitPlan.ExitClass.UNPLANNED;
import static org.junit.jupiter.api.Assertions.assertEquals;

import application.review.ExitPlan.ExitClass;
import application.review.ExitPlan.Result;
import application.review.ExitPlan.Row;
import application.review.ExitPlan.Summary;
import engine.Accounts;
import engine.Conditional;
import engine.Event;
import engine.Instrument;
import engine.Order;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Exit plan kept or changed (LE-305), from hand-written journal events with no fees. */
class ExitPlanTest {

    private static final String ME = "me";
    private static final String MM = "mm";
    private static final String SILK = "SILK-SPARK";
    private static final long MIN = TradingMistakes.SIM_MINUTE;
    private static final long WINDOW = TradingMistakes.PLAN_WINDOW;
    private static final long FROM = 100 * MIN;
    private static final long TO = 1_000 * MIN;

    private final List<Event> events = new ArrayList<>();
    private long nextId = 1;

    private void buy(long ts, long qty, long price) {
        long mine = nextId++;
        long theirs = nextId++;
        events.add(new Event.OrderAccepted(ts, theirs, MM, SILK, Order.Side.SELL, Order.Type.LIMIT, price, qty, null));
        events.add(new Event.OrderAccepted(ts, mine, ME, SILK, Order.Side.BUY, Order.Type.LIMIT, price, qty, null));
        events.add(new Event.TradeExecuted(ts, nextId++, SILK, mine, theirs, ME, MM, price, qty, Order.Side.BUY, 0, 0, 0));
    }

    /** A sell by order {@code mine}, filled at once against the market maker. */
    private void sellFill(long ts, long mine, long qty, long price) {
        long theirs = nextId++;
        events.add(new Event.OrderAccepted(ts, theirs, MM, SILK, Order.Side.BUY, Order.Type.LIMIT, price, qty, null));
        events.add(new Event.OrderAccepted(ts, mine, ME, SILK, Order.Side.SELL, Order.Type.MARKET, 0, qty, null));
        events.add(new Event.TradeExecuted(ts, nextId++, SILK, theirs, mine, MM, ME, price, qty, Order.Side.SELL, 0, 0, 0));
    }

    private void manualSell(long ts, long qty, long price) {
        sellFill(ts, nextId++, qty, price);
    }

    /** An own SELL stop; returns its conditional id. */
    private long stop(long ts, long qty) {
        long id = nextId++;
        events.add(new Event.ConditionalPlaced(ts, id, ME, SILK, Conditional.Kind.STOP_MARKET, Order.Side.SELL, qty,
                9_000, 0, 0, 0, 0, null));
        return id;
    }

    /** A conditional on any instrument, side and account that is not one of the person's own SILK SELL rules. */
    private long rule(long ts, String account, String instrument, Order.Side side, long qty) {
        long id = nextId++;
        events.add(new Event.ConditionalPlaced(ts, id, account, instrument, Conditional.Kind.STOP_MARKET, side, qty,
                9_000, 0, 0, 0, 0, null));
        return id;
    }

    /** A sell from the person's margin sub-account, filled at once against the market maker. */
    private void marginSell(long ts, long qty, long price) {
        String sub = Accounts.marginAccount(ME, 1);
        long mine = nextId++;
        long theirs = nextId++;
        events.add(new Event.OrderAccepted(ts, theirs, MM, SILK, Order.Side.BUY, Order.Type.LIMIT, price, qty, null));
        events.add(new Event.OrderAccepted(ts, mine, sub, SILK, Order.Side.SELL, Order.Type.MARKET, 0, qty, null));
        events.add(new Event.TradeExecuted(ts, nextId++, SILK, theirs, mine, MM, sub, price, qty, Order.Side.SELL, 0, 0, 0));
    }

    private void cancel(long ts, long conditionalId) {
        events.add(new Event.ConditionalCancelled(ts, conditionalId, ME));
    }

    /** The conditional fires and its generated order sells at once. */
    private void trigger(long ts, long conditionalId, long qty, long price) {
        long order = nextId++;
        events.add(new Event.ConditionalTriggered(ts, conditionalId, ME, price, order, null));
        sellFill(ts, order, qty, price);
    }

    private Result classify() {
        return ExitPlan.classify(events, Instrument.ALL, ME, FROM, TO);
    }

    @Test
    void plannedTheOnlyRulePlacedWithTheEntryFired() {
        buy(FROM + MIN, 5, 10_000);
        long rule = stop(FROM + MIN + WINDOW, 5); // at the edge of the window: still with the entry
        trigger(FROM + 20 * MIN, rule, 5, 9_000);

        assertEquals(List.of(new Row(SILK, FROM + 20 * MIN, PLANNED, 5, -5_000)), classify().rows());
    }

    @Test
    void aRuleWaitingBeforeTheEntryFilledIsPlacedWithIt() {
        long rule = stop(FROM, 5);
        buy(FROM + MIN, 5, 10_000);
        trigger(FROM + 20 * MIN, rule, 5, 9_000);

        assertEquals(PLANNED, classify().rows().getFirst().exitClass());
    }

    @Test
    void changedAnEarlierRuleWasCancelledAfterTheEntry() {
        buy(FROM + MIN, 5, 10_000);
        long first = stop(FROM + MIN, 5);
        cancel(FROM + 10 * MIN, first);
        long moved = stop(FROM + 10 * MIN, 5);
        trigger(FROM + 20 * MIN, moved, 5, 11_000);

        assertEquals(List.of(new Row(SILK, FROM + 20 * MIN, CHANGED, 5, 5_000)), classify().rows());
    }

    @Test
    void aRuleSetOnlyAfterTheWindowIsNotPlanned() {
        buy(FROM + MIN, 5, 10_000);
        long late = stop(FROM + MIN + WINDOW + 1, 5);
        trigger(FROM + 20 * MIN, late, 5, 11_000);

        assertEquals(CHANGED, classify().rows().getFirst().exitClass());
    }

    @Test
    void overriddenAManualSellWhileARuleWaits() {
        buy(FROM + MIN, 5, 10_000);
        stop(FROM + MIN, 5);
        manualSell(FROM + 20 * MIN, 5, 10_500);

        assertEquals(List.of(new Row(SILK, FROM + 20 * MIN, OVERRIDDEN, 5, 2_500)), classify().rows());
    }

    @Test
    void unplannedAManualSellWithNoRuleWaiting() {
        buy(FROM + MIN, 5, 10_000);
        long rule = stop(FROM + MIN, 5);
        cancel(FROM + 5 * MIN, rule);
        manualSell(FROM + 20 * MIN, 5, 9_500);

        assertEquals(List.of(new Row(SILK, FROM + 20 * MIN, UNPLANNED, 5, -2_500)), classify().rows());
    }

    @Test
    void summaryCountsAndSumsRealisedPnlPerClass() {
        // Trade 1: planned stop fires at a loss.
        buy(FROM + MIN, 5, 10_000);
        long rule = stop(FROM + MIN, 5);
        trigger(FROM + 10 * MIN, rule, 5, 9_000);              // PLANNED -5000
        // Trade 2: manual sells, the first over a waiting rule, the second after it is cancelled.
        buy(FROM + 20 * MIN, 10, 10_000);
        long second = stop(FROM + 20 * MIN, 10);
        manualSell(FROM + 30 * MIN, 4, 10_500);                // OVERRIDDEN +2000
        cancel(FROM + 31 * MIN, second);
        manualSell(FROM + 32 * MIN, 6, 10_200);                // UNPLANNED +1200
        // Trade 3: the rule is moved, the new one fires.
        buy(FROM + 40 * MIN, 2, 10_000);
        long third = stop(FROM + 40 * MIN, 2);
        cancel(FROM + 41 * MIN, third);
        long moved = stop(FROM + 41 * MIN, 2);
        trigger(FROM + 50 * MIN, moved, 2, 12_000);            // CHANGED +4000
        // Trade 4: a second planned exit with a gain.
        buy(FROM + 60 * MIN, 1, 10_000);
        long fourth = stop(FROM + 60 * MIN, 1);
        trigger(FROM + 70 * MIN, fourth, 1, 10_300);           // PLANNED +300

        Result result = classify();
        assertEquals(List.of(PLANNED, OVERRIDDEN, UNPLANNED, CHANGED, PLANNED),
                result.rows().stream().map(Row::exitClass).toList());
        assertEquals(Map.<ExitClass, Summary>of(
                PLANNED, new Summary(2, -4_700),
                CHANGED, new Summary(1, 4_000),
                OVERRIDDEN, new Summary(1, 2_000),
                UNPLANNED, new Summary(1, 1_200)), result.summary());
    }

    @Test
    void exitsOutsideTheSessionAreLeftOutButTheirEntryStillCounts() {
        buy(FROM - 10 * MIN, 5, 10_000);
        long rule = stop(FROM - 10 * MIN, 5);
        manualSell(FROM - 5 * MIN, 1, 10_000);                 // before the session: not a row
        trigger(FROM + MIN, rule, 4, 11_000);                  // inside: the entry was before the session
        manualSell(TO, 1, 10_000);                             // at the end, exclusive: not a row

        Result result = classify();
        assertEquals(List.of(new Row(SILK, FROM + MIN, PLANNED, 4, 4_000)), result.rows());
        assertEquals(new Summary(0, 0), result.summary().get(UNPLANNED));
    }

    @Test
    void aMarginSellIsNoExitAndLeavesTheSpotPositionOpen() {
        buy(FROM + MIN, 5, 10_000);
        long rule = stop(FROM + MIN, 5);
        marginSell(FROM + 10 * MIN, 5, 10_000);                // the sub-account's sell: not a row, spot still held
        trigger(FROM + 20 * MIN, rule, 5, 9_000);              // the entry still stands, so the plan was kept

        assertEquals(List.of(new Row(SILK, FROM + 20 * MIN, PLANNED, 5, -5_000)), classify().rows());
    }

    @Test
    void anotherPersonsSellRuleNeitherOverridesNorCountsAsPlaced() {
        buy(FROM + MIN, 2, 10_000);
        rule(FROM + MIN, "other", SILK, Order.Side.SELL, 2);
        manualSell(FROM + 10 * MIN, 2, 10_000);                // only their rule waits: UNPLANNED
        buy(FROM + 20 * MIN, 3, 10_000);
        long mine = stop(FROM + 20 * MIN, 3);
        rule(FROM + 21 * MIN, "other", SILK, Order.Side.SELL, 3);
        trigger(FROM + 30 * MIN, mine, 3, 10_000);             // theirs is not a second placed rule: PLANNED

        assertEquals(List.of(UNPLANNED, PLANNED), classify().rows().stream().map(Row::exitClass).toList());
    }

    @Test
    void anOwnBuyRuleIsNoExitRule() {
        buy(FROM + MIN, 2, 10_000);
        rule(FROM + MIN, ME, SILK, Order.Side.BUY, 2);
        manualSell(FROM + 10 * MIN, 2, 10_000);                // only a BUY rule waits: UNPLANNED
        buy(FROM + 20 * MIN, 3, 10_000);
        long mine = stop(FROM + 20 * MIN, 3);
        rule(FROM + 21 * MIN, ME, SILK, Order.Side.BUY, 3);
        trigger(FROM + 30 * MIN, mine, 3, 10_000);             // the BUY rule is not a second placed rule: PLANNED

        assertEquals(List.of(UNPLANNED, PLANNED), classify().rows().stream().map(Row::exitClass).toList());
    }

    @Test
    void aRuleWaitingOnAnotherInstrumentLeavesAManualSellUnplanned() {
        buy(FROM + MIN, 5, 10_000);
        rule(FROM + MIN, ME, "AMBER-SPARK", Order.Side.SELL, 5);
        manualSell(FROM + 10 * MIN, 5, 10_000);

        assertEquals(UNPLANNED, classify().rows().getFirst().exitClass());
    }

    @Test
    void aSecondRuleAddedWithoutCancellingTheFirstIsChanged() {
        buy(FROM + MIN, 5, 10_000);
        long first = stop(FROM + MIN, 5);
        stop(FROM + 2 * MIN, 5);                               // added beside the first, nothing cancelled
        trigger(FROM + 20 * MIN, first, 5, 9_000);

        assertEquals(CHANGED, classify().rows().getFirst().exitClass());
    }

    @Test
    void aRulePlacedLongerThanTheWindowBeforeTheEntryIsChanged() {
        long old = stop(FROM, 5);                              // still waiting when the position opens
        buy(FROM + WINDOW + MIN, 5, 10_000);
        trigger(FROM + WINDOW + 20 * MIN, old, 5, 9_000);

        assertEquals(CHANGED, classify().rows().getFirst().exitClass());
    }

    private static final String BOND = "HBND-SPARK";

    private void deposit(long ts, String asset, long amount) {
        events.add(new Event.FundsDeposited(ts, ME, asset, amount));
    }

    private void buyBond(long ts, long qty, long price) {
        long mine = nextId++;
        long theirs = nextId++;
        events.add(new Event.OrderAccepted(ts, theirs, MM, BOND, Order.Side.SELL, Order.Type.LIMIT, price, qty, null));
        events.add(new Event.OrderAccepted(ts, mine, ME, BOND, Order.Side.BUY, Order.Type.LIMIT, price, qty, null));
        events.add(new Event.TradeExecuted(ts, nextId++, BOND, mine, theirs, ME, MM, price, qty, Order.Side.BUY, 0, 0, 0));
    }

    @Test
    void aSingleUntouchedStopOnADepositedHoldingIsPlanned() {
        deposit(0, "SILK", 1_000);                             // the starting balance: an undated entry
        long rule = stop(FROM + 5 * WINDOW, 1_000);            // set long after, the only rule, never moved
        trigger(FROM + 6 * WINDOW, rule, 1_000, 9_000);

        assertEquals(List.of(PLANNED), classify().rows().stream().map(Row::exitClass).toList());
    }

    @Test
    void aManualSellOfTheBoughtPartLeavesTheDepositedHoldingAndItsPlan() {
        deposit(0, "SILK", 1_000);
        buy(FROM + MIN, 10, 10_000);                           // added to a holding: not a new entry
        long rule = stop(FROM + MIN, 1_010);
        manualSell(FROM + 10 * MIN, 10, 10_000);               // the rule waits: OVERRIDDEN; 1000 still held
        trigger(FROM + 30 * MIN, rule, 1_000, 9_000);          // the one rule set on the position, untouched

        assertEquals(List.of(OVERRIDDEN, PLANNED), classify().rows().stream().map(Row::exitClass).toList());
    }

    @Test
    void aRedemptionClosesThePositionWithoutAnExit() {
        buyBond(FROM + MIN, 5, 10_000);
        long stale = rule(FROM + MIN, ME, BOND, Order.Side.SELL, 5);
        events.add(new Event.PayoutPaid(FROM + 10 * MIN, BOND, Event.PayoutKind.REDEMPTION, ME, 5, 50_000));
        cancel(FROM + 11 * MIN, stale);                        // tidied up while flat: no plan was moved
        buyBond(FROM + 5 * WINDOW, 5, 10_000);                 // a new position, its own entry
        long rule = rule(FROM + 5 * WINDOW, ME, BOND, Order.Side.SELL, 5);
        long order = nextId++;
        events.add(new Event.ConditionalTriggered(FROM + 6 * WINDOW, rule, ME, 9_000, order, null));
        long theirs = nextId++;
        events.add(new Event.OrderAccepted(FROM + 6 * WINDOW, theirs, MM, BOND, Order.Side.BUY, Order.Type.LIMIT, 9_000, 5, null));
        events.add(new Event.OrderAccepted(FROM + 6 * WINDOW, order, ME, BOND, Order.Side.SELL, Order.Type.MARKET, 0, 5, null));
        events.add(new Event.TradeExecuted(FROM + 6 * WINDOW, nextId++, BOND, theirs, order, MM, ME, 9_000, 5,
                Order.Side.SELL, 0, 0, 0));

        assertEquals(List.of(new Row(BOND, FROM + 6 * WINDOW, PLANNED, 5, -5_000)), classify().rows());
    }
}
