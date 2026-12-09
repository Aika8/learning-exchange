package application;

import engine.Command;
import engine.Outcome;
import java.util.Map;
import java.util.function.Supplier;

/**
 * What the core wants observed, in its own words: a command crossing to the single writer, one engine call, a named
 * step. How it is observed (OpenTelemetry spans, Micrometer metrics) is the adapter's business ({@code app.telemetry}).
 *
 * <p>Pattern: Port &amp; Adapter — the core stays free of observability libraries; {@link #NONE} is the default, so
 * tests, the REPL and the bots run unobserved. See docs/adr/0043-opentelemetry-traces-and-metrics.md.
 */
public interface Telemetry {

    /**
     * Wraps work that is handed to another thread (the {@link Sequencer}) so it runs in the caller's trace. Called on
     * the caller's thread; the returned supplier runs on the other one.
     */
    <T> Supplier<T> carry(Supplier<T> work);

    /** One call into the engine: {@code execute} runs {@code command} and returns its outcome. */
    Outcome engine(Command command, Supplier<Outcome> execute);

    /**
     * A named step of the application ({@code exchange.place}, {@code bot.step}) around {@code body}. Attributes are
     * market facts only (instrument, side…): the adapter drops every key it does not know, and the core never passes
     * an account id, a name or free text.
     */
    <T> T span(String name, Map<String, String> attributes, Supplier<T> body);

    /** Observes nothing. */
    Telemetry NONE = new Telemetry() {
        @Override
        public <T> Supplier<T> carry(Supplier<T> work) {
            return work;
        }

        @Override
        public Outcome engine(Command command, Supplier<Outcome> execute) {
            return execute.get();
        }

        @Override
        public <T> T span(String name, Map<String, String> attributes, Supplier<T> body) {
            return body.get();
        }
    };
}
