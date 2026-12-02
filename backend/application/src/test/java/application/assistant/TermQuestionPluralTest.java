package application.assistant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** AUTO-20261201-3: a term asked in the plural («что такое спреды», «what is stop-losses») still finds its definition. */
class TermQuestionPluralTest {

    final TemplateAssistant withGlossary = new TemplateAssistant(TemplateDefinitionTest.GLOSSARY);

    private String ask(String text, String lang) {
        Assistant.Answer answer = withGlossary.answer(new Assistant.Question(text, lang, null), TemplateDefinitionTest.FACTS);
        assertFalse(new AdviceGuard().isAdvice(answer.text()), answer.text());
        return answer.text();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Что такое спреды?|ru|Спред — Разница между лучшей ценой продажи и лучшей ценой покупки.",
            "Что такое комиссии?|ru|Комиссия — Плата бирже с каждой сделки.",
            "What is fees?|en|Fee — What the exchange charges on every trade.",
            "What is stop-losses?|en|Stop-loss — An order that closes a position when a trade prints at the stop level.",
            "Что такое спред?|ru|Спред — Разница между лучшей ценой продажи и лучшей ценой покупки."})
    void pluralFindsTheSingularTerm(String text, String lang, String expected) {
        String t = ask(text, lang);
        assertEquals(expected, t);
        assertFalse(t.contains("Этого слова я пока не знаю") || t.contains("I don't know that word"), t);
    }

    @Test
    void anUnknownWordIsStillUnknown() {
        assertTrue(ask("Что такое бусы?", "ru").contains("Этого слова я пока не знаю"));
    }

    @Test
    void singularStemsTryEveryEnding() {
        assertEquals(java.util.List.of("stop-loss", "stop-losse"), TemplateAssistant.singulars("stop-losses"));
        assertEquals(java.util.List.of("fe", "fee"), TemplateAssistant.singulars("fees"));
        assertEquals(java.util.List.of("комиссия", "комиссиа"), TemplateAssistant.singulars("комиссии"));
        assertEquals(java.util.List.of("спред"), TemplateAssistant.singulars("спреды"));
        assertEquals(java.util.List.of(), TemplateAssistant.singulars("спред"));
    }
}
