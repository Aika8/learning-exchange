package application.genui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import application.CandleProjection;
import application.StatementProjection;
import application.genui.GenUiCatalog.BlockType;
import application.genui.GenUiCatalog.Source;
import application.genui.GenUiCatalog.Target;
import engine.Balance;
import engine.Order;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Every number on a generated screen comes from the read models, for the caller's own account. */
class ScreenResolverTest {

    final FakeMarket m = new FakeMarket();
    final ScreenResolver r = new ScreenResolver(m.service());

    static PlanValidator.Valid data(BlockType t, Source s, int days, int limit, String instrument) {
        return new PlanValidator.Valid(t, "t", s, days, limit, instrument, null);
    }

    Screen.Block one(PlanValidator.Valid v) {
        return r.resolve("acc-me", List.of(v)).getFirst();
    }

    @Test
    void couponsAheadAreThePerUnitCouponTimesMyUnitsWithinTheBankDays() {
        m.balances.put("acc-me", List.of(new Balance("SPARK", 1_000, 0), new Balance("GBND", 3, 2), new Balance("CBND", 0, 0)));
        m.balances.put("acc-other", List.of(new Balance("CBND", 100, 0)));
        long in5days = m.now + 5 * FakeMarket.DAY;
        m.calendar.add(FakeMarket.coupon(in5days, "GBND-SPARK", 250));
        m.calendar.add(FakeMarket.coupon(in5days, "CBND-SPARK", 400)); // I hold none — someone else does
        m.calendar.add(FakeMarket.coupon(m.now + 40 * FakeMarket.DAY, "GBND-SPARK", 250)); // beyond 30 bank days

        Screen.Block list = one(data(BlockType.LIST, Source.COUPONS_UPCOMING, 30, 10, null));
        assertEquals("list", list.type());
        assertEquals("coupons.upcoming", list.source());
        assertEquals(List.of(new Screen.Row("GBND-SPARK", new Screen.Amount(1_250, "SPARK"), 5L, in5days, null)), list.rows());
        assertEquals(m.now + 30 * FakeMarket.DAY, m.calendarAsked[1]);

        Screen.Block total = one(data(BlockType.SUMMARY, Source.COUPONS_TOTAL, 30, 10, null));
        assertEquals(new Screen.Amount(1_250, "SPARK"), total.amount());
        assertEquals(new Screen.Amount(2_500, "SPARK"), one(data(BlockType.SUMMARY, Source.COUPONS_TOTAL, 60, 10, null)).amount());
    }

    @Test
    void aDefaultedBondPaysNoCouponAndAPaidOneIsNotAhead() {
        m.balances.put("acc-me", List.of(new Balance("GBND", 3, 0)));
        m.calendar.add(FakeMarket.coupon(m.now + FakeMarket.DAY, "GBND-SPARK", 250));
        m.defaulted.add("GBND-SPARK");
        assertEquals(List.of(), one(data(BlockType.LIST, Source.COUPONS_UPCOMING, 30, 10, null)).rows());
        assertEquals(0, one(data(BlockType.SUMMARY, Source.COUPONS_TOTAL, 30, 10, null)).amount().value());
    }

    @Test
    void balanceIsMyCashAvailablePlusReserved() {
        m.balances.put("acc-me", List.of(new Balance("SPARK", 12_345, 655), new Balance("SILK", 7, 0)));
        assertEquals(new Screen.Amount(13_000, "SPARK"), one(data(BlockType.SUMMARY, Source.ACCOUNT_BALANCE, 30, 10, null)).amount());
        assertTrue(m.calls.contains("balances:acc-me"));
        assertTrue(m.calls.stream().noneMatch(c -> c.startsWith("balances:") && !c.equals("balances:acc-me")));
    }

    @Test
    void positionsAreMyNonCashHoldingsWithTheLastPriceWhenThereIsOne() {
        m.balances.put("acc-me", List.of(new Balance("SPARK", 5, 0), new Balance("SILK", 7, 3), new Balance("GBND", 2, 0),
                new Balance("AMBER", 0, 0)));
        m.lastPrices.put("SILK-SPARK", 10_100L);
        var rows = one(data(BlockType.LIST, Source.PORTFOLIO_POSITIONS, 30, 10, null)).rows();
        assertEquals(List.of(new Screen.Row("SILK-SPARK", new Screen.Amount(10_100, "SPARK"), 10L, null, null),
                new Screen.Row("GBND-SPARK", null, 2L, null, null)), rows);
    }

    @Test
    void recentTradesAreMyTradeLinesNewestFirstUpToTheLimit() {
        for (int i = 1; i <= 4; i++) {
            m.lines.add(new StatementProjection.Line(i * 10L, StatementProjection.Kind.TRADE, "SILK-SPARK",
                    i % 2 == 0 ? Order.Side.SELL : Order.Side.BUY, 10_000L + i, (long) i, null, "SPARK", 0, 0, 0, 0, false, null));
            m.lines.add(new StatementProjection.Line(i * 10L + 1, StatementProjection.Kind.INTEREST, null, null, null, null, null,
                    "SPARK", 5, 0, 0, 0, false, null));
        }
        var rows = one(data(BlockType.LIST, Source.TRADES_RECENT, 30, 3, null)).rows();
        assertEquals(List.of(40L, 30L, 20L), rows.stream().map(Screen.Row::at).toList());
        assertEquals(new Screen.Row("SILK-SPARK", new Screen.Amount(10_004, "SPARK"), 4L, 40L, "SELL"), rows.getFirst());
    }

    @Test
    void aChartIsTheDailyClosesInTheQuoteCurrencyAndAButtonOnlyNavigates() {
        m.candles.add(new CandleProjection.Candle(0, 1, 3, 1, 2, 10));
        m.candles.add(new CandleProjection.Candle(60_000, 2, 5, 2, 4, 10));
        Screen.Block chart = one(data(BlockType.CHART, Source.PRICE_HISTORY, 30, 10, "SILK-SPARK"));
        assertEquals("SPARK", chart.asset());
        assertEquals(List.of(new Screen.Point(0, 2), new Screen.Point(60_000, 4)), chart.points());

        Screen.Block button = one(new PlanValidator.Valid(BlockType.BUTTON, "Открыть", null, 0, 0, "SILK-SPARK", Target.INSTRUMENT));
        assertEquals(new Screen.Block("button", "Открыть", null, null, null, null, null, "instrument", "SILK-SPARK", null), button);
        assertNull(button.amount());
    }
}
