package application.review;

import static application.review.TradingMistakes.Code.B3_NO_REASON;
import static application.review.TradingMistakes.Code.B9_IN_STORM;
import static org.junit.jupiter.api.Assertions.assertEquals;

import application.review.TradingMistakes.Code;
import application.review.TradingMistakes.Mistake;
import engine.Conditional;
import engine.Event;
import engine.Instrument;
import engine.Order;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** B3 (no reason written, no exit planned) and B9 (entry in a storm), from hand-written journal events. */
class TradingMistakesThirdBatchTest {

    private static final String ME = "me";
    private static final String MM = "mm";
    private static final String SILK = "SILK-SPARK";
    private static final long MIN = TradingMistakes.SIM_MINUTE;
    private static final long DAY = 60_000;
    private static final long FROM = 100 * MIN;
    private static final long TO = 1_000 * MIN;

    private final List<Event> events = new ArrayList<>();
    private long nextId = 1;

    /** An entry filled at once; returns its order id. */
    private long buy(long ts, long qty, long price) {
        long mine = nextId++;
        long theirs = nextId++;
        events.add(new Event.OrderAccepted(ts, theirs, MM, SILK, Order.Side.SELL, Order.Type.LIMIT, price, qty, null));
        events.add(new Event.OrderAccepted(ts, mine, ME, SILK, Order.Side.BUY, Order.Type.LIMIT, price, qty, null));
        events.add(new Event.TradeExecuted(ts, nextId++, SILK, mine, theirs, ME, MM, price, qty, Order.Side.BUY, 0, 0, 0));
        return mine;
    }

    private void note(long ts, long orderId, String why) {
        events.add(new Event.OrderAnnotated(ts, orderId, ME, why, "RANGE", "CALM", 0));
    }

    private void stop(long ts, long qty) {
        events.add(new Event.ConditionalPlaced(ts, nextId++, ME, SILK, Conditional.Kind.STOP_MARKET, Order.Side.SELL, qty,
                9_000, 0, 0, 0, 0, null));
    }

    private void regime(long ts, String regime) {
        events.add(new Event.MarketRegimeChanged(ts, regime, "STORM".equals(regime) ? 300 : 100));
    }

    private List<Mistake> missingPlan() {
        return TradingMistakes.missingPlan(events, ME, FROM, TO);
    }

    private List<Mistake> find(Code code) {
        return TradingMistakes.find(events, Instrument.ALL, ME, FROM, TO, DAY).stream()
                .filter(m -> m.code() == code)
                .toList();
    }

    @Test
    void b3AnEntryWithNoReasonAndNoExitRuleWithinTheWindow() {
        buy(FROM + MIN, 5, 10_000);
        stop(FROM + MIN + TradingMistakes.PLAN_WINDOW + 1, 5); // one ms too late: an afterthought, not a plan

        assertEquals(List.of(new Mistake(B3_NO_REASON, SILK, FROM + MIN, "filledAt=" + (FROM + MIN) + " planWindowMs=300000")),
                missingPlan());
    }

    @Test
    void b3AnExitRuleAtTheEdgeOfTheWindowIsAPlan() {
        buy(FROM + MIN, 5, 10_000);
        stop(FROM + MIN + TradingMistakes.PLAN_WINDOW, 5);

        assertEquals(List.of(), missingPlan());
    }

    @Test
    void b3AWrittenReasonIsAPlanButABlankOneIsNot() {
        long reasoned = buy(FROM + MIN, 5, 10_000);
        note(FROM + 2 * MIN, reasoned, "breakout above the range");
        long blank = buy(FROM + 3 * MIN, 5, 10_000);
        note(FROM + 4 * MIN, blank, "   ");

        List<Mistake> found = missingPlan();
        assertEquals(1, found.size(), found.toString());
        assertEquals(FROM + 3 * MIN, found.getFirst().at());
    }

    @Test
    void b3DoesNotChangeWhatFindReturns() {
        buy(FROM + MIN, 5, 10_000);

        assertEquals(1, missingPlan().size());
        assertEquals(List.of(), find(B3_NO_REASON));
    }

    @Test
    void b9AnEntryWhileTheLastRegimeIsAStorm() {
        regime(FROM - MIN, "STORM"); // the storm began before the session: it is still on
        buy(FROM + MIN, 5, 10_000);

        assertEquals(List.of(new Mistake(B9_IN_STORM, SILK, FROM + MIN, "stormSince=" + (FROM - MIN))), find(B9_IN_STORM));
    }

    @Test
    void b9ARepeatedStormDoesNotRestartWhenItBegan() {
        regime(FROM - MIN, "STORM");
        regime(FROM, "STORM");
        buy(FROM + MIN, 5, 10_000);

        assertEquals(List.of(new Mistake(B9_IN_STORM, SILK, FROM + MIN, "stormSince=" + (FROM - MIN))), find(B9_IN_STORM));
    }

    @Test
    void b9AnEntryRightAfterTheStormEndedIsNotInIt() {
        regime(FROM + MIN, "STORM");
        regime(FROM + 2 * MIN, "CALM");
        buy(FROM + 2 * MIN, 5, 10_000); // the same minute the calm came back, after it in the journal

        assertEquals(List.of(), find(B9_IN_STORM));
    }

    @Test
    void aCleanSessionHasNoFindings() {
        regime(FROM, "CALM");
        long entry = buy(FROM + MIN, 5, 10_000);
        note(FROM + MIN, entry, "trend day");
        stop(FROM + MIN, 5);

        assertEquals(List.of(), missingPlan());
        assertEquals(List.of(), TradingMistakes.find(events, Instrument.ALL, ME, FROM, TO, DAY));
    }
}
