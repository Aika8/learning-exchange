package application.genui;

import application.assistant.AdviceGuard;
import application.assistant.Assistant;
import java.util.List;
import java.util.Optional;

/**
 * Answers a question with a screen. Planners are tried in order (Claude, then the keyword rules); the first plan that
 * passes {@link PlanValidator} is filled with the person's data by {@link ScreenResolver}. When none does — no plan,
 * an error or timeout, an invalid plan, or text that looks like advice — the assistant of ADR-0013 answers in one
 * {@code text} block. A question that asks for advice never reaches a planner.
 *
 * <p>Pattern: Chain of responsibility (planner → planner → text answer). See docs/adr/0042-mobile-generative-ui.md.
 */
public final class GenUiService {

    private final List<ScreenPlanner> planners;
    private final PlanValidator validator;
    private final ScreenResolver resolver;
    private final AdviceGuard guard;
    private final TextAnswer textAnswer;

    /** The last step of the chain: the assistant of ADR-0013 with the person's facts. */
    public interface TextAnswer {
        Assistant.Answer answer(String accountId, Assistant.Question question);
    }

    public GenUiService(List<ScreenPlanner> planners, PlanValidator validator, ScreenResolver resolver, AdviceGuard guard,
                        TextAnswer textAnswer) {
        this.planners = List.copyOf(planners);
        this.validator = validator;
        this.resolver = resolver;
        this.guard = guard;
        this.textAnswer = textAnswer;
    }

    public Screen ask(String accountId, String question, String lang) {
        String language = "en".equals(lang) ? "en" : "ru";
        if (guard.asksForAdvice(question)) {
            return text(accountId, question, language, "ADVICE_QUESTION", true);
        }
        String reason = null;
        boolean guarded = false;
        for (ScreenPlanner planner : planners) {
            Optional<ScreenPlan> plan;
            try {
                plan = planner.plan(question, language);
            } catch (RuntimeException e) {
                reason = reason == null ? "MODEL_ERROR" : reason;
                continue;
            }
            if (plan == null || plan.isEmpty()) {
                reason = reason == null ? "NO_PLAN" : reason;
                continue;
            }
            PlanValidator.Result r = validator.validate(plan.get(), resolver.instruments());
            if (!r.ok()) {
                guarded |= r.advice();
                reason = reason == null ? (r.advice() ? "ADVICE_TEXT" : "INVALID_PLAN") : reason;
                continue;
            }
            return new Screen(r.title(), resolver.resolve(accountId, r.blocks()), planner.origin(), planner.model(),
                    reason, Assistant.disclaimer(language), guarded);
        }
        return text(accountId, question, language, reason == null ? "NO_PLAN" : reason, guarded);
    }

    private Screen text(String accountId, String question, String lang, String reason, boolean guarded) {
        Assistant.Answer a = textAnswer.answer(accountId, new Assistant.Question(question, lang, Assistant.Persona.HELPER));
        return new Screen("en".equals(lang) ? "Answer" : "Ответ", List.of(Screen.Block.text(a.text())), "TEXT", a.model(),
                reason, a.disclaimer(), guarded || a.guarded());
    }
}
