package application.assistant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** AUTO-20261202-7: Russian masculine nouns ending in г, к, х, ж, ш, ч, щ form the plural in «-и»: «налоги» → «налог». */
class RussianPluralAfterVelarTest {

    static final Map<String, GlossaryTerms.Term> TERMS = Map.of(
            "налог", new GlossaryTerms.Term("tax", "Налог", "Десятина", "Часть прибыли, которую платят государству."),
            "риск", new GlossaryTerms.Term("risk", "Риск", "Буря", "Сколько можно потерять."),
            "центральный банк", new GlossaryTerms.Term("central-bank", "Центральный банк", "Казна", "Устанавливает ставку."));
    static final GlossaryTerms GLOSSARY = (word, lang) -> Optional.ofNullable(TERMS.get(word));

    private String ask(String text) {
        Facts facts = Facts.builder().add("review.orders", 0, Facts.Kind.COUNT).build();
        return new TemplateAssistant(GLOSSARY).answer(new Assistant.Question(text, "ru", null), facts).text();
    }

    @Test
    void singularsDropTheFinalIAfterAVelarOrHushingLetter() {
        assertTrue(TemplateAssistant.singulars("налоги").contains("налог"));
        assertTrue(TemplateAssistant.singulars("риски").contains("риск"));
        assertTrue(TemplateAssistant.singulars("банки").contains("банк"));
    }

    @Test
    void otherEndingsInIAreUnchanged() {
        assertEquals(List.of("комиссия", "комиссиа"), TemplateAssistant.singulars("комиссии"));
        assertEquals("комиссия", TemplateAssistant.singulars("комиссии").get(0));
    }

    @Test
    void taxesFindTax() {
        assertEquals("Налог — Часть прибыли, которую платят государству.", ask("Что такое налоги?"));
    }

    @Test
    void risksFindRisk() {
        assertEquals("Риск — Сколько можно потерять.", ask("Что такое риски?"));
    }

    @Test
    void anAdjectiveInThePluralIsStillNotHandled() {
        // «центральные» is an adjective; only the last word is put in the singular, so this stays as before.
        String t = ask("Что такое центральные банки?");
        assertFalse(t.startsWith("Центральный банк —"), t);
    }
}
