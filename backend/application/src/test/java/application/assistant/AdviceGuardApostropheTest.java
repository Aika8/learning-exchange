package application.assistant;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Typographic apostrophes (smart punctuation, a model's English) must not slip advice past the guard (ADR-0013). */
class AdviceGuardApostropheTest {

    private final AdviceGuard guard = new AdviceGuard();

    @ParameterizedTest
    @ValueSource(strings = {
            "It’s time to buy SILK.",   // right single quotation mark
            "It‘s time to sell.",       // left single quotation mark
            "Itʼs time to buy FORGE.",  // modifier letter apostrophe
            "It′s time to sell.",       // prime
            "It's time to buy SILK."})       // ASCII, as before
    void rejectsAdviceWhateverTheApostrophe(String text) {
        assertTrue(guard.isAdvice(text), text);
    }

    @Test
    void aTypographicApostropheAloneIsNotAdvice() {
        assertFalse(guard.isAdvice("It’s time to review your plan."));
    }
}
