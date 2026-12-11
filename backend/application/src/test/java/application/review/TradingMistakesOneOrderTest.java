package application.review;

import static application.review.TradingMistakes.Code.B6_AVERAGING_DOWN;
import static org.junit.jupiter.api.Assertions.assertEquals;

import application.review.TradingMistakes.Mistake;
import engine.Event;
import engine.Instrument;
import engine.Order;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * B6 and one buy order that fills in several trades (AUTO-20261210-4): on 8091 a fresh account's only buy, a market
 * order of 3 that walked the book, was listed as averaging down, because the cost of its first pieces included their
 * fee. The pieces of one order are one decision; only a later order placed on a losing holding is averaging down.
 */
class TradingMistakesOneOrderTest {

    private static final String ME = "me";
    private static final String MM = "mm";
    private static final String SILK = "SILK-SPARK";
    private static final long DAY = 60_000;
    private static final long FEE = 8;

    private final List<Event> events = new ArrayList<>();
    private long nextId = 1;

    /** One own MARKET BUY order of the summed qty, filled by one trade per price against a resting MM ask, with a fee. */
    private long marketBuy(long ts, long qtyPerFill, long... prices) {
        long mine = nextId++;
        events.add(new Event.OrderAccepted(ts, mine, ME, SILK, Order.Side.BUY, Order.Type.MARKET, 0,
                qtyPerFill * prices.length, null));
        for (long price : prices) {
            long theirs = nextId++;
            events.add(new Event.OrderAccepted(ts, theirs, MM, SILK, Order.Side.SELL, Order.Type.LIMIT, price, qtyPerFill,
                    null));
            events.add(new Event.TradeExecuted(ts, nextId++, SILK, mine, theirs, ME, MM, price, qtyPerFill,
                    Order.Side.BUY, FEE, 0, 0));
        }
        return mine;
    }

    private List<Mistake> b6() {
        return TradingMistakes.find(events, Instrument.ALL, ME, 0, 1_000 * DAY, DAY).stream()
                .filter(m -> m.code() == B6_AVERAGING_DOWN)
                .toList();
    }

    @Test
    void oneOrderFilledAtEqualPricesOnAnEmptyHoldingIsNotAveragingDown() {
        marketBuy(1_000, 1, 10_010, 10_010, 10_010);

        assertEquals(List.of(), b6());
    }

    @Test
    void oneOrderFilledAtRisingPricesOnAnEmptyHoldingIsNotAveragingDown() {
        marketBuy(1_000, 1, 10_000, 10_010);
        marketBuy(5_000, 2, 10_020, 10_030, 10_030); // a second order, above the cost: not a loss either

        assertEquals(List.of(), b6());
    }

    @Test
    void aSecondOrderBelowTheCostOfTheFirstIsAveragingDownOnce() {
        marketBuy(1_000, 1, 10_000, 10_010);
        marketBuy(5_000, 1, 9_000, 9_000, 9_010);

        List<Mistake> b6 = b6();
        assertEquals(1, b6.size(), b6.toString());
        assertEquals(5_000, b6.get(0).at());
        // the holding before the second order: 2 at 10000 + 10010 + two fees of 8 = 20026
        assertEquals("price=9000 avgCost=10013 held=2 added=1", b6.get(0).detail());
    }
}
