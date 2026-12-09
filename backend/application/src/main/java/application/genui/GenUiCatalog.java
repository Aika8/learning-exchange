package application.genui;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * What a generated screen may contain: four block types, six data sources and the screens a button may open. The
 * prompt, the model's tool schema and the validator all read these lists, so they cannot drift apart.
 *
 * <p>Pattern: Allow-list (whitelist) — anything not named here is rejected. See docs/adr/0042-mobile-generative-ui.md.
 */
public final class GenUiCatalog {

    public static final int MAX_BLOCKS = 6;
    public static final int MAX_TITLE = 60;
    public static final int DEFAULT_DAYS = 30;
    public static final int MAX_DAYS = 365;
    public static final int DEFAULT_LIMIT = 10;
    public static final int MAX_LIMIT = 20;

    private GenUiCatalog() {}

    /** What a source returns; a block can only show one shape. */
    public enum Shape { MONEY, ROWS, SERIES }

    public enum Param { DAYS, LIMIT, INSTRUMENT }

    public enum BlockType {
        SUMMARY("summary", Shape.MONEY, "one big amount with a caption"),
        LIST("list", Shape.ROWS, "rows of labels with amounts, quantities or dates"),
        CHART("chart", Shape.SERIES, "a line chart of an instrument's daily closes"),
        BUTTON("button", null, "a button that opens one of the app's screens (navigation only)");

        public final String id;
        public final Shape shape;
        public final String what;

        BlockType(String id, Shape shape, String what) {
            this.id = id;
            this.shape = shape;
            this.what = what;
        }

        public static Optional<BlockType> of(String id) {
            return Arrays.stream(values()).filter(t -> t.id.equals(id)).findFirst();
        }
    }

    public enum Source {
        ACCOUNT_BALANCE("account.balance", Shape.MONEY, List.of(), "my cash (SPARK), available plus reserved in orders"),
        PORTFOLIO_POSITIONS("portfolio.positions", Shape.ROWS, List.of(), "what I hold besides cash, with the last price"),
        COUPONS_UPCOMING("coupons.upcoming", Shape.ROWS, List.of(Param.DAYS), "bond coupons I will receive within `days` bank days, with dates and amounts"),
        COUPONS_TOTAL("coupons.total", Shape.MONEY, List.of(Param.DAYS), "the total of coupons I will receive within `days` bank days"),
        TRADES_RECENT("trades.recent", Shape.ROWS, List.of(Param.LIMIT), "my last `limit` trades, newest first"),
        PRICE_HISTORY("price.history", Shape.SERIES, List.of(Param.INSTRUMENT), "daily closes of `instrument` (e.g. SILK-SPARK)");

        public final String id;
        public final Shape shape;
        public final List<Param> params;
        public final String what;

        Source(String id, Shape shape, List<Param> params, String what) {
            this.id = id;
            this.shape = shape;
            this.params = params;
            this.what = what;
        }

        public static Optional<Source> of(String id) {
            return Arrays.stream(values()).filter(s -> s.id.equals(id)).findFirst();
        }
    }

    /** The app's existing screens; {@code withInstrument} screens may take an instrument id. */
    public enum Target {
        HOME("home", false), STATEMENT("statement", false), BONDS("bonds", true), INSTRUMENT("instrument", true),
        COMPANY("company", true), DEPOSITS("deposits", false), CALENDAR("calendar", false), FUNDS("funds", false),
        REVIEW("review", false), ASSISTANT("assistant", false);

        public final String id;
        public final boolean withInstrument;

        Target(String id, boolean withInstrument) {
            this.id = id;
            this.withInstrument = withInstrument;
        }

        public static Optional<Target> of(String id) {
            return Arrays.stream(values()).filter(t -> t.id.equals(id)).findFirst();
        }
    }

    public static List<String> blockIds() {
        return Arrays.stream(BlockType.values()).map(b -> b.id).toList();
    }

    public static List<String> sourceIds() {
        return Arrays.stream(Source.values()).map(s -> s.id).toList();
    }

    public static List<String> targetIds() {
        return Arrays.stream(Target.values()).map(t -> t.id).toList();
    }

    /** The catalog as plain text for the model's system prompt. Stable text: it is part of the cached prefix. */
    public static String describe() {
        StringBuilder b = new StringBuilder("Blocks:\n");
        for (BlockType t : BlockType.values()) {
            b.append("- ").append(t.id).append(": ").append(t.what)
                    .append(t.shape == null ? "; needs `target`" : "; needs a source of shape " + t.shape).append('\n');
        }
        b.append("Sources:\n");
        for (Source s : Source.values()) {
            b.append("- ").append(s.id).append(" (").append(s.shape).append(")")
                    .append(s.params.isEmpty() ? "" : " params: " + s.params.stream().map(p -> p.name().toLowerCase()).toList())
                    .append(": ").append(s.what).append('\n');
        }
        b.append("Button targets: ").append(String.join(", ", targetIds()))
                .append(" (bonds, instrument and company may take `instrument`).\n");
        b.append("Limits: at most ").append(MAX_BLOCKS).append(" blocks; titles at most ").append(MAX_TITLE)
                .append(" characters; days 1..").append(MAX_DAYS).append(" (a month is 30 bank days, a week 7); limit 1..")
                .append(MAX_LIMIT).append(".\n");
        return b.toString();
    }
}
