package application.review;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import engine.Accounts;
import engine.Event;
import engine.Instrument;
import engine.Order;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Series sums over hand-written journal events: compounding, fee drag, streaks, and what does not count. */
class SeriesSumsTest {

    private static final String ME = "me";
    private static final String MM = "mm";
    private static final String SILK = "SILK-SPARK";
    private static final String AMBER = "AMBER-SPARK";

    private final List<Event> events = new ArrayList<>();
    private long nextId = 1;

    private void buy(long ts, String account, String instrument, long qty, long price, long fee) {
        long mine = nextId++;
        long theirs = nextId++;
        events.add(new Event.OrderAccepted(ts, theirs, MM, instrument, Order.Side.SELL, Order.Type.LIMIT, price, qty, null));
        events.add(new Event.OrderAccepted(ts, mine, account, instrument, Order.Side.BUY, Order.Type.LIMIT, price, qty, null));
        events.add(new Event.TradeExecuted(ts, nextId++, instrument, mine, theirs, account, MM, price, qty, Order.Side.BUY,
                fee, 0, 0));
    }

    private void buy(long ts, String instrument, long qty, long price) {
        buy(ts, ME, instrument, qty, price, 0);
    }

    private void sell(long ts, String account, String instrument, long qty, long price, long fee) {
        long mine = nextId++;
        long theirs = nextId++;
        events.add(new Event.OrderAccepted(ts, theirs, MM, instrument, Order.Side.BUY, Order.Type.LIMIT, price, qty, null));
        events.add(new Event.OrderAccepted(ts, mine, account, instrument, Order.Side.SELL, Order.Type.LIMIT, price, qty, null));
        events.add(new Event.TradeExecuted(ts, nextId++, instrument, theirs, mine, MM, account, price, qty, Order.Side.SELL,
                0, fee, 0));
    }

    private void sell(long ts, String instrument, long qty, long price) {
        sell(ts, ME, instrument, qty, price, 0);
    }

    private SeriesSums.Result of(long from, long to) {
        return SeriesSums.of(events, Instrument.ALL, ME, from, to);
    }

    @Test
    void minusTenThenPlusTenIsBelowWhereItStartedWhileThePlainSumIsZero() {
        buy(1_000, SILK, 10, 10_000);
        sell(2_000, SILK, 10, 9_000);   // −10%
        buy(3_000, SILK, 10, 9_000);
        sell(4_000, SILK, 10, 9_900);   // +10%

        SeriesSums.Result r = of(0, 10_000);

        assertEquals(List.of(-1_000L, 1_000L), r.sales().stream().map(SeriesSums.Sale::returnBps).toList());
        assertEquals(0, r.sumBps());
        assertEquals(9_900, r.compoundedBps()); // 10 000 × 0.9 × 1.1
        assertTrue(r.compoundedBps() < 10_000);
        assertEquals(1, r.longestLosing());
        assertEquals(1, r.longestWinning());
    }

    @Test
    void feesTurnASmallGrossGainIntoANetLoss() {
        buy(1_000, ME, SILK, 10, 10_000, 0);
        sell(2_000, ME, SILK, 10, 10_010, 150); // gross +100, fee 150

        SeriesSums.Result r = of(0, 10_000);

        assertEquals(100, r.grossPnl());
        assertEquals(150, r.fees());
        assertEquals(-50, r.netPnl());
        assertEquals(15_000L, r.feesBpsOfGross()); // the fees took 150% of the gross gain
        assertEquals(-5, r.sales().getFirst().returnBps()); // −50 / 100 000, rounded toward minus infinity
        assertEquals(9_995, r.compoundedBps());
        assertEquals(1, r.longestLosing());
        assertEquals(0, r.longestWinning());
    }

    @Test
    void theBuyFeeStaysInTheCostAndTheFeeShareIsNullWithoutAGrossGain() {
        buy(1_000, ME, SILK, 10, 10_000, 100);
        sell(2_000, ME, SILK, 10, 9_000, 90);

        SeriesSums.Result r = of(0, 10_000);

        SeriesSums.Sale sale = r.sales().getFirst();
        assertEquals(100_100, sale.cost());
        assertEquals(-10_190, sale.realisedPnl());
        assertEquals(-1_018, sale.returnBps()); // −10 190 × 10 000 / 100 100 = −1 017.98…, rounded toward minus infinity
        assertNull(r.feesBpsOfGross());
    }

    @Test
    void theLongestLosingAndWinningStreaksAreCounted() {
        long ts = 1_000;
        long[] exits = {11_000, 9_000, 9_500, 10_000, 9_000, 10_500, 11_000, 12_000, 9_000};
        for (long exit : exits) {
            buy(ts, SILK, 10, 10_000);
            sell(ts + 100, SILK, 10, exit);
            ts += 1_000;
        }
        // W L L 0 L W W W L: the flat sale neither ends nor extends the losing run.

        SeriesSums.Result r = of(0, 100_000);

        assertEquals(9, r.sales().size());
        assertEquals(3, r.longestLosing());
        assertEquals(3, r.longestWinning());
    }

    @Test
    void onlyOwnSpotSalesInTheSessionCountWithTheCostBasisFromBefore() {
        buy(1_000, SILK, 20, 10_000);                 // before the session: the basis
        sell(2_000, SILK, 10, 12_000);                // before the session: not counted
        sell(6_000, Accounts.marginAccount(ME, 1), AMBER, 5, 50_000, 0); // margin: not counted
        sell(7_000, SILK, 10, 11_000);                // counted: +10% on the earlier basis
        sell(20_000, SILK, 1, 11_000);                // after the session: not counted

        SeriesSums.Result r = of(5_000, 10_000);

        assertEquals(1, r.sales().size());
        assertEquals(SILK, r.sales().getFirst().instrument());
        assertEquals(1_000, r.sumBps());
        assertEquals(11_000, r.compoundedBps());
    }

    @Test
    void anEmptySessionIsWhereItStarted() {
        SeriesSums.Result r = of(0, 10_000);

        assertEquals(List.of(), r.sales());
        assertEquals(0, r.sumBps());
        assertEquals(10_000, r.compoundedBps());
        assertNull(r.feesBpsOfGross());
        assertEquals(0, r.longestLosing());
        assertEquals(0, r.longestWinning());
    }
}
