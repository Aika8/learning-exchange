package app.journal;

import application.Journal;
import engine.Event;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.api.trace.Tracer;
import io.opentelemetry.context.Scope;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Pattern: Decorator — a {@code journal.append} span and the {@code exchange.journal.append} timer around every
 * append, without the {@link Journal} port or the file adapter knowing. See docs/adr/0043-opentelemetry-traces-and-metrics.md.
 *
 * <p>The replay at start ({@link #readAll()}) is passed through untimed: it runs once, before anyone is watching.
 */
public final class TracingJournal implements Journal {

    private final Journal delegate;
    private final Tracer tracer;
    private final Timer appendTimer;

    public TracingJournal(Journal delegate, Tracer tracer, MeterRegistry meters) {
        this.delegate = delegate;
        this.tracer = tracer;
        this.appendTimer = Timer.builder("exchange.journal.append").description("Appending one batch of events")
                .register(meters);
    }

    @Override
    public void append(List<Event> batch) {
        long start = System.nanoTime();
        var parent = Span.current().getSpanContext();
        Span span = parent.isValid() && parent.isSampled()
                ? tracer.spanBuilder("journal.append").setAttribute("exchange.events", batch.size()).startSpan()
                : Span.getInvalid();
        try (Scope ignored = span.makeCurrent()) {
            delegate.append(batch);
        } catch (RuntimeException e) {
            span.recordException(e);
            span.setStatus(StatusCode.ERROR);
            throw e;
        } finally {
            span.end();
            appendTimer.record(System.nanoTime() - start, TimeUnit.NANOSECONDS);
        }
    }

    @Override
    public List<Event> readAll() {
        return delegate.readAll();
    }
}
