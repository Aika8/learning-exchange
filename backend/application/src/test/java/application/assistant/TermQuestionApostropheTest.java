package application.assistant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** AUTO-20261130-2: phone keyboards type «What’s» with a typographic apostrophe; it is still a term question. */
class TermQuestionApostropheTest {

    final TemplateAssistant withGlossary = new TemplateAssistant(TemplateDefinitionTest.GLOSSARY);
    final TemplateAssistant without = new TemplateAssistant();

    private String ask(TemplateAssistant a, String text) {
        Assistant.Answer answer = a.answer(new Assistant.Question(text, "en", null), TemplateDefinitionTest.FACTS);
        assertFalse(new AdviceGuard().isAdvice(answer.text()), answer.text());
        return answer.text();
    }

    @ParameterizedTest
    @ValueSource(strings = {"What’s a spread?", "what‘s spread", "Whatʼs a spread?", "What′s a spread?",
            "What's a spread?"})
    void anyApostropheGetsTheDefinition(String text) {
        assertEquals("Spread — The difference between the best ask and the best bid.", ask(withGlossary, text));
    }

    @Test
    void typographicApostropheAboutMyResultStaysAnOrdinaryQuestion() {
        String t = ask(withGlossary, "What’s my result?");
        assertFalse(t.contains("I don't know that word"), t);
        assertEquals(ask(without, "What’s my result?"), t);
    }
}
