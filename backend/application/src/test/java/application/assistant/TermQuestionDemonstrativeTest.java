package application.assistant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * AUTO-20261130-25: a term after a demonstrative («что значит этот спред», «what does this spread mean») gets its
 * definition; a demonstrative before a word that is not a term still gives the ordinary answer.
 */
class TermQuestionDemonstrativeTest {

    final TemplateAssistant withGlossary = new TemplateAssistant(TemplateDefinitionTest.GLOSSARY);
    final TemplateAssistant without = new TemplateAssistant();

    private String ask(TemplateAssistant a, String text, String lang) {
        return a.answer(new Assistant.Question(text, lang, null), TemplateDefinitionTest.FACTS).text();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Что значит этот спред?|ru|Спред — Разница между лучшей ценой продажи и лучшей ценой покупки.",
            "What does this spread mean?|en|Spread — The difference between the best ask and the best bid.",
            "What is that stop-loss?|en|Stop-loss — An order that closes a position when a trade prints at the stop level.",
            "Что такое эти комиссии?|ru|Комиссия — Плата бирже с каждой сделки."})
    void aTermAfterADemonstrativeGetsTheDefinition(String text, String lang, String definition) {
        assertEquals(definition, ask(withGlossary, text, lang));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Explain what this is|en",
            "Объясни, что значит этот результат|ru",
            "What is that?|en"})
    void aDemonstrativeBeforeANonTermStaysOrdinary(String text, String lang) {
        String t = ask(withGlossary, text, lang);
        assertFalse(t.contains("Этого слова я пока не знаю"), t);
        assertFalse(t.contains("I don't know that word"), t);
        assertEquals(ask(without, text, lang), t);
    }
}
