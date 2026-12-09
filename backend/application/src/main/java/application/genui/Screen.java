package application.genui;

import java.util.List;

/**
 * A generated screen with its data, as the app gets it. Money is integer minor units of {@code asset}.
 * {@code origin}: CLAUDE, RULES (keyword planner) or TEXT (no plan; one text block from the assistant).
 */
public record Screen(String title, List<Block> blocks, String origin, String model, String fallbackReason,
                     String disclaimer, boolean guarded) {

    public record Amount(long value, String asset) {}

    public record Row(String label, Amount amount, Long qty, Long at, String side) {}

    public record Point(long at, long value) {}

    /** Fields that do not apply to a block's type are null. */
    public record Block(String type, String title, String source, Amount amount, List<Row> rows, List<Point> points,
                        String asset, String target, String instrument, String text) {

        static Block summary(String title, String source, Amount amount) {
            return new Block("summary", title, source, amount, null, null, null, null, null, null);
        }

        static Block list(String title, String source, List<Row> rows) {
            return new Block("list", title, source, null, rows, null, null, null, null, null);
        }

        static Block chart(String title, String source, String asset, List<Point> points) {
            return new Block("chart", title, source, null, null, points, asset, null, null, null);
        }

        static Block button(String label, String target, String instrument) {
            return new Block("button", label, null, null, null, null, null, target, instrument, null);
        }

        static Block text(String text) {
            return new Block("text", null, null, null, null, null, null, null, null, text);
        }
    }
}
