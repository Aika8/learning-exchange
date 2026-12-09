package application.genui;

import java.util.Optional;

/**
 * Turns a question into a {@link ScreenPlan}. Gets only the question text and its language — no account data.
 * Empty when it has no plan; may throw when it fails (the service treats both as "try the next step").
 *
 * <p>Pattern: Port & Adapter — Claude and the keyword rules are interchangeable. See docs/adr/0042-mobile-generative-ui.md.
 */
public interface ScreenPlanner {

    Optional<ScreenPlan> plan(String question, String lang);

    /** For the response's {@code origin} and {@code model}. */
    String origin();

    default String model() {
        return null;
    }
}
