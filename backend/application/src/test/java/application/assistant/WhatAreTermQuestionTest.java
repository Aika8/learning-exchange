package application.assistant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * AUTO-20261202-2: «What are fees?» is the natural English plural question, so «what are» starts a term question like
 * «what is»; «What are you doing?» and «What are my orders?» stay ordinary questions.
 */
class WhatAreTermQuestionTest {

    final TemplateAssistant withGlossary = new TemplateAssistant(TemplateDefinitionTest.GLOSSARY);
    final TemplateAssistant without = new TemplateAssistant();

    private String ask(TemplateAssistant a, String text) {
        return a.answer(new Assistant.Question(text, "en", null), TemplateDefinitionTest.FACTS).text();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "What are fees?|Fee — What the exchange charges on every trade.",
            "What are stop orders?|Stop-loss — An order that closes a position when a trade prints at the stop level.",
            "What are spreads?|Spread — The difference between the best ask and the best bid.",
            "what are the fees|Fee — What the exchange charges on every trade."})
    void aPluralTermQuestionGetsTheDefinition(String text, String definition) {
        assertEquals(definition, ask(withGlossary, text));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "What are my orders?",
            "What are you doing?",
            "What are they?",
            "What are we doing?",
            "What are your fees?",
            "What are their orders?",
            "What are our orders?",
            "What is your fee?"})
    void anOrdinaryWhatAreQuestionStaysOrdinary(String text) {
        String t = ask(withGlossary, text);
        assertFalse(t.contains("I don't know that word"), t);
        assertEquals(ask(without, text), t);
    }
}
