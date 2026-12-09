package application.genui;

import java.util.List;

/**
 * A planner's answer: a screen title and blocks that name a type and a data source — never a value. Strings are kept
 * as the planner wrote them; {@link PlanValidator} decides whether they mean anything.
 */
public record ScreenPlan(String title, List<Block> blocks) {

    public ScreenPlan {
        blocks = blocks == null ? List.of() : List.copyOf(blocks);
    }

    /** One planned block; unused fields are null (a button has no source, a summary no target). */
    public record Block(String type, String title, String source, Integer days, Integer limit, String instrument,
                        String target) {}
}
