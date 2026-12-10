package application.assistant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import application.assistant.Evidence.Claim;
import application.assistant.Evidence.Label;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class EvidenceTest {

    @Test
    void testedWithTooFewCasesIsCandidate() {
        assertEquals(Label.CANDIDATE, Claim.of(Label.TESTED_WORKS, Evidence.MIN_CASES - 1).label());
        assertEquals(Label.CANDIDATE, Claim.of(Label.TESTED_NO_EDGE, 0).label());
        assertEquals(Label.CANDIDATE, new Claim(Label.TESTED_WORKS, 3).label());
    }

    @Test
    void casesAreKeptWhenDowngraded() {
        assertEquals(7, Claim.of(Label.TESTED_WORKS, 7).cases());
    }

    @Test
    void testedWithEnoughCasesStays() {
        assertEquals(Label.TESTED_WORKS, Claim.of(Label.TESTED_WORKS, Evidence.MIN_CASES).label());
        assertEquals(Label.TESTED_NO_EDGE, Claim.of(Label.TESTED_NO_EDGE, 500).label());
    }

    @Test
    void untestedLabelsAreNotTouched() {
        for (Label l : new Label[] {Label.CANDIDATE, Label.RANGE_ONLY, Label.REFERENCE, Label.DISCIPLINE_RULE}) {
            assertEquals(l, Claim.of(l, 0).label());
        }
    }

    @Test
    void minCasesIsTwenty() {
        assertEquals(20, Evidence.MIN_CASES);
    }

    @Test
    void badInputIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> Claim.of(Label.REFERENCE, -1));
        assertThrows(NullPointerException.class, () -> Claim.of(null, 30));
    }

    @Test
    void everyLabelHasAStableUniqueKebabGlossaryId() {
        Map<Label, String> expected = Map.of(
                Label.TESTED_WORKS, "evidence-tested-works",
                Label.TESTED_NO_EDGE, "evidence-tested-no-edge",
                Label.CANDIDATE, "evidence-candidate",
                Label.RANGE_ONLY, "evidence-range-only",
                Label.REFERENCE, "evidence-reference",
                Label.DISCIPLINE_RULE, "evidence-discipline-rule");
        assertEquals(expected.size(), Label.values().length);
        Pattern kebab = Pattern.compile("[a-z]+(-[a-z]+)*");
        Set<String> seen = new HashSet<>();
        Arrays.stream(Label.values()).forEach(l -> {
            assertEquals(expected.get(l), l.glossaryId());
            assertEquals(true, kebab.matcher(l.glossaryId()).matches(), l.glossaryId());
            assertEquals(true, seen.add(l.glossaryId()), l.glossaryId());
        });
    }
}
