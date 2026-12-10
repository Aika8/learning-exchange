package application.review;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import application.review.EntryContext.Kind;
import application.review.EntryContext.Row;
import engine.Event;
import engine.Order;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Entry context, idea A11 (LE-310), from hand-written journal events shaped as the engine writes them. */
class EntryContextTest {

    private static final String ME = "me";
    private static final String MM = "mm";
    private static final String OTHER = "other";
    private static final String SILK = "SILK-SPARK";
    private static final String AMBER = "AMBER-CLIFF";
    private static final long DAY = 60_000;
    private static final long FROM = 10 * DAY;
    private static final long TO = 20 * DAY;

    private final List<Event> events = new ArrayList<>();
    private long nextId = 1;

    /** Someone else's trade at {@code price}: the market's price history. */
    private void print(long ts, String instrument, long price) {
        long sell = nextId++;
        long buy = nextId++;
        events.add(new Event.OrderAccepted(ts, sell, MM, instrument, Order.Side.SELL, Order.Type.LIMIT, price, 1, null));
        events.add(new Event.OrderAccepted(ts, buy, OTHER, instrument, Order.Side.BUY, Order.Type.MARKET, 0, 1, null));
        events.add(new Event.TradeExecuted(ts, nextId++, instrument, buy, sell, OTHER, MM, price, 1, Order.Side.BUY, 0, 0, 0));
    }

    /** My market buy filled at {@code price}; returns its order id. */
    private long buy(long ts, String instrument, long price) {
        long ask = nextId++;
        long mine = nextId++;
        events.add(new Event.OrderAccepted(ts, ask, MM, instrument, Order.Side.SELL, Order.Type.LIMIT, price, 5, null));
        events.add(new Event.OrderAccepted(ts, mine, ME, instrument, Order.Side.BUY, Order.Type.MARKET, 0, 5, null));
        events.add(new Event.TradeExecuted(ts, nextId++, instrument, mine, ask, ME, MM, price, 5, Order.Side.BUY, 0, 0, 0));
        return mine;
    }

    private Row only() {
        List<Row> rows = EntryContext.of(events, ME, FROM, TO, DAY);
        assertEquals(1, rows.size(), rows::toString);
        return rows.getFirst();
    }

    @Test
    void anInsiderDisclosureShortlyBeforeTheEntryIsANewFact() {
        print(FROM, SILK, 10_000);
        events.add(new Event.InsiderTradeDisclosed(FROM + 1_000, SILK, "Master Orrin", "director", Order.Side.BUY, 100,
                10_000));
        long order = buy(FROM + 30_000, SILK, 10_050);

        Row row = only();
        assertEquals(order, row.orderId());
        assertEquals(Kind.NEW_FACT, row.kind());
        assertEquals("InsiderTradeDisclosed", row.fact());
        assertEquals(FROM + 1_000, row.factAt());
        assertEquals(0, row.moveBps());
    }

    @Test
    void aRateDecisionIsNewsForEveryInstrument() {
        events.add(new Event.RateDecided(FROM, 1, 500, 450, 475, 300));
        buy(FROM + DAY, AMBER, 2_000); // exactly one bank day later: still inside the window

        Row row = only();
        assertEquals(Kind.NEW_FACT, row.kind());
        assertEquals("RateDecided", row.fact());
        assertEquals(FROM, row.factAt());
    }

    @Test
    void aFallEveryoneSawIsASeenMove() {
        print(FROM - DAY, SILK, 10_000);
        print(FROM + 20_000, SILK, 9_000);
        buy(FROM + 30_000, SILK, 9_000);

        Row row = only();
        assertEquals(Kind.SEEN_MOVE, row.kind());
        assertEquals(-1_000, row.moveBps());
        assertNull(row.fact());
        assertEquals(0, row.factAt());
    }

    @Test
    void aRiseEveryoneSawIsASeenMoveToo() {
        print(FROM - DAY, SILK, 10_000);
        print(FROM + 20_000, SILK, 10_600); // +6% over the day, no fact
        buy(FROM + 30_000, SILK, 10_600);

        Row row = only();
        assertEquals(Kind.SEEN_MOVE, row.kind());
        assertEquals(600, row.moveBps());
    }

    @Test
    void aMoveOfExactlyMoveBpsCounts() {
        print(FROM - DAY, SILK, 10_000);
        print(FROM + 20_000, SILK, 10_000 + EntryContext.MOVE_BPS); // exactly MOVE_BPS on a base of 10 000
        buy(FROM + 30_000, SILK, 10_500);

        Row row = only();
        assertEquals(Kind.SEEN_MOVE, row.kind());
        assertEquals(EntryContext.MOVE_BPS, row.moveBps());
    }

    @Test
    void aQuietMarketIsNone() {
        print(FROM - DAY, SILK, 10_000);
        print(FROM + 20_000, SILK, 10_400); // +4%: below MOVE_BPS
        buy(FROM + 30_000, SILK, 10_400);

        assertEquals(Kind.NONE, only().kind());
    }

