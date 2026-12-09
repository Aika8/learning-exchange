package application.genui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import application.assistant.AdviceGuard;
import application.assistant.Assistant;
import engine.Balance;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** The chain: the model's plan, else the keyword rules, else a text answer; advice never gets through. */
class GenUiServiceTest {

    final FakeMarket m = new FakeMarket();
    final List<String> asked = new ArrayList<>();
    final List<String> textFor = new ArrayList<>();

    /** A stand-in for the model: returns a fixed plan, nothing, or throws. */
    ScreenPlanner model(Optional<ScreenPlan> plan, RuntimeException error) {
        return new ScreenPlanner() {
            @Override
            public Optional<ScreenPlan> plan(String question, String lang) {
                asked.add(question + "|" + lang);
                if (error != null) {
                    throw error;
                }
                return plan;
            }

            @Override
            public String origin() {
                return "CLAUDE";
            }

            @Override
            public String model() {
                return "claude-haiku-5-5";
            }
        };
    }

    GenUiService service(ScreenPlanner... planners) {
        ScreenResolver resolver = new ScreenResolver(m.service());
        List<ScreenPlanner> chain = new ArrayList<>(List.of(planners));
        chain.add(new KeywordPlanner(resolver::instruments));
        AdviceGuard guard = new AdviceGuard();
        return new GenUiService(chain, new PlanValidator(guard), resolver, guard, (account, q) -> {
            textFor.add(account + "|" + q.text());
            return new Assistant.Answer("Текстовый ответ", Assistant.Source.TEMPLATE, null, Assistant.disclaimer(q.lang()), false, List.of());
        });
    }

    static Optional<ScreenPlan> balancePlan(String title) {
        return Optional.of(new ScreenPlan("Деньги", List.of(new ScreenPlan.Block("summary", title, "account.balance", null, null, null, null))));
    }

    @Test
    void aValidModelPlanIsFilledWithMyData() {
        m.balances.put("acc-me", List.of(new Balance("SPARK", 700, 300)));
        Screen s = service(model(balancePlan("Ваши деньги"), null)).ask("acc-me", "сколько у меня денег", "ru");
        assertEquals("CLAUDE", s.origin());
        assertEquals("claude-haiku-5-5", s.model());
        assertNull(s.fallbackReason());
        assertFalse(s.guarded());
        assertEquals(new Screen.Amount(1_000, "SPARK"), s.blocks().getFirst().amount());
        assertEquals(List.of("сколько у меня денег|ru"), asked, "the model gets the question and the language only");
        assertTrue(s.disclaimer().contains("не инвестиционный совет"));
    }

    @Test
    void anInvalidModelPlanFallsBackToTheKeywordRules() {
        var bad = Optional.of(new ScreenPlan("x", List.of(new ScreenPlan.Block("table", "x", "account.balance", null, null, null, null))));
        Screen s = service(model(bad, null)).ask("acc-me", "какие купоны придут в этом месяце", "ru");
        assertEquals("RULES", s.origin());
        assertEquals("INVALID_PLAN", s.fallbackReason());
        assertEquals(List.of("summary", "list", "button"), s.blocks().stream().map(Screen.Block::type).toList());
    }

    @Test
    void aModelErrorOrNoPlanFallsBackAndSaysWhy() {
        assertEquals("MODEL_ERROR", service(model(null, new IllegalStateException("timeout"))).ask("acc-me", "coupons", "en").fallbackReason());
        Screen none = service(model(Optional.empty(), null)).ask("acc-me", "coupons", "en");
        assertEquals("NO_PLAN", none.fallbackReason());
        assertEquals("RULES", none.origin());
        assertEquals("Your coupons", none.title());
    }

    @Test
    void whenNobodyHasAPlanTheAssistantAnswersInText() {
        Screen s = service(model(Optional.empty(), null)).ask("acc-me", "расскажи анекдот", "ru");
        assertEquals("TEXT", s.origin());
        assertEquals("NO_PLAN", s.fallbackReason());
        assertEquals(List.of(new Screen.Block("text", null, null, null, null, null, null, null, null, "Текстовый ответ")), s.blocks());
        assertEquals(List.of("acc-me|расскажи анекдот"), textFor);
    }

    @Test
    void aQuestionAskingForAdviceNeverReachesAPlanner() {
        Screen s = service(model(balancePlan("x"), null)).ask("acc-me", "Что мне купить на эти деньги?", "ru");
        assertEquals("TEXT", s.origin());
        assertEquals("ADVICE_QUESTION", s.fallbackReason());
        assertTrue(s.guarded());
        assertTrue(asked.isEmpty());
    }

    @Test
    void aModelPlanWhoseTextLooksLikeAdviceIsDroppedAndMarkedGuarded() {
        m.balances.put("acc-me", List.of(new Balance("SPARK", 1, 0)));
        Screen s = service(model(balancePlan("Купите облигации"), null)).ask("acc-me", "сколько денег", "ru");
        assertEquals("RULES", s.origin());
        assertEquals("ADVICE_TEXT", s.fallbackReason());
        assertTrue(s.guarded());
        assertEquals("Деньги, SPARK", s.blocks().getFirst().title());
    }
}
