package app.telemetry;

import engine.Command;
import engine.Outcome;
import io.opentelemetry.api.common.Attributes;
import io.opentelemetry.api.common.AttributesBuilder;
import java.util.Map;
import java.util.Set;

/**
 * The one place that decides what goes into a span (ADR-0043): market facts only — instrument, side, order type,
 * order id, outcome. Never an account id (it is made from the login name), a name, an idempotency key, a note's text
 * or anything a person typed. Commands are mapped by an allow-list per type; attributes the core passes by name are
 * kept only if their key is in {@link #ALLOWED_KEYS}.
 *
 * <p>Pattern: Allow-list — adding a field is a deliberate edit here, never a side effect of a new record component.
 */
public final class SpanAttributes {

    /** Keys the core may pass to {@code Telemetry.span}. Anything else is dropped. */
    public static final Set<String> ALLOWED_KEYS = Set.of(
            "exchange.instrument", "exchange.side", "exchange.order_type", "exchange.order_id", "bot.name");

    private SpanAttributes() {
    }

    /** The allowed subset of {@code attributes}. */
    public static Attributes allowed(Map<String, String> attributes) {
        AttributesBuilder b = Attributes.builder();
        attributes.forEach((k, v) -> {
            if (ALLOWED_KEYS.contains(k) && v != null) {
                b.put(k, v);
            }
        });
        return b.build();
    }

    /** What an {@code engine.execute} span says about the command before it runs. */
    public static Attributes of(Command command) {
        AttributesBuilder b = Attributes.builder().put("exchange.command", command.getClass().getSimpleName());
        switch (command) {
            case Command.PlaceOrder p -> b.put("exchange.instrument", p.instrument())
                    .put("exchange.side", String.valueOf(p.side()))
                    .put("exchange.order_type", String.valueOf(p.type()));
            case Command.CancelOrder c -> b.put("exchange.order_id", c.orderId());
            case Command.PlaceConditional c -> b.put("exchange.instrument", c.instrument())
                    .put("exchange.side", String.valueOf(c.side()));
            case Command.OpenMargin m -> b.put("exchange.instrument", m.instrument())
                    .put("exchange.side", String.valueOf(m.side()));
            case Command.SetTradingStatus t -> b.put("exchange.instrument", t.instrument());
            case Command.Payout p -> b.put("exchange.instrument", p.instrument());
            case Command.DeclareDefault d -> b.put("exchange.instrument", d.instrument());
            case Command.DividendExDate d -> b.put("exchange.instrument", d.instrument());
            case Command.PayDividend d -> b.put("exchange.instrument", d.instrument());
            default -> { } // the command's name is enough; its fields are accounts, amounts or text
        }
        return b.build();
    }

    /** What it says after: accepted or why not, the order id, how many trades and events. */
    public static Attributes of(Outcome outcome) {
        AttributesBuilder b = Attributes.builder()
                .put("exchange.accepted", outcome.accepted())
                .put("exchange.events", outcome.events().size())
                .put("exchange.trades", outcome.events().stream().filter(e -> e instanceof engine.Event.TradeExecuted).count());
        if (outcome.rejection() != null) {
            b.put("exchange.rejection", outcome.rejection().name());
        }
        if (outcome.orderId() != 0) {
            b.put("exchange.order_id", outcome.orderId());
        }
        return b.build();
    }
}
