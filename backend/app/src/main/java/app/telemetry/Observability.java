package app.telemetry;

import io.micrometer.core.instrument.MeterRegistry;
import io.opentelemetry.api.trace.Tracer;

/**
 * What the adapters need to observe themselves (ADR-0043): our own tracer (instrumentation scope
 * {@code learning-exchange}) and the meter registry. One bean, so no adapter has to choose between Boot's tracers.
 */
public record Observability(Tracer tracer, MeterRegistry meters) {

    /** The instrumentation scope our own spans carry; Spring's HTTP spans carry Spring's. */
    public static final String SCOPE = "learning-exchange";
}
