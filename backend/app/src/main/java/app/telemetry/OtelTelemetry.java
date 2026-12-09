package app.telemetry;

import application.CommandRejected;
import application.Telemetry;
import engine.Command;
import engine.Outcome;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanContext;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.api.trace.Tracer;
import io.opentelemetry.context.Context;
import io.opentelemetry.context.Scope;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * The {@link Telemetry} port in OpenTelemetry spans and Micrometer metrics (ADR-0043).
 *
 * <ul>
 *   <li>{@link #carry}: captures the caller's {@link Context} on the request (or bot) thread and makes it current
 *       again on the sequencer thread — without this the trace would stop at the single writer. The time the command
 *       waited for the writer becomes a {@code sequencer.queue} span and the {@code exchange.sequencer.wait} timer.</li>
 *   <li>{@link #engine}: an {@code engine.execute} span with the command's and the outcome's market facts, the
 *       {@code exchange.engine.execute} timer and, for orders, the {@code exchange.orders} counter.</li>
 *   <li>{@link #span}: a named child span with the allowed attributes.</li>
 * </ul>
 * Spans are made only inside a trace someone started (an HTTP request, a traced bot tick): the economy's timers run
 * commands every second and would otherwise start a trace each. Metrics are recorded always.
 *
 * <p>Pattern: Adapter (for the {@code application.Telemetry} port). See docs/adr/0043-opentelemetry-traces-and-metrics.md.
 */
public final class OtelTelemetry implements Telemetry {

    private final Tracer tracer;
    private final MeterRegistry meters;
    private final Timer sequencerWait;

    public OtelTelemetry(Tracer tracer, MeterRegistry meters) {
        this.tracer = tracer;
        this.meters = meters;
        this.sequencerWait = Timer.builder("exchange.sequencer.wait")
                .description("How long a command waited for the single writer thread").register(meters);
    }

    @Override
    public <T> Supplier<T> carry(Supplier<T> work) {
        Context caller = Context.current();
        long queuedNanos = System.nanoTime();
        Instant queuedAt = Instant.now();
        return () -> {
            sequencerWait.record(System.nanoTime() - queuedNanos, TimeUnit.NANOSECONDS);
            try (Scope ignored = caller.makeCurrent()) {
                if (inTrace()) {
                    tracer.spanBuilder("sequencer.queue").setStartTimestamp(queuedAt).startSpan().end();
                }
                return work.get();
            }
        };
    }

    @Override
    public Outcome engine(Command command, Supplier<Outcome> execute) {
        long start = System.nanoTime();
        Span span = inTrace()
                ? tracer.spanBuilder("engine.execute").setAllAttributes(SpanAttributes.of(command)).startSpan()
                : Span.getInvalid();
        String outcomeTag = "error";
        try (Scope ignored = span.makeCurrent()) {
            Outcome o = execute.get();
            span.setAllAttributes(SpanAttributes.of(o));
            outcomeTag = o.accepted() ? "accepted" : o.rejection().name();
            return o;
        } catch (RuntimeException e) {
            span.recordException(e);
            span.setStatus(StatusCode.ERROR);
            throw e;
        } finally {
            span.end();
            Timer.builder("exchange.engine.execute").description("One call into the matching engine")
                    .tag("command", command.getClass().getSimpleName()).register(meters)
                    .record(System.nanoTime() - start, TimeUnit.NANOSECONDS);
            if (command instanceof Command.PlaceOrder p) {
                Counter.builder("exchange.orders").description("Orders the engine was asked to place")
                        .tag("instrument", p.instrument()).tag("side", String.valueOf(p.side()))
                        .tag("outcome", outcomeTag).register(meters).increment();
            }
        }
    }

    @Override
    public <T> T span(String name, Map<String, String> attributes, Supplier<T> body) {
        if (!inTrace()) {
            return body.get();
        }
        Span span = tracer.spanBuilder(name).setAllAttributes(SpanAttributes.allowed(attributes)).startSpan();
        try (Scope ignored = span.makeCurrent()) {
            return body.get();
        } catch (CommandRejected e) {
            // A refusal is an answer of the exchange, not a failure of the system: recorded, status stays unset.
            span.setAttribute("exchange.rejection", e.reason().name());
            throw e;
        } catch (RuntimeException e) {
            span.recordException(e);
            span.setStatus(StatusCode.ERROR);
            throw e;
        } finally {
            span.end();
        }
    }

    /** Is there a sampled span to hang a child on? */
    static boolean inTrace() {
        SpanContext current = Span.current().getSpanContext();
        return current.isValid() && current.isSampled();
    }
}
