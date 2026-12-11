package app.assistant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import app.bff.Catalogue;
import application.assistant.GlossaryTerms;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

/** AUTO-20261210-11: a term is found by the abbreviation in its name's brackets, over the real glossary. */
class CatalogueGlossaryTest {

    final CatalogueGlossary glossary = new CatalogueGlossary(
            new Catalogue(Path.of("docs/lore/catalogue.yaml"), Path.of("docs/lore/glossary.yaml")));

    private String id(String word, String lang) {
        return glossary.find(word, lang).map(GlossaryTerms.Term::id).orElse(null);
    }

    @Test
    void theAbbreviationInBracketsFindsTheTerm() {
        assertEquals("fomo", id("fomo", "ru"));
        assertEquals("fomo", id("FOMO", "en"));
        assertEquals("income-tax", id("ипн", "ru"));
        assertEquals("income-tax", id("ИПН 10%", "ru"));
    }

    @Test
    void theNamesStillFindTheirTermsWithAndWithoutTheBracket() {
        assertEquals("fomo", id("Страх упустить (FOMO)", "ru"));
        assertEquals("fomo", id("страх упустить", "ru"));
        assertEquals("income-tax", id("налог на доход", "ru"));
    }

    @Test
    void bracketKeysSkipBareNumbersAndKeepPlainWordsWhole() {
        assertEquals(List.of(), CatalogueGlossary.bracketKeys("10%"));
        assertEquals(List.of("ипн 10", "ипн"), CatalogueGlossary.bracketKeys("ИПН 10%"));
        assertEquals(List.of("fomo"), CatalogueGlossary.bracketKeys("FOMO"));
        assertEquals(List.of("правило 1"), CatalogueGlossary.bracketKeys("правило 1%"));
        assertTrue(glossary.find("10", "en").isEmpty());
        assertTrue(glossary.find("правило", "ru").isEmpty());
    }
}
