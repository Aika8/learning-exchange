package application.assistant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * AUTO-20261209-25: a leading «all», «всё» or «все» before a demonstrative does not hide a known term: «What are all
 * these spreads?» is defined like «What are these spreads?»; «all this» without a term stays an ordinary question.
 */
class LeadingFillerTermTest {

    final TemplateAssistant withGlossary = new TemplateAssistant(TemplateDefinitionTest.GLOSSARY);
    final TemplateAssistant without = new TemplateAssistant();

    private String ask(TemplateAssistant a, String text, String lang) {
        return a.answer(new Assistant.Question(text, lang, null), TemplateDefinitionTest.FACTS).text();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "What are all these spreads?|What are these spreads?|en",
            "Что такое все эти спреды?|Что такое эти спреды?|ru",
            "Что такое все эти комиссии?|Что такое эти комиссии?|ru",
            "What are all those fees?|What are those fees?|en"})
    void allBeforeADemonstrativeGivesTheSameDefinition(String withAll, String plain, String lang) {
        String expected = ask(withGlossary, plain, lang);
        assertEquals(expected, ask(withGlossary, withAll, lang));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "What are all these spreads?|en|Spread — The difference between the best ask and the best bid.",
            "Что такое все эти спреды?|ru|Спред — Разница между лучшей ценой продажи и лучшей ценой покупки."})
    void theSpreadDefinitionIsGiven(String text, String lang, String definition) {
        assertEquals(definition, ask(withGlossary, text, lang));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"What is all this?|en", "Что значит всё это?|ru", "What are all these things?|en"})
    void allBeforeADemonstrativeWithoutATermStaysOrdinary(String text, String lang) {
        String t = ask(withGlossary, text, lang);
        assertFalse(t.contains("Этого слова я пока не знаю"), t);
        assertFalse(t.contains("I don't know that word"), t);
        assertEquals(ask(without, text, lang), t);
    }
}
