package application.assistant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** AUTO-20261130-3: «объясни, что такое спред» / «explain what a spread is» ask for the term inside the nested question. */
class TermQuestionNestedTest {

    final TemplateAssistant withGlossary = new TemplateAssistant(TemplateDefinitionTest.GLOSSARY);
    final TemplateAssistant without = new TemplateAssistant();

    private String ask(TemplateAssistant a, String text, String lang) {
        return a.answer(new Assistant.Question(text, lang, null), TemplateDefinitionTest.FACTS).text();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Объясни, что такое спред?|ru|Спред — Разница между лучшей ценой продажи и лучшей ценой покупки.",
            "Объясни, что значит спред|ru|Спред — Разница между лучшей ценой продажи и лучшей ценой покупки.",
            "Explain what a spread is|en|Spread — The difference between the best ask and the best bid.",
            "Can you explain what spread means?|en|Spread — The difference between the best ask and the best bid.",
            "Объясни, что такое, пожалуйста, спред|ru|Спред — Разница между лучшей ценой продажи и лучшей ценой покупки.",
            "Explain what is, please, a spread|en|Spread — The difference between the best ask and the best bid."})
    void aNestedTermQuestionGetsTheDefinition(String text, String lang, String definition) {
        assertEquals(definition, ask(withGlossary, text, lang));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"Объясни, как прошла сессия|ru", "Explain what my result is|en",
            "Explain what happened today|en"})
    void aNestedOrdinaryQuestionStaysOrdinary(String text, String lang) {
        String t = ask(withGlossary, text, lang);
        assertFalse(t.contains("Этого слова я пока не знаю"), t);
        assertFalse(t.contains("I don't know that word"), t);
        assertEquals(ask(without, text, lang), t);
    }

    @Test
    void theNestedQuestionIsPeeledOnce() {
        assertEquals("спред", TemplateAssistant.termAsked("Объясни, что такое спред?").orElseThrow());
        assertEquals("spread", TemplateAssistant.termAsked("Explain what a spread is").orElseThrow());
        assertEquals("spread", TemplateAssistant.termAsked("explain what's spread").orElseThrow());
        assertEquals("как прошла сессия", TemplateAssistant.termAsked("Объясни, как прошла сессия").orElseThrow());
        assertEquals("why spread is", TemplateAssistant.termAsked("Explain why spread is").orElseThrow());
        assertEquals("что такое", TemplateAssistant.termAsked("Объясни, что такое").orElseThrow());
    }
}
