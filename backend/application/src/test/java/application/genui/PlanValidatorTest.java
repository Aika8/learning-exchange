package application.genui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import application.assistant.AdviceGuard;
import application.genui.GenUiCatalog.BlockType;
import application.genui.GenUiCatalog.Source;
import application.genui.GenUiCatalog.Target;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** ADR-0042: a plan passes only when every block is on the allow-list; one bad block rejects the screen. */
class PlanValidatorTest {

    static final Set<String> INSTRUMENTS = Set.of("SILK-SPARK", "GBND-SPARK");
    final PlanValidator v = new PlanValidator(new AdviceGuard());

    static ScreenPlan.Block block(String type, String title, String source, Integer days, Integer limit, String instrument, String target) {
        return new ScreenPlan.Block(type, title, source, days, limit, instrument, target);
    }

    static ScreenPlan plan(ScreenPlan.Block... blocks) {
        return new ScreenPlan("Купоны", List.of(blocks));
    }

    PlanValidator.Result check(ScreenPlan.Block... blocks) {
        return v.validate(plan(blocks), INSTRUMENTS);
    }

    @Test
    void aPlanFromTheCatalogPassesWithDefaultsFilledIn() {
        var r = check(block("list", "Даты", "coupons.upcoming", null, null, null, null),
                block("summary", "Всего", "coupons.total", 7, null, null, null),
                block("list", "Сделки", "trades.recent", null, 5, null, null),
                block("chart", "Шёлк", "price.history", null, null, "SILK-SPARK", null),
                block("button", "Облигации", null, null, null, "GBND-SPARK", "bonds"));
        assertTrue(r.ok(), r.problem());
        assertEquals("Купоны", r.title());
        assertEquals(new PlanValidator.Valid(BlockType.LIST, "Даты", Source.COUPONS_UPCOMING, 30, 10, null, null), r.blocks().get(0));
        assertEquals(7, r.blocks().get(1).days());
        assertEquals(5, r.blocks().get(2).limit());
        assertEquals(Target.BONDS, r.blocks().get(4).target());
    }

    @Test
    void anUnknownBlockTypeIsRejected() {
        var r = check(block("table", "x", "coupons.upcoming", null, null, null, null));
        assertFalse(r.ok());
        assertTrue(r.problem().contains("unknown block type"), r.problem());
    }

    @Test
    void aSourceOffTheAllowListIsRejected() {
        assertFalse(check(block("list", "x", "accounts.all", null, null, null, null)).ok());
        assertFalse(check(block("list", "x", null, null, null, null, null)).ok());
    }

    @Test
    void aBlockCannotShowASourceOfAnotherShape() {
        assertFalse(check(block("summary", "x", "coupons.upcoming", null, null, null, null)).ok());
        assertFalse(check(block("chart", "x", "account.balance", null, null, null, null)).ok());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, 366})
    void daysOutOfRangeAreRejected(int days) {
        assertFalse(check(block("list", "x", "coupons.upcoming", days, null, null, null)).ok());
    }

    @Test
    void parametersOnlyWhereTheSourceTakesThem() {
        assertFalse(check(block("summary", "x", "account.balance", 30, null, null, null)).ok(), "balance takes no days");
        assertFalse(check(block("list", "x", "trades.recent", null, 21, null, null)).ok(), "limit at most 20");
        assertFalse(check(block("list", "x", "coupons.upcoming", null, 5, null, null)).ok(), "coupons take no limit");
        assertFalse(check(block("list", "x", "portfolio.positions", null, null, "SILK-SPARK", null)).ok());
        assertFalse(check(block("chart", "x", "price.history", null, null, null, null)).ok(), "chart needs an instrument");
        assertFalse(check(block("chart", "x", "price.history", null, null, "NOPE-SPARK", null)).ok(), "unknown instrument");
        assertFalse(check(block("list", "x", "trades.recent", null, null, null, "home")).ok(), "data blocks take no target");
    }

    @Test
    void aButtonOnlyOpensAnExistingScreen() {
        assertFalse(check(block("button", "Купить", null, null, null, null, "order")).ok(), "no order screen target");
        assertFalse(check(block("button", null, null, null, null, null, "home")).ok(), "needs a label");
        assertFalse(check(block("button", "x", "account.balance", null, null, null, "home")).ok(), "takes no source");
        assertFalse(check(block("button", "x", null, null, null, "SILK-SPARK", "statement")).ok(), "statement takes no instrument");
        assertTrue(check(block("button", "Выписка", null, null, null, null, "statement")).ok());
    }

    @Test
    void emptyOrOversizedPlansAndMissingTitlesAreRejected() {
        assertFalse(v.validate(null, INSTRUMENTS).ok());
        assertFalse(v.validate(new ScreenPlan("t", List.of()), INSTRUMENTS).ok());
        var b = block("summary", "x", "account.balance", null, null, null, null);
        assertFalse(v.validate(new ScreenPlan("t", Collections.nCopies(7, b)), INSTRUMENTS).ok());
        assertFalse(v.validate(new ScreenPlan(" ", List.of(b)), INSTRUMENTS).ok());
        assertFalse(v.validate(new ScreenPlan("x".repeat(61), List.of(b)), INSTRUMENTS).ok());
        assertFalse(check(block("summary", "x".repeat(61), "account.balance", null, null, null, null)).ok());
    }

    @Test
    void textThatLooksLikeAdviceRejectsThePlanAndSaysSo() {
        var r = check(block("summary", "Купите ещё облигаций", "account.balance", null, null, null, null));
        assertFalse(r.ok());
        assertTrue(r.advice());
        var title = v.validate(new ScreenPlan("You should buy SILK now", List.of(block("summary", "Cash", "account.balance", null, null, null, null))), INSTRUMENTS);
        assertTrue(title.advice());
        var label = check(block("button", "Sell now", null, null, null, "SILK-SPARK", "instrument"));
        assertTrue(label.advice());
    }
}
