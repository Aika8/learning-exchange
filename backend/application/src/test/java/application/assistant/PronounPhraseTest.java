package application.assistant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * AUTO-20261202-5 (issue #261): a pronoun phrase closed by filler words («What is it all about?») is an ordinary
 * question, not an unknown word.
 */
class PronounPhraseTest {

    final TemplateAssistant withGlossary = new TemplateAssistant(TemplateDefinitionTest.GLOSSARY);
    final TemplateAssistant without = new TemplateAssistant();

    private String ask(TemplateAssistant a, String text, String lang) {
        return a.answer(new Assistant.Question(text, lang, null), TemplateDefinitionTest.FACTS).text();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "What is it all about?|en",
            "What is this all for?|en",
            "Что значит это всё вообще?|ru"})
    void aPronounPhraseWithFillersStaysOrdinary(String text, String lang) {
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
    void aDemonstrativeBeforeATermStillGetsTheDefinition() {
        assertEquals("Спред — Разница между лучшей ценой продажи и лучшей ценой покупки.",
                ask(withGlossary, "Что значит этот спред?", "ru"));
    }
}
