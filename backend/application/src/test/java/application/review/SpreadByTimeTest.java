package application.review;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import application.review.SpreadByTime.Quarter;
import application.review.SpreadByTime.Report;
import application.review.SpreadByTime.Row;
import engine.Event;
import engine.Instrument;
import engine.Order;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Spread by quarter of the sim day, from hand-written journal events with a known mid. */
class SpreadByTimeTest {

    private static final String ME = "me";
    private static final String MM = "mm";
    private static final String SILK = "SILK-SPARK";
    private static final long EPOCH = 1_000;
    private static final long DAY = 60_000; // quarters of 15 000

    private final List<Event> events = new ArrayList<>();
    private long nextId = 1;

    private void buy(long ts, long qty, long price, long mid) {
        long mine = nextId++;
        long theirs = nextId++;
        events.add(new Event.TradeExecuted(ts, nextId++, SILK, mine, theirs, ME, MM, price, qty, Order.Side.BUY, 0, 0, mid));
    }

    private void sell(long ts, long qty, long price, long mid) {
        long mine = nextId++;
        long theirs = nextId++;
        events.add(new Event.TradeExecuted(ts, nextId++, SILK, theirs, mine, MM, ME, price, qty, Order.Side.SELL, 0, 0, mid));
    }

    private Report report(long from, long to) {
        return SpreadByTime.of(events, Instrument.ALL, ME, from, to, EPOCH, DAY);
    }

    @Test
    void tradesInTwoQuartersGiveSumsPerQuarter() {
        buy(EPOCH + 1_000, 10, 10_100, 10_000);          // DAWN: spread 1 000 on notional 101 000
        buy(EPOCH + 2_000, 10, 10_050, 10_000);          // DAWN: spread 500 on notional 100 500
        sell(EPOCH + DAY + 31_000, 20, 11_000, 11_010);  // next day, MIDDAY: spread 200 on notional 220 000

        Report r = report(0, 10 * DAY);

        Row dawn = r.quarters().get(0);
        assertEquals(new Row(Quarter.DAWN, 2, 201_500, 1_500, 74L), dawn); // 1 500 × 10 000 / 201 500 = 74.4
        assertEquals(new Row(Quarter.MORNING, 0, 0, 0, null), r.quarters().get(1));
        assertEquals(new Row(Quarter.MIDDAY, 1, 220_000, 200, 9L), r.quarters().get(2)); // 9.09
        assertEquals(new Row(Quarter.EVENING, 0, 0, 0, null), r.quarters().get(3));

        assertEquals(1_700, r.spreadPaid());
        assertEquals(220_000 - 201_500, r.realisedPnl()); // average cost, no fees
        assertEquals(1_700L * 10_000 / 18_500, r.spreadOfResultBps());
    }

    @Test
    void aSessionWithNoTradesGivesFourEmptyQuarters() {
        buy(EPOCH + 1_000, 10, 10_100, 10_000); // before the session

        Report r = report(DAY, 2 * DAY);

        assertEquals(List.of(Quarter.values()), r.quarters().stream().map(Row::quarter).toList());
        for (Row row : r.quarters()) {
            assertEquals(new Row(row.quarter(), 0, 0, 0, null), row);
        }
        assertEquals(0, r.spreadPaid());
        assertNull(r.spreadOfResultBps());
    }

    @Test
    void theSessionBoundsAreInclusiveExclusive() {
        buy(DAY, 1, 100, 99);
        buy(2 * DAY, 1, 100, 99);

        Report r = report(DAY, 2 * DAY);

        assertEquals(1, r.quarters().stream().mapToLong(Row::trades).sum());
    }

    @Test
    void quarterBoundariesAndTimesBeforeTheEpoch() {
        assertEquals(0, SpreadByTime.quarterOf(EPOCH, EPOCH, DAY));
        assertEquals(0, SpreadByTime.quarterOf(EPOCH + 14_999, EPOCH, DAY));
        assertEquals(1, SpreadByTime.quarterOf(EPOCH + 15_000, EPOCH, DAY));
        assertEquals(2, SpreadByTime.quarterOf(EPOCH + 30_000, EPOCH, DAY));
        assertEquals(3, SpreadByTime.quarterOf(EPOCH + 59_999, EPOCH, DAY));
        assertEquals(0, SpreadByTime.quarterOf(EPOCH + DAY, EPOCH, DAY));
        assertEquals(3, SpreadByTime.quarterOf(EPOCH - 1, EPOCH, DAY));
    }

    @Test
    void aTradeWithoutAMidCountsItsNotionalButNoSpread() {
        buy(EPOCH + 50_000, 2, 500, 0);

        Row evening = report(0, DAY * 10).quarters().get(3);

        assertEquals(new Row(Quarter.EVENING, 1, 1_000, 0, 0L), evening);
    }
}
