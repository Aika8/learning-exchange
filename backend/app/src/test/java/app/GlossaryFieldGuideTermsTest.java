package app;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import app.bff.Catalogue;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** LE-315: the terms of docs/teaching/field-guide-lessons.md are in the glossary, each with all six strings. */
class GlossaryFieldGuideTermsTest {

    static final List<String> IDS = List.of(
            "breadth", "momentum", "parabolic-rise", "falling-knife", "trailing-stop", "time-stop",
            "edge", "t-statistic", "fomo", "averaging-down", "revenge-trading");

    final Catalogue c = new Catalogue(Path.of("docs/lore/catalogue.yaml"), Path.of("docs/lore/glossary.yaml"));

    @Test
    void everyFieldGuideTermIsInTheGlossaryWithSixStrings() {
        Map<String, Catalogue.Term> byId = c.terms().stream().collect(Collectors.toMap(Catalogue.Term::id, Function.identity()));
        for (String id : IDS) {
            Catalogue.Term t = byId.get(id);
            assertNotNull(t, id);
            Stream.of(t.real(), t.lore(), t.definition()).forEach(n -> assertFalse(
                    n == null || n.ru() == null || n.en() == null || n.ru().isBlank() || n.en().isBlank(), id));
        }
    }
}
