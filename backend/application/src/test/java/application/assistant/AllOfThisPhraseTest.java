package application.assistant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * AUTO-20261209-24 (issue #361): «all of» before the pronoun («What is all of this?») is an ordinary question too,
 * not an unknown word; «all of» before anything else is still asked of the glossary.
 */
class AllOfThisPhraseTest {

    final TemplateAssistant withGlossary = new TemplateAssistant(TemplateDefinitionTest.GLOSSARY);
    final TemplateAssistant without = new TemplateAssistant();

    private String ask(TemplateAssistant a, String text, String lang) {
        return a.answer(new Assistant.Question(text, lang, null), TemplateDefinitionTest.FACTS).text();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "What is all of this?|en",
            "What's all of that about?|en"})
    void allOfBeforeAPronounStaysOrdinary(String text, String lang) {
        String t = ask(withGlossary, text, lang);
        assertFalse(t.contains("I don't know that word"), t);
        assertEquals(ask(without, text, lang), t);
    }

    @Test
    void allOfBeforeANounIsStillAskedOfTheGlossary() {
        assertEquals("all of a sudden", TemplateAssistant.termAsked("What is all of a sudden?").orElseThrow());
        assertTrue(TemplateAssistant.looksLikeATerm("all of a sudden"));
        assertTrue(TemplateAssistant.looksLikeATerm("all of the fees"));
    }

    @Test
    void anUnknownWordIsStillUnknown() {
        assertTrue(ask(withGlossary, "What is a thingamajig?", "en").startsWith("I don't know that word"));
    }
}
