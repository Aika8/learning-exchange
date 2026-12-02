package application.assistant;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** AUTO-20261130-24: «stop order» / «стоп-заявка» is the everyday name of the stop-loss, so it gets its definition. */
class StopOrderQuestionTest {

    private static final String DEF_EN = "An order that closes a position when a trade prints at the stop level.";
    private static final String DEF_RU = "Заявка, которая закрывает позицию, если цена сделки дошла до уровня стопа.";

    /** The stop-loss entry of docs/lore/glossary.yaml, found the way the app's adapter finds it: hyphens as spaces. */
    private static final GlossaryTerms GLOSSARY = (word, lang) -> {
        String key = word.toLowerCase(Locale.ROOT).replace('-', ' ');
        if (!List.of("stop loss", "стоп лосс", "the anchor", "якорь").contains(key)) {
            return Optional.empty();
        }
        return Optional.of("en".equals(lang)
                ? new GlossaryTerms.Term("stop-loss", "Stop-loss", "the Anchor", DEF_EN)
                : new GlossaryTerms.Term("stop-loss", "Стоп-лосс", "Якорь", DEF_RU));
    };

    private static final Facts FACTS = Facts.builder()
            .add("statement.fees", 0, Facts.Kind.MONEY)
            .add("statement.spreadPaid", 0, Facts.Kind.MONEY)
            .add("statement.tax", 0, Facts.Kind.MONEY)
            .add("review.orders", 0, Facts.Kind.COUNT)
            .build();

    private static String ask(String text, String lang) {
        return new TemplateAssistant(GLOSSARY).answer(new Assistant.Question(text, lang, null), FACTS).text();
    }

    @Test
    void englishStopOrderGetsTheStopLossDefinition() {
        assertEquals("Stop-loss — " + DEF_EN, ask("what is a stop order?", "en"));
    }

    @Test
    void russianStopOrderGetsTheStopLossDefinition() {
        assertEquals("Стоп-лосс — " + DEF_RU, ask("что такое стоп-заявка?", "ru"));
    }

    @Test
    void synonymWrittenWithSpaceOrHyphenIsFoundToo() {
        assertEquals("Стоп-лосс — " + DEF_RU, ask("Что такое стоп заявка?", "ru"));
        assertEquals("Stop-loss — " + DEF_EN, ask("What is a stop-order?", "en"));
    }

    @Test
    void anUnrelatedWordIsStillUnknown() {
        assertEquals(true, ask("what is a stop sign?", "en").startsWith("I don't know that word yet"));
    }
}