    @Test
    void whenBothApplyTheNewFactWins() {
        print(FROM - DAY, SILK, 10_000);
        print(FROM + 10_000, SILK, 12_000); // +20% over the day
        events.add(new Event.EarningsReported(FROM + 15_000, SILK, 1, 1, 1, 1, 0, 1, 0, 1, 100, 1));
        buy(FROM + 30_000, SILK, 12_000);

        Row row = only();
        assertEquals(Kind.NEW_FACT, row.kind());
        assertEquals("EarningsReported", row.fact());
        assertEquals(0, row.moveBps());
    }

    @Test
    void anOldFactOrOneAboutAnotherCompanyIsNotNew() {
        events.add(new Event.DividendDeclared(FROM - 2 * DAY, SILK, 50, FROM, FROM + DAY, FROM + 2 * DAY));
        events.add(new Event.DividendDeclared(FROM + 1_000, AMBER, 50, FROM + DAY, FROM + 2 * DAY, FROM + 3 * DAY));
        buy(FROM + 2_000, SILK, 10_000);

        assertEquals(Kind.NONE, only().kind());
    }

    @Test
    void aDividendDeclaredOnTheOwnInstrumentIsANewFact() {
        events.add(new Event.DividendDeclared(FROM + 1_000, SILK, 50, FROM + DAY, FROM + 2 * DAY, FROM + 3 * DAY));
        buy(FROM + 2_000, SILK, 10_000);

        Row row = only();
        assertEquals(Kind.NEW_FACT, row.kind());
        assertEquals("DividendDeclared", row.fact());
        assertEquals(FROM + 1_000, row.factAt());
    }

    @Test
    void insiderOrEarningsNewsAboutAnotherCompanyIsNotNew() {
        events.add(new Event.InsiderTradeDisclosed(FROM + 1_000, AMBER, "Master Orrin", "director", Order.Side.BUY, 100,
                2_000));
        events.add(new Event.EarningsReported(FROM + 1_500, AMBER, 1, 1, 1, 1, 0, 1, 0, 1, 100, 1));
        buy(FROM + 2_000, SILK, 10_000);

        assertEquals(Kind.NONE, only().kind());
    }

    @Test
    void ofSeveralFactsInTheWindowTheLatestIsNamed() {
        events.add(new Event.RateDecided(FROM + 1_000, 1, 500, 450, 475, 300));
        events.add(new Event.EarningsReported(FROM + 1_500, SILK, 1, 1, 1, 1, 0, 1, 0, 1, 100, 1));
        buy(FROM + 2_000, SILK, 10_000);

        Row row = only();
        assertEquals("EarningsReported", row.fact());
        assertEquals(FROM + 1_500, row.factAt());
    }

    @Test
    void theReferenceIsTheLastTradeAtOrBeforeOneDayEarlier() {
        long entry = FROM + 30_000;
        print(entry - 3 * DAY, SILK, 5_000);      // older: not the reference
        print(entry - DAY, SILK, 10_000);         // exactly one day before the entry: the reference
        print(entry - DAY + 1, SILK, 20_000);     // inside the day: not the reference
        print(FROM + 20_000, SILK, 10_100);       // the price at the entry
        buy(entry, SILK, 10_100);

        Row row = only();
        assertEquals(Kind.NONE, row.kind()); // +1% against the reference; against 5 000 or 20 000 it would be a move
        assertEquals(0, row.moveBps());
    }

    @Test
    void onlyOwnFilledNonGeneratedBuysInTheSessionAreEntries() {
        buy(FROM - 1, SILK, 10_000); // before the session
        events.add(new Event.OrderAccepted(FROM + 1, nextId++, ME, SILK, Order.Side.BUY, Order.Type.LIMIT, 1, 5, null));
        long kept = buy(FROM + 2, SILK, 10_000);
        long stop = nextId++;
        events.add(new Event.ConditionalTriggered(FROM + 3, nextId++, ME, 10_000, stop, null));
        events.add(new Event.OrderAccepted(FROM + 3, stop, ME, SILK, Order.Side.BUY, Order.Type.MARKET, 0, 5, null));
        long ask = nextId++;
        events.add(new Event.OrderAccepted(FROM + 3, ask, MM, SILK, Order.Side.SELL, Order.Type.LIMIT, 10_000, 5, null));
        events.add(new Event.TradeExecuted(FROM + 3, nextId++, SILK, stop, ask, ME, MM, 10_000, 5, Order.Side.BUY, 0, 0,
                0)); // my BUY generated by a conditional, accepted and filled: not an entry
        long mySell = nextId++;
        long bid = nextId++;
        events.add(new Event.OrderAccepted(FROM + 4, bid, MM, SILK, Order.Side.BUY, Order.Type.LIMIT, 10_000, 5, null));
        events.add(new Event.OrderAccepted(FROM + 4, mySell, ME, SILK, Order.Side.SELL, Order.Type.MARKET, 0, 5, null));
        events.add(new Event.TradeExecuted(FROM + 4, nextId++, SILK, bid, mySell, MM, ME, 10_000, 5, Order.Side.SELL, 0, 0,
                0)); // my own SELL, accepted and filled in the session: an exit, not an entry
        buy(TO, SILK, 10_000); // at the end: outside

        List<Row> rows = EntryContext.of(events, ME, FROM, TO, DAY);
        assertEquals(List.of(kept), rows.stream().map(Row::orderId).toList());
    }
}
