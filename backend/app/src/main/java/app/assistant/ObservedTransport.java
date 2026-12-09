package app.assistant;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanKind;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.api.trace.Tracer;
import io.opentelemetry.context.Scope;
import java.io.IOException;
import java.net.URI;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Pattern: Decorator on the {@link AnthropicMessages.Transport} seam — every Claude call becomes a
 * {@code claude.messages} client span, the {@code claude.calls} timer and the {@code claude.tokens} counter, tagged
 * with the feature that asked ({@code assistant} or {@code genui}). See docs/adr/0043-opentelemetry-traces-and-metrics.md.
 *
 * <p>Only the model and the token counts are read from the bodies: never the prompt, the answer or the key.
 */
public final class ObservedTransport implements AnthropicMessages.Transport {

    private final AnthropicMessages.Transport delegate;
    private final String feature;
    private final Tracer tracer;
    private final MeterRegistry meters;
    private final JsonMapper json;

    public ObservedTransport(AnthropicMessages.Transport delegate, String feature, Tracer tracer, MeterRegistry meters,
                             JsonMapper json) {
        this.delegate = delegate;
        this.feature = feature;
        this.tracer = tracer;
        this.meters = meters;
        this.json = json;
    }

    @Override
    public Response post(URI uri, Map<String, String> headers, String body) throws IOException, InterruptedException {
        long start = System.nanoTime();
        Span span = tracer.spanBuilder("claude.messages").setSpanKind(SpanKind.CLIENT)
                .setAttribute("claude.feature", feature)
                .setAttribute("gen_ai.system", "anthropic")
                .setAttribute("gen_ai.request.model", field(body, "model"))
                .startSpan();
        String outcome = "error";
        try (Scope ignored = span.makeCurrent()) {
            Response r = delegate.post(uri, headers, body);
            span.setAttribute("http.response.status_code", r.status());
            outcome = r.status() / 100 == 2 ? "ok" : "http_" + r.status();
            if (r.status() / 100 == 2) {
                tokens(span, r.body());
            } else {
                span.setStatus(StatusCode.ERROR);
            }
            return r;
        } catch (IOException | RuntimeException e) {
            span.recordException(e);
            span.setStatus(StatusCode.ERROR);
            throw e;
        } finally {
            span.end();
            Timer.builder("claude.calls").description("Calls to the Claude Messages API")
                    .tag("feature", feature).tag("outcome", outcome).register(meters)
                    .record(System.nanoTime() - start, TimeUnit.NANOSECONDS);
        }
    }

    private void tokens(Span span, String responseBody) {
        JsonNode usage;
        try {
            usage = json.readTree(responseBody).path("usage");
        } catch (RuntimeException notJson) {
            return; // the gateway reports it; telemetry only counts what it can read
        }
        long in = usage.path("input_tokens").asLong(0);
        long out = usage.path("output_tokens").asLong(0);
        span.setAttribute("gen_ai.usage.input_tokens", in);
        span.setAttribute("gen_ai.usage.output_tokens", out);
        Counter.builder("claude.tokens").tag("feature", feature).tag("type", "input").register(meters).increment(in);
        Counter.builder("claude.tokens").tag("feature", feature).tag("type", "output").register(meters).increment(out);
    }

    private String field(String body, String name) {
        try {
            return json.readTree(body).path(name).asString("");
        } catch (RuntimeException notJson) {
            return "";
        }
    }
}
