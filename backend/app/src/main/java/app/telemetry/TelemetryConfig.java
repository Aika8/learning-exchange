package app.telemetry;

import application.Telemetry;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.opentelemetry.api.OpenTelemetry;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Wires OpenTelemetry into the hexagon (ADR-0043). Spring Boot builds the {@link OpenTelemetry} SDK (tracer provider,
 * sampler, OTLP exporter when an endpoint is set) and the Micrometer registry; this class only hands them to our
 * adapters. Without them (a test slice) everything falls back to no-op, so nothing here can stop the exchange.
 */
@Configuration
public class TelemetryConfig {

    @Bean
    Observability observability(ObjectProvider<OpenTelemetry> openTelemetry, ObjectProvider<MeterRegistry> meters) {
        return new Observability(openTelemetry.getIfAvailable(OpenTelemetry::noop).getTracer(Observability.SCOPE),
                meters.getIfAvailable(SimpleMeterRegistry::new));
    }

    @Bean
    Telemetry telemetry(Observability o) {
        return new OtelTelemetry(o.tracer(), o.meters());
    }
}
