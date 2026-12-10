package application.assistant;

import java.util.Locale;
import java.util.Objects;

/**
 * How sure a claim is (idea A14 of {@code docs/teaching/field-guide-lessons.md}): every claim carries a label and
 * the number of cases behind it, so "how many cases?" always has an answer. Data only — how a claim is shown is
 * decided elsewhere.
 */
public final class Evidence {

    /**
     * Fewer cases than this and a "tested" label is not earned: the session review already calls fewer than
     * 20 trades little (game3d chronicler, CHR_FEW_TRADES). See DECISIONS.md, LE-312.
     */
    public static final int MIN_CASES = 20;

    private Evidence() {
    }

    /** How sure we are of a claim. */
    public enum Label {
        /** Tested on enough cases and it works. */
        TESTED_WORKS,
        /** Tested on enough cases and it shows no edge. */
        TESTED_NO_EDGE,
        /** An idea worth testing; not enough cases yet. */
        CANDIDATE,
        /** Only a plausible range is known, not a tested value. */
        RANGE_ONLY,
        /** Taken from a reference, not tested here. */
        REFERENCE,
        /** A rule of discipline: followed, not proven. */
        DISCIPLINE_RULE;

        /** Stable kebab-case id for the glossary entry, e.g. {@code evidence-tested-works}. Never renamed. */
        public String glossaryId() {
            return "evidence-" + name().toLowerCase(Locale.ROOT).replace('_', '-');
        }

        boolean needsCases() {
            return this == TESTED_WORKS || this == TESTED_NO_EDGE;
        }
    }

    /**
     * A claim's label and the number of cases behind it. A tested label with fewer than {@link #MIN_CASES} cases
     * is downgraded to {@link Label#CANDIDATE} on construction, so no claim can carry an unearned "tested".
     */
    public record Claim(Label label, int cases) {

        public Claim {
            Objects.requireNonNull(label, "label");
            if (cases < 0) {
                throw new IllegalArgumentException("cases must be >= 0, was " + cases);
            }
            if (label.needsCases() && cases < MIN_CASES) {
                label = Label.CANDIDATE;
            }
        }

        public static Claim of(Label label, int cases) {
            return new Claim(label, cases);
        }
    }
}
