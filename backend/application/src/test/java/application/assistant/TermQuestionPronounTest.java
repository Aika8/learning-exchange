package application.assistant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * AUTO-20261130-20: everyday questions that peel to a pronoun or demonstrative («explain what this is», «что значит
 * этот результат») are ordinary questions, not an unknown word.
 */
class TermQuestionPronounTest {

    final TemplateAssistant withGlossary = new TemplateAssistant(TemplateDefinitionTest.GLOSSARY);
    final TemplateAssistant without = new TemplateAssistant();

    private String ask(TemplateAssistant a, String text, String lang) {
        return a.answer(new Assistant.Question(text, lang, null), TemplateDefinitionTest.FACTS).text();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Explain what this is|en",
            "Explain what the problem is|en",
            "Explain what does it mean|en",
            "Explain what's going on|en",
            "Explain what’s going on|en",
            "Объясни, что значит этот результат|ru",
            "What is happening?|en",
            "What is that?|en",
            "Что это?|ru",
            "Что такое эти цифры?|ru"})
    void aPronounQuestionStaysOrdinary(String text, String lang) {
        String t = ask(withGlossary, text, lang);
        assertFalse(t.contains("Этого слова я пока не знаю"), t);
        assertFalse(t.contains("I don't know that word"), t);
        assertEquals(ask(without, text, lang), t);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Объясни, что такое спред|ru|Спред — Разница между лучшей ценой продажи и лучшей ценой покупки.",
            "Explain what a spread is|en|Spread — The difference between the best ask and the best bid."})
    void aTermQuestionStillGetsTheDefinition(String text, String lang, String definition) {
        assertEquals(definition, ask(withGlossary, text, lang));
    }

    @Test
    void anUnknownWordIsStillUnknown() {
        assertTrue(ask(withGlossary, "What is a thingamajig?", "en").startsWith("I don't know that word"));
        assertTrue(ask(withGlossary, "Что такое фьючерсоид?", "ru").startsWith("Этого слова я пока не знаю"));
    }

    @Test
    void thePronounPhrasesAreNotTerms() {
        assertFalse(TemplateAssistant.looksLikeATerm("this"));
        assertFalse(TemplateAssistant.looksLikeATerm("problem"));
        assertFalse(TemplateAssistant.looksLikeATerm("it"));
        assertFalse(TemplateAssistant.looksLikeATerm("going on"));
        assertFalse(TemplateAssistant.looksLikeATerm("этот результат"));
        assertFalse(TemplateAssistant.looksLikeATerm("happening"));
        assertTrue(TemplateAssistant.looksLikeATerm("thingamajig"));
        assertTrue(TemplateAssistant.looksLikeATerm("тот самый ордер"));
    }
}
