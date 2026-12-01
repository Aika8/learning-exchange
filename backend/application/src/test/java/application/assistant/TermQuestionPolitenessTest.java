package application.assistant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** AUTO-20261129-4: a lone «пожалуйста» / «please» after «объясни» / «explain» is politeness, not the asked term. */
class TermQuestionPolitenessTest {

    final TemplateAssistant withGlossary = new TemplateAssistant(TemplateDefinitionTest.GLOSSARY);
    final TemplateAssistant without = new TemplateAssistant();

    private String ask(TemplateAssistant a, String text, String lang) {
        return a.answer(new Assistant.Question(text, lang, null), TemplateDefinitionTest.FACTS).text();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Объясни, пожалуйста.|ru", "Объясните, пожалуйста.|ru", "Explain please|en", "explain, please?|en"})
    void aLonePolitenessWordGetsTheOrdinaryAnswer(String text, String lang) {
        String t = ask(withGlossary, text, lang);
        assertFalse(t.contains("Этого слова я пока не знаю"), t);
        assertFalse(t.contains("I don't know that word"), t);
        assertEquals(ask(without, text, lang), t);
    }

    @Test
    void politenessAroundTheTermIsDropped() {
        assertTrue(TemplateAssistant.termAsked("Объясни, пожалуйста.").isEmpty());
        assertEquals("спред", TemplateAssistant.termAsked("объясни спред, пожалуйста").orElseThrow());
        assertEquals("spread", TemplateAssistant.termAsked("explain please spread please").orElseThrow());
    }

    @Test
    void aPoliteTermQuestionStillGetsTheDefinition() {
        assertEquals("Спред — Разница между лучшей ценой продажи и лучшей ценой покупки.",
                ask(withGlossary, "Объясните, пожалуйста, что такое спред", "ru"));
    }
}
