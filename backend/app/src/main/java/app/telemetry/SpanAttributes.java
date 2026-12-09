package app.telemetry;

import engine.Command;
import engine.Instrument;
import engine.Outcome;
import io.opentelemetry.api.common.Attributes;
import io.opentelemetry.api.common.AttributesBuilder;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.StatusCode;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The one place that decides what goes into a span (ADR-0043): market facts only — instrument, side, order type,
 * order id, outcome. Never an account id (it is made from the login name), a name, an idempotency key, a note's text
 * or anything a person typed. Commands are mapped by an allow-list per type; attributes the core passes by name are
 * kept only if their key is in {@link #ALLOWED_KEYS}. An instrument is a client's string until the engine checked it,
 * so only catalogue ids pass ({@link #instrument}); a failure is recorded by its type, never its message
 * ({@link #failed}), because engine invariant messages name accounts.
 *
 * <p>Pattern: Allow-list — adding a field is a deliberate edit here, never a side effect of a new record component.
 */
public final class SpanAttributes {

    /** Keys the core may pass to {@code Telemetry.span}. Anything else is dropped. */
    public static final Set<String> ALLOWED_KEYS = Set.of(
            "exchange.instrument", "exchange.side", "exchange.order_type", "exchange.order_id", "bot.name");

    /** What an instrument outside the catalogue becomes: one bounded value, never the client's text. */
    public static final String OTHER = "other";

    private static final Set<String> CATALOGUE = Instrument.ALL.stream().map(Instrument::id).collect(Collectors.toUnmodifiableSet());

    private SpanAttributes() {
    }

    /** A catalogue id as it is, anything else as {@link #OTHER}: safe for span attributes and metric tags. */
    public static String instrument(String requested) {
        return requested != null && CATALOGUE.contains(requested) ? requested : OTHER;
    }

    /** Marks {@code span} failed with the exception's type only: its message may name an account. */
    public static void failed(Span span, Throwable e) {
        span.setAttribute("exception.type", e.getClass().getName());
        span.setStatus(StatusCode.ERROR, e.getClass().getSimpleName());
    }

    /** The allowed subset of {@code attributes}. */
    public static Attributes allowed(Map<String, String> attributes) {
        AttributesBuilder b = Attributes.builder();
        attributes.forEach((k, v) -> {
            if (ALLOWED_KEYS.contains(k) && v != null) {
                b.put(k, k.equals("exchange.instrument") ? instrument(v) : v);
            }
        });
        return b.build();
    }

    /** What an {@code engine.execute} span says about the command before it runs. */
    public static Attributes of(Command command) {
        AttributesBuilder b = Attributes.builder().put("exchange.command", command.getClass().getSimpleName());
        switch (command) {
            case Command.PlaceOrder p -> b.put("exchange.instrument", instrument(p.instrument()))
                    .put("exchange.side", String.valueOf(p.side()))
                    .put("exchange.order_type", String.valueOf(p.type()));
            case Command.CancelOrder c -> b.put("exchange.order_id", c.orderId());
            case Command.PlaceConditional c -> b.put("exchange.instrument", instrument(c.instrument()))
                    .put("exchange.side", String.valueOf(c.side()));
            case Command.OpenMargin m -> b.put("exchange.instrument", instrument(m.instrument()))
                    .put("exchange.side", String.valueOf(m.side()));
            case Command.SetTradingStatus t -> b.put("exchange.instrument", instrument(t.instrument()));
            case Command.Payout p -> b.put("exchange.instrument", instrument(p.instrument()));
            case Command.DeclareDefault d -> b.put("exchange.instrument", instrument(d.instrument()));
            case Command.DividendExDate d -> b.put("exchange.instrument", instrument(d.instrument()));
            case Command.PayDividend d -> b.put("exchange.instrument", instrument(d.instrument()));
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
