package application.review;

import static application.review.TradingMistakes.Code.B3_NO_REASON;
import static org.junit.jupiter.api.Assertions.assertEquals;

import application.review.TradingMistakes.Mistake;
import engine.Conditional;
import engine.Event;
import engine.Order;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** B3's "exit planned with the entry" window is one bank day when the caller knows the bank day (AUTO-20261204-9). */
class PlanWindowBankDayTest {

    private static final String ME = "me";
    private static final String MM = "mm";
    private static final String SILK = "SILK-SPARK";
    private static final long DAY = 60_000;
    private static final long FROM = 100 * DAY;
    private static final long TO = 1_000 * DAY;
    private static final long FILL = FROM + DAY;

    private final List<Event> events = new ArrayList<>();

    private void buyAtFill() {
        events.add(new Event.OrderAccepted(FILL, 1, MM, SILK, Order.Side.SELL, Order.Type.LIMIT, 10_000, 5, null));
        events.add(new Event.OrderAccepted(FILL, 2, ME, SILK, Order.Side.BUY, Order.Type.LIMIT, 10_000, 5, null));
        events.add(new Event.TradeExecuted(FILL, 3, SILK, 2, 1, ME, MM, 10_000, 5, Order.Side.BUY, 0, 0, 0));
    }

    private void stop(long ts) {
        events.add(new Event.ConditionalPlaced(ts, 4, ME, SILK, Conditional.Kind.STOP_MARKET, Order.Side.SELL, 5,
                9_000, 0, 0, 0, 0, null));
    }

    private List<Mistake> missingPlan() {
        return TradingMistakes.missingPlan(events, ME, FROM, TO, TradingMistakes.planWindow(DAY));
    }

    @Test
    void theWindowIsOneBankDay() {
        assertEquals(60_000, TradingMistakes.planWindow(60_000));
    }

    @Test
    void anExitRule0point9BankDayAfterTheFillWasPlanned() {
        buyAtFill();
        stop(FILL + DAY * 9 / 10);

        assertEquals(List.of(), missingPlan());
    }

    @Test
    void anExitRule1point1BankDaysAfterTheFillIsAnAfterthought() {
        buyAtFill();
        stop(FILL + DAY * 11 / 10);

        assertEquals(List.of(new Mistake(B3_NO_REASON, SILK, FILL, "filledAt=" + FILL + " planWindowMs=60000")),
                missingPlan());
    }

    @Test
    void theOldFourArgumentFormKeepsFiveSimMinutes() {
        buyAtFill();
        stop(FILL + DAY * 11 / 10);

        assertEquals(List.of(), TradingMistakes.missingPlan(events, ME, FROM, TO));
    }
}
