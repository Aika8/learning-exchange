package application.assistant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * AUTO-20261209-4 (issue #261): a filler word before the pronoun («What is all this?», «Что значит всё это?») is an
 * ordinary question too, not an unknown word.
 */
class LeadingFillerPhraseTest {

    final TemplateAssistant withGlossary = new TemplateAssistant(TemplateDefinitionTest.GLOSSARY);
    final TemplateAssistant without = new TemplateAssistant();

    private String ask(TemplateAssistant a, String text, String lang) {
        return a.answer(new Assistant.Question(text, lang, null), TemplateDefinitionTest.FACTS).text();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "What is all this?|en",
            "What's all that about?|en",
            "Что значит всё это?|ru"})
    void aLeadingFillerBeforeAPronounStaysOrdinary(String text, String lang) {
        String t = ask(withGlossary, text, lang);
        assertFalse(t.contains("I don't know that word"), t);
        assertFalse(t.contains("Этого слова я пока не знаю"), t);
        assertEquals(ask(without, text, lang), t);
    }

    @Test
    void anUnknownWordIsStillUnknown() {
        assertTrue(ask(withGlossary, "What is a thingamajig?", "en").startsWith("I don't know that word"));
    }

    @Test
    void aLeadingFillerBeforeANounIsStillAskedOfTheGlossary() {
        assertEquals("все сделки", TemplateAssistant.termAsked("Что такое все сделки?").orElseThrow());
        assertTrue(TemplateAssistant.looksLikeATerm("все сделки"));
    }
}
