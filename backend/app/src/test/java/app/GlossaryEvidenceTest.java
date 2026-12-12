package app;

import static org.junit.jupiter.api.Assertions.assertTrue;

import app.bff.Catalogue;
import application.assistant.Evidence;
import java.nio.file.Path;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** LE-316: every evidence label (A14) has a glossary entry under its glossary id, so a new label without one fails. */
class GlossaryEvidenceTest {

    final Catalogue c = new Catalogue(Path.of("docs/lore/catalogue.yaml"), Path.of("docs/lore/glossary.yaml"));

    @Test
    void everyEvidenceLabelHasAGlossaryEntry() {
        Set<String> ids = c.terms().stream().map(Catalogue.Term::id).collect(Collectors.toSet());
        for (Evidence.Label label : Evidence.Label.values()) {
            assertTrue(ids.contains(label.glossaryId()), label + " has no glossary entry " + label.glossaryId());
        }
    }
}
