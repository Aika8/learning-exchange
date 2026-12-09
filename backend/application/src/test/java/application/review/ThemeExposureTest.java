package application.review;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import application.review.ThemeExposure.FundState;
import application.review.ThemeExposure.Report;
import application.review.ThemeExposure.Theme;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ThemeExposureTest {

    private static final Map<String, FundState> IDX = Map.of("IDX-SPARK",
            new FundState(1_000, Map.of("SILK", 2_000L, "FORGE", 2_000L), 3_500_000));

    private static Theme theme(Report r, String company) {
        return r.themes().stream().filter(t -> t.company().equals(company)).findFirst().orElseThrow();
    }

    @Test
    void stockAndFundOnTheSameCompanyAreOneBet() {
        Report r = ThemeExposure.at(Map.of("SILK-SPARK", 100L, "IDX-SPARK", 10L),
                Map.of("SILK-SPARK", 1_000L, "FORGE-SPARK", 1_500L, "IDX-SPARK", 8_600L), IDX);

        Theme silk = theme(r, "SILK-SPARK");
        assertEquals(100_000 + 20_000, silk.exposure());
        assertEquals(2, silk.positions());
        assertEquals(8_000, silk.shareBps());
        assertTrue(silk.oneBet());

        Theme forge = theme(r, "FORGE-SPARK");
        assertEquals(30_000, forge.exposure());
        assertEquals(1, forge.positions());
        assertEquals(2_000, forge.shareBps());
        assertFalse(forge.oneBet());

        assertEquals(150_000, r.lookThroughValue());
        assertEquals(35_000, r.fundCash());
        assertEquals(1_000, r.premium());
    }

    @Test
    void exposuresAddUpToLookThroughAndWithCashAndPremiumToMarketValue() {
        Map<String, Long> positions = Map.of("SILK-SPARK", 7L, "FORGE-SPARK", 3L, "IDX-SPARK", 11L, "ACT-SPARK", 5L);
        Map<String, Long> prices = Map.of("SILK-SPARK", 1_013L, "FORGE-SPARK", 1_517L, "IDX-SPARK", 8_123L,
                "ACT-SPARK", 7_001L);
        Map<String, FundState> funds = Map.of(
                "IDX-SPARK", new FundState(997, Map.of("SILK", 1_999L, "FORGE", 2_003L), 3_499_999),
                "ACT-SPARK", new FundState(703, Map.of("SILK", 601L, "FORGE", 1_597L), 2_999_997));
        Report r = ThemeExposure.at(positions, prices, funds);

        assertEquals(r.lookThroughValue(), r.themes().stream().mapToLong(Theme::exposure).sum());
        long market = 7 * 1_013 + 3 * 1_517 + 11 * 8_123 + 5 * 7_001;
        assertEquals(market, r.lookThroughValue() + r.fundCash() + r.premium());
    }

    @Test
    void divisionsRoundDownAndTheRemainderGoesToThePremium() {
        Map<String, FundState> funds = Map.of("IDX-SPARK", new FundState(3, Map.of("SILK", 1L), 10));
        Report r = ThemeExposure.at(Map.of("IDX-SPARK", 1L), Map.of("SILK-SPARK", 1_000L, "IDX-SPARK", 337L), funds);

        assertEquals(333, theme(r, "SILK-SPARK").exposure());
        assertEquals(3, r.fundCash());
        assertEquals(1, r.premium());
        assertEquals(10_000, theme(r, "SILK-SPARK").shareBps());
        assertFalse(theme(r, "SILK-SPARK").oneBet(), "one position is not several bets on one thing");
    }

    @Test
    void aDiscountIsANegativePremium() {
        Report r = ThemeExposure.at(Map.of("IDX-SPARK", 1L),
                Map.of("SILK-SPARK", 1_000L, "FORGE-SPARK", 1_500L, "IDX-SPARK", 8_400L), IDX);
        assertEquals(-100, r.premium());
    }

    @Test
    void bondsFxAndCashAreOutside() {
        Report r = ThemeExposure.at(Map.of("HBND-SPARK", 10L, "SPARK", 1_000_000L, "SILK-SPARK", 1L),
                Map.of("HBND-SPARK", 100_000L, "SILK-SPARK", 1_000L), Map.of());
        assertEquals(1, r.themes().size());
        assertEquals(1_000, r.lookThroughValue());
        assertEquals(0, r.fundCash());
        assertEquals(0, r.premium());
    }

    @Test
    void belowTheThresholdTwoFeedersAreNotOneBet() {
        // SILK: 10 000 stock + 20 000 via the fund = 30 000 of 60 000 → 50%, under ONE_BET_BPS.
        Report r = ThemeExposure.at(Map.of("SILK-SPARK", 10L, "IDX-SPARK", 10L, "FORGE-SPARK", 0L),
                Map.of("SILK-SPARK", 1_000L, "FORGE-SPARK", 1_500L, "IDX-SPARK", 8_500L), IDX);
        Theme silk = theme(r, "SILK-SPARK");
        assertEquals(30_000, silk.exposure());
        assertEquals(2, silk.positions());
        assertEquals(5_000, silk.shareBps());
        assertFalse(silk.oneBet());
    }

    @Test
    void exactlyAtTheThresholdTwoFeedersAreOneBet() {
        // SILK: 25 000 stock + 20 000 via the fund = 45 000 of 75 000 → exactly ONE_BET_BPS.
        Report r = ThemeExposure.at(Map.of("SILK-SPARK", 25L, "IDX-SPARK", 10L),
                Map.of("SILK-SPARK", 1_000L, "FORGE-SPARK", 1_500L, "IDX-SPARK", 8_500L), IDX);
        Theme silk = theme(r, "SILK-SPARK");
        assertEquals(45_000, silk.exposure());
        assertEquals(2, silk.positions());
        assertEquals(ThemeExposure.ONE_BET_BPS, silk.shareBps());
        assertTrue(silk.oneBet());
    }

    @Test
    void aZeroQuantityPositionDoesNotFeedItsCompany() {
        Report r = ThemeExposure.at(Map.of("FORGE-SPARK", 0L, "IDX-SPARK", 10L),
                Map.of("SILK-SPARK", 1_000L, "FORGE-SPARK", 1_500L, "IDX-SPARK", 8_500L), IDX);
        Theme forge = theme(r, "FORGE-SPARK");
        assertEquals(30_000, forge.exposure());
        assertEquals(1, forge.positions());
        assertFalse(forge.oneBet());
    }

    @Test
    void missingPricesAndEmptyFundsAreLeftOut() {
        Report r = ThemeExposure.at(Map.of("SILK-SPARK", 5L, "IDX-SPARK", 3L),
                Map.of("IDX-SPARK", 8_500L), Map.of("IDX-SPARK", new FundState(0, Map.of("SILK", 1L), 0)));
        assertTrue(r.themes().isEmpty());
        assertEquals(0, r.lookThroughValue());
    }
}
