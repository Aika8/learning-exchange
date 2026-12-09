package app.review;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import application.InMemoryJournal;
import application.TradingService;
import application.review.TradingMistakes;
import application.review.TradingMistakes.Code;
import application.review.TradingMistakes.Mistake;
import engine.Event;
import engine.Instrument;
import engine.Order;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * AUTO-20261205-3: the session review ({@code GET /session-review}) serves B3 (no reason written, no exit planned)
 * from {@link TradingMistakes#missingPlan} next to the codes of {@link TradingMistakes#find}, all in time order.
 */
class SessionMistakesB3Test {

    private static final String ME = "me";
    private static final String MM = "mm";
    private static final String SILK = "SILK-SPARK";
    private static final long DAY = 60_000;
    private static final long MIN = 60_000; // one simulation minute
    private static final long FROM = 100 * MIN;
    private static final long TO = 1_000 * MIN;

    private final List<Event> events = new ArrayList<>();
    private long nextId = 1;

    /** My filled BUY limit order against the market maker; returns its order id. */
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

    private void regime(long ts, String regime) {
        events.add(new Event.MarketRegimeChanged(ts, regime, "STORM".equals(regime) ? 300 : 100));
    }

    private List<Mistake> review() {
        InMemoryJournal journal = new InMemoryJournal();
        journal.append(events);
        TradingService market = mock(TradingService.class);
        when(market.instruments()).thenReturn(Instrument.ALL);
        when(market.savingsProduct()).thenReturn(new TradingService.SavingsProduct("SILK", 0, DAY));
        return new SessionMistakes(journal, market).find(ME, FROM, TO);
    }

    private static List<Mistake> only(List<Mistake> found, Code code) {
        return found.stream().filter(m -> m.code() == code).toList();
    }

    @Test
    void anEntryWithNoNoteAndNoExitRuleIsB3() {
        buy(FROM + MIN, 5, 10_000);

        List<Mistake> b3 = only(review(), Code.B3_NO_REASON);
        assertEquals(List.of(new Mistake(Code.B3_NO_REASON, SILK, FROM + MIN, "filledAt=" + (FROM + MIN)
                + " planWindowMs=" + TradingMistakes.planWindow(DAY))), b3);
    }

    @Test
    void theSameEntryWithAWrittenReasonIsNotB3() {
        long entry = buy(FROM + MIN, 5, 10_000);
        note(FROM + MIN, entry, "breakout above the range");

        assertEquals(List.of(), only(review(), Code.B3_NO_REASON));
    }

    @Test
    void b3AndTheOtherCodesComeInTimeOrder() {
        buy(FROM + MIN, 5, 10_000);                  // no note: B3 at FROM + MIN
        regime(FROM + MIN + 1, "STORM");
        long second = buy(FROM + 2 * MIN, 5, 10_000); // in the storm: B9 at FROM + 2 MIN
        note(FROM + 2 * MIN, second, "storm dip");    // reasoned: no B3 for it

        List<Mistake> found = review();
        List<Code> b3b9 = found.stream()
                .map(Mistake::code)
                .filter(c -> c == Code.B3_NO_REASON || c == Code.B9_IN_STORM)
                .toList();
        assertEquals(List.of(Code.B3_NO_REASON, Code.B9_IN_STORM), b3b9, found.toString());
        for (int i = 1; i < found.size(); i++) {
            assertTrue(found.get(i - 1).at() <= found.get(i).at(), found.toString());
        }
    }
}
