package application.genui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import application.assistant.AdviceGuard;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** The offline planner's plans pass the same validator as the model's. */
class KeywordPlannerTest {

    final KeywordPlanner p = new KeywordPlanner(() -> List.of("SILK-SPARK", "GBND-SPARK"));
    final PlanValidator v = new PlanValidator(new AdviceGuard());

    List<String> sources(String q, String lang) {
        ScreenPlan plan = p.plan(q, lang).orElseThrow();
        assertTrue(v.validate(plan, Set.of("SILK-SPARK", "GBND-SPARK")).ok(), q);
        return plan.blocks().stream().map(b -> b.source() == null ? "button:" + b.target() : b.source()).toList();
    }

    @Test
    void couponsThisMonthInRussianAndEnglish() {
        assertEquals(List.of("coupons.total", "coupons.upcoming", "button:bonds"), sources("Какие купоны мне придут в этом месяце?", "ru"));
        assertEquals(List.of("coupons.total", "coupons.upcoming", "button:bonds"), sources("Which coupons will I get this month?", "en"));
        assertEquals(30, p.plan("купоны в этом месяце", "ru").orElseThrow().blocks().getFirst().days());
        assertEquals(7, p.plan("купоны на этой неделе", "ru").orElseThrow().blocks().getFirst().days());
        assertEquals(365, p.plan("coupons this year", "en").orElseThrow().blocks().getFirst().days());
        assertEquals(365, p.plan("купоны в этом году", "ru").orElseThrow().blocks().getFirst().days());
        assertEquals(30, p.plan("купоны, погода", "ru").orElseThrow().blocks().getFirst().days(), "«погода» is not «год»");
    }

    @Test
    void balancePortfolioTradesAndAPriceChart() {
        assertEquals(List.of("account.balance"), sources("Сколько у меня денег?", "ru"));
        assertEquals(List.of("portfolio.positions"), sources("What is in my portfolio?", "en"));
        assertEquals(List.of("trades.recent", "button:statement"), sources("мои последние сделки", "ru"));
        assertEquals(List.of("price.history", "button:instrument"), sources("покажи график цены silk", "ru"));
        assertEquals("SILK-SPARK", p.plan("SILK-SPARK price chart", "en").orElseThrow().blocks().getFirst().instrument());
    }

    @Test
    void englishTitlesForEnglishAndNoPlanForUnknownWords() {
        assertEquals("Your coupons", p.plan("coupons", "en").orElseThrow().title());
        assertEquals("Ваши купоны", p.plan("купоны", "ru").orElseThrow().title());
        assertTrue(p.plan("Расскажи анекдот", "ru").isEmpty());
        assertTrue(p.plan(null, "ru").isEmpty());
    }
}
