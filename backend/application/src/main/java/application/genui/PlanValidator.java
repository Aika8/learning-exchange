package application.genui;

import application.assistant.AdviceGuard;
import application.genui.GenUiCatalog.BlockType;
import application.genui.GenUiCatalog.Param;
import application.genui.GenUiCatalog.Source;
import application.genui.GenUiCatalog.Target;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Checks a {@link ScreenPlan} against the {@link GenUiCatalog}: known block types, sources from the allow-list with the
 * shape the block shows, parameters in range and only where the source takes them, known instruments, buttons that
 * open an existing screen, and no text the {@link AdviceGuard} rejects. One bad block rejects the whole plan — a
 * half-checked screen is not shown.
 *
 * <p>Pattern: Allow-list validation. See docs/adr/0042-mobile-generative-ui.md.
 */
public final class PlanValidator {

    /** A block that passed: parsed types, defaults filled in. */
    public record Valid(BlockType type, String title, Source source, int days, int limit, String instrument, Target target) {}

    public record Result(String title, List<Valid> blocks, String problem, boolean advice) {
        public boolean ok() {
            return problem == null;
        }

        static Result rejected(String problem) {
            return new Result(null, List.of(), problem, false);
        }
    }

    private final AdviceGuard guard;

    public PlanValidator(AdviceGuard guard) {
        this.guard = guard;
    }

    public Result validate(ScreenPlan plan, Set<String> instruments) {
        if (plan == null || plan.blocks().isEmpty()) {
            return Result.rejected("no blocks");
        }
        if (plan.blocks().size() > GenUiCatalog.MAX_BLOCKS) {
            return Result.rejected("more than " + GenUiCatalog.MAX_BLOCKS + " blocks");
        }
        String title = text(plan.title());
        if (title == null) {
            return Result.rejected("screen title is missing");
        }
        if (title.length() > GenUiCatalog.MAX_TITLE) {
            return Result.rejected("screen title is too long");
        }
        List<String> texts = new ArrayList<>(List.of(title));
        List<Valid> out = new ArrayList<>();
        for (ScreenPlan.Block b : plan.blocks()) {
            if (b == null) {
                return Result.rejected("empty block");
            }
            BlockType type = BlockType.of(b.type()).orElse(null);
            if (type == null) {
                return Result.rejected("unknown block type " + b.type());
            }
            String blockTitle = text(b.title());
            if (blockTitle != null && blockTitle.length() > GenUiCatalog.MAX_TITLE) {
                return Result.rejected("block title is too long");
            }
            if (blockTitle != null) {
                texts.add(blockTitle);
            }
            String problem;
            Valid v;
            if (type == BlockType.BUTTON) {
                Target target = Target.of(b.target()).orElse(null);
                problem = target == null ? "button target " + b.target() + " is not a screen"
                        : blockTitle == null ? "button has no label"
                        : b.source() != null || b.days() != null || b.limit() != null ? "button takes no source"
                        : b.instrument() != null && !target.withInstrument ? "screen " + target.id + " takes no instrument"
                        : b.instrument() != null && !instruments.contains(b.instrument()) ? "unknown instrument " + b.instrument()
                        : null;
                v = problem == null ? new Valid(type, blockTitle, null, 0, 0, b.instrument(), target) : null;
            } else {
                Source source = Source.of(b.source()).orElse(null);
                problem = source == null ? "source " + b.source() + " is not allowed"
                        : source.shape != type.shape ? type.id + " cannot show " + source.id
                        : b.target() != null ? type.id + " takes no target"
                        : params(source, b, instruments);
                v = problem == null ? new Valid(type, blockTitle, source,
                        b.days() == null ? GenUiCatalog.DEFAULT_DAYS : b.days(),
                        b.limit() == null ? GenUiCatalog.DEFAULT_LIMIT : b.limit(), b.instrument(), null) : null;
            }
            if (problem != null) {
                return Result.rejected(problem);
            }
            out.add(v);
        }
        for (String t : texts) {
            if (guard.isAdvice(t)) {
                return new Result(null, List.of(), "text looks like advice", true);
            }
        }
        return new Result(title, List.copyOf(out), null, false);
    }

    private static String params(Source source, ScreenPlan.Block b, Set<String> instruments) {
        if (b.days() != null && (!source.params.contains(Param.DAYS) || b.days() < 1 || b.days() > GenUiCatalog.MAX_DAYS)) {
            return "bad days for " + source.id;
        }
        if (b.limit() != null && (!source.params.contains(Param.LIMIT) || b.limit() < 1 || b.limit() > GenUiCatalog.MAX_LIMIT)) {
            return "bad limit for " + source.id;
        }
        boolean wantsInstrument = source.params.contains(Param.INSTRUMENT);
        if (b.instrument() != null && !wantsInstrument) {
            return source.id + " takes no instrument";
        }
        if (wantsInstrument && (b.instrument() == null || !instruments.contains(b.instrument()))) {
            return "unknown instrument " + b.instrument();
        }
        return null;
    }

    private static String text(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
