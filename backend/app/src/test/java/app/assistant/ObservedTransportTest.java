package app.assistant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.sdk.testing.exporter.InMemorySpanExporter;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.opentelemetry.sdk.trace.export.SimpleSpanProcessor;
import java.io.IOException;
import java.net.URI;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/** ADR-0043: a Claude call is a span with model and tokens, a timer and token counters — never the prompt or the key. */
class ObservedTransportTest {

    private final InMemorySpanExporter exporter = InMemorySpanExporter.create();
    private final SdkTracerProvider provider = SdkTracerProvider.builder()
            .addSpanProcessor(SimpleSpanProcessor.create(exporter)).build();
    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();
    private final JsonMapper json = JsonMapper.builder().build();

    private ObservedTransport transport(AnthropicMessages.Transport fake) {
        return new ObservedTransport(fake, "genui", provider.get("test"), meters, json);
    }

    @Test
    void aCallIsMeasuredWithoutItsContent() throws Exception {
        String body = "{\"model\":\"claude-haiku-5-5\",\"messages\":[{\"role\":\"user\",\"content\":\"should I sell my SILK?\"}]}";
        transport((u, h, b) -> new AnthropicMessages.Transport.Response(200,
                "{\"content\":[{\"type\":\"text\",\"text\":\"secret answer\"}],\"usage\":{\"input_tokens\":120,\"output_tokens\":45}}"))
                .post(URI.create("https://example.invalid/v1/messages"), Map.of("x-api-key", "sk-test-key"), body);

        SpanData s = exporter.getFinishedSpanItems().getFirst();
        assertEquals("claude.messages", s.getName());
        assertEquals("claude-haiku-5-5", s.getAttributes().get(AttributeKey.stringKey("gen_ai.request.model")));
        assertEquals(120L, s.getAttributes().get(AttributeKey.longKey("gen_ai.usage.input_tokens")));
        assertEquals(45L, s.getAttributes().get(AttributeKey.longKey("gen_ai.usage.output_tokens")));
        String all = s.getAttributes().toString() + s.getEvents();
        for (String secret : new String[] {"sell my SILK", "secret answer", "sk-test-key"}) {
            assertFalse(all.contains(secret), secret);
        }
        assertEquals(120.0, meters.get("claude.tokens").tag("feature", "genui").tag("type", "input").counter().count());
        assertEquals(45.0, meters.get("claude.tokens").tag("feature", "genui").tag("type", "output").counter().count());
        assertEquals(1, meters.get("claude.calls").tag("feature", "genui").tag("outcome", "ok").timer().count());
    }

    @Test
    void failuresAreErrorsAndStillTimed() {
        assertThrows(IOException.class, () -> transport((u, h, b) -> {
            throw new IOException("unreachable");
        }).post(URI.create("https://example.invalid/v1/messages"), Map.of(), "{}"));
        assertEquals(StatusCode.ERROR, exporter.getFinishedSpanItems().getFirst().getStatus().getStatusCode());
        assertEquals(1, meters.get("claude.calls").tag("outcome", "error").timer().count());
    }
}
