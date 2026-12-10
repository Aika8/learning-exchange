package application.review;

import static org.junit.jupiter.api.Assertions.assertEquals;

import application.review.RiskByRegime.Group;
import engine.Event;
import engine.Order;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Planned risk per market regime (field guide A5), from hand-written journal events. */
class RiskByRegimeTest {

    private static final String ME = "me";
    private static final String OTHER = "other";
    private static final String SILK = "SILK-SPARK";
    private static final long FROM = 1_000;
    private static final long TO = 10_000;

    private final List<Event> events = new ArrayList<>();
    private long nextId = 1;

    private long order(long ts, String account, Order.Side side) {
        long id = nextId++;
        events.add(new Event.OrderAccepted(ts, id, account, SILK, side, Order.Type.LIMIT, 100, 1, null));
        return id;
    }

    private long order(long ts) {
        return order(ts, ME, Order.Side.BUY);
    }

    private void note(long ts, long orderId, long plannedRisk) {
        events.add(new Event.OrderAnnotated(ts, orderId, ME, "plan", "RANGE", "CALM", plannedRisk));
    }

    private void regime(long ts, String regime) {
        events.add(new Event.MarketRegimeChanged(ts, regime, "STORM".equals(regime) ? 300 : 100));
    }

    private List<Group> of() {
        return RiskByRegime.of(events, ME, FROM, TO);
    }

    @Test
    void stormAndCalmGiveTwoGroupsWithCountsAndMedians() {
        note(FROM, order(FROM), 500);
        note(FROM + 1, order(FROM + 1), 300);
        note(FROM + 2, order(FROM + 2), 900);
        regime(2_000, "STORM");
        note(2_100, order(2_100), 200);
        note(2_200, order(2_200), 800);
        order(2_300); // no note: counted apart
        note(2_400, order(2_400), 0); // 0 = not given
        regime(3_000, "CALM");
        note(3_100, order(3_100), 700);

        assertEquals(List.of(
                new Group("CALM", 4, 4, 500, 900),   // 300, 500, 700, 900 → lower median 500
                new Group("STORM", 4, 2, 200, 800)), // 200, 800 → lower median 200
                of());
    }

    @Test
    void withoutAnyRegimeChangeOrdersAreCalm() {
        note(FROM, order(FROM), 400);
        assertEquals(List.of(new Group("CALM", 1, 1, 400, 400)), of());
    }

    @Test
    void ordersWithoutPlannedRiskAreCountedButLeaveMedianAndMaxAtZero() {
        regime(0, "STORM");
        order(FROM);
        order(FROM + 1, ME, Order.Side.SELL);
        assertEquals(List.of(new Group("STORM", 2, 0, 0, 0)), of());
    }

    @Test
    void regimeBeforeTheSessionCarriesIntoIt() {
        regime(500, "STORM");
        note(FROM, order(FROM), 100);
        assertEquals(List.of(new Group("STORM", 1, 1, 100, 100)), of());
    }

    @Test
    void ordersOutsideTheSessionAndOtherPeoplesOrdersDoNotCount() {
        note(FROM - 1, order(FROM - 1), 100);
        note(TO, order(TO), 100);
        long theirs = order(FROM + 5, OTHER, Order.Side.BUY);
        events.add(new Event.OrderAnnotated(FROM + 6, theirs, OTHER, "x", "RANGE", "CALM", 999));
        note(FROM + 7, order(FROM + 7), 50);
        assertEquals(List.of(new Group("CALM", 1, 1, 50, 50)), of());
    }

    @Test
    void theLatestNoteOnAnOrderCounts() {
        long id = order(FROM);
        note(FROM, id, 100);
        note(FROM + 50, id, 250);
        assertEquals(List.of(new Group("CALM", 1, 1, 250, 250)), of());
    }

    @Test
    void sameEventsGiveTheSameGroups() {
        note(FROM, order(FROM), 100);
        regime(2_000, "STORM");
        note(2_100, order(2_100), 300);
        assertEquals(of(), of());
    }
}
