package app.telemetry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.micrometer.core.instrument.MeterRegistry;
import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.sdk.testing.exporter.InMemorySpanExporter;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.data.SpanData;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.micrometer.tracing.test.autoconfigure.AutoConfigureTracing;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import tools.jackson.databind.json.JsonMapper;

/**
 * ADR-0043 on the real application: one order placed over HTTP is one trace —
 * {@code http post} → {@code exchange.place} → {@code sequencer.queue}, {@code engine.execute}, {@code journal.append}
 * — and the market-data broadcast that carries its events links back to it. Nothing about the person is in any span.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"exchange.journal=memory", "exchange.bots-enabled=false", "management.tracing.sampling.probability=1.0"})
@AutoConfigureTracing
class OrderTraceTest {

    /** A person's details that must never reach a span. */
    private static final String NAME = "Patricia Quill";
    private static final String IDEMPOTENCY_KEY = "idem-key-patricia-7f3";
    private static final String NOTE = "my private reason to buy";

    @TestConfiguration
    static class Exporter {
        @Bean
        InMemorySpanExporter inMemorySpanExporter() {
            return InMemorySpanExporter.create();
        }
    }

    @LocalServerPort
    int port;
    @Autowired
    InMemorySpanExporter spans;
    @Autowired
    SdkTracerProvider tracerProvider;
    @Autowired
    MeterRegistry meters;
    @Autowired
    JsonMapper json;

    @Test
    void oneOrderIsOneTraceFromHttpToJournalAndTheBroadcastLinksToIt() throws Exception {
        HttpClient http = HttpClient.newHttpClient();
        String token = login(http, NAME);
        spans.reset();

        HttpResponse<String> placed = http.send(HttpRequest.newBuilder(URI.create(base() + "/orders"))
                .POST(HttpRequest.BodyPublishers.ofString("""
                        {"instrument":"SILK-SPARK","side":"BUY","type":"LIMIT","price":9000,"qty":3,
                         "journal":{"why":"%s","mood":"CALM"}}""".formatted(NOTE)))
                .header("Content-Type", "application/json").header("Authorization", "Bearer " + token)
                .header("Idempotency-Key", IDEMPOTENCY_KEY).build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(201, placed.statusCode(), placed.body());
        long orderId = json.readTree(placed.body()).get("orderId").asLong();

        SpanData place = await(s -> s.getName().equals("exchange.place"));
        SpanData broadcast = await(s -> s.getName().equals("market-data.broadcast")
                && s.getLinks().stream().anyMatch(l -> l.getSpanContext().getSpanId().equals(place.getSpanId())));
        List<SpanData> trace = spans.getFinishedSpanItems().stream()
                .filter(s -> s.getTraceId().equals(place.getTraceId())).toList();

        SpanData httpSpan = parentOf(place, trace).orElseThrow(() -> new AssertionError("exchange.place has an HTTP parent"));
        assertTrue(httpSpan.getName().toLowerCase(Locale.ROOT).contains("post"), httpSpan.getName());
        assertTrue(httpSpan.getParentSpanContext().isValid() == false, "the HTTP request is the root of the trace");
        assertEquals("SILK-SPARK", place.getAttributes().get(AttributeKey.stringKey("exchange.instrument")));
        assertEquals("BUY", place.getAttributes().get(AttributeKey.stringKey("exchange.side")));

        // On the sequencer thread, still in the same trace: the context was carried across the single writer.
        SpanData queue = only("sequencer.queue", place, trace);
        SpanData engine = trace.stream().filter(s -> s.getName().equals("engine.execute")
                && s.getParentSpanId().equals(place.getSpanId())
                && "PlaceOrder".equals(s.getAttributes().get(AttributeKey.stringKey("exchange.command"))))
                .findFirst().orElseThrow(() -> new AssertionError("engine.execute(PlaceOrder) under exchange.place: " + names(trace)));
        SpanData journal = trace.stream().filter(s -> s.getName().equals("journal.append")
                && s.getParentSpanId().equals(place.getSpanId())).findFirst()
                .orElseThrow(() -> new AssertionError("journal.append under exchange.place: " + names(trace)));
        assertTrue(queue.getEndEpochNanos() <= engine.getStartEpochNanos(), "the command waits, then runs");
        assertTrue(engine.getEndEpochNanos() <= journal.getStartEpochNanos(), "the engine decides, then the journal records");
        assertTrue(engine.getAttributes().get(AttributeKey.booleanKey("exchange.accepted")));
        assertEquals(orderId, engine.getAttributes().get(AttributeKey.longKey("exchange.order_id")));
        assertEquals("LIMIT", engine.getAttributes().get(AttributeKey.stringKey("exchange.order_type")));
        assertTrue(journal.getAttributes().get(AttributeKey.longKey("exchange.events")) >= 1);

        // The broadcast is its own trace: one tick carries many orders, so it links instead of having a parent.
        assertFalse(broadcast.getParentSpanContext().isValid());
        assertTrue(broadcast.getAttributes().get(AttributeKey.longKey("exchange.events")) >= 1);

        assertNoPersonalData(spans.getFinishedSpanItems());

        assertNotNull(meters.find("exchange.orders").tag("instrument", "SILK-SPARK").tag("outcome", "accepted").counter());
        assertNotNull(meters.find("exchange.engine.execute").tag("command", "PlaceOrder").timer());
        assertNotNull(meters.find("exchange.journal.append").timer());
        assertNotNull(meters.find("exchange.sequencer.wait").timer());
        assertNotNull(meters.find("exchange.ws.clients").gauge());
        assertNotNull(meters.find("http.server.requests").timer());
    }

    @Test
    void aRejectedOrderIsAnAnswerNotAnError() throws Exception {
        HttpClient http = HttpClient.newHttpClient();
        String token = login(http, "trace-poor");
        spans.reset();
        HttpResponse<String> r = http.send(HttpRequest.newBuilder(URI.create(base() + "/orders"))
                .POST(HttpRequest.BodyPublishers.ofString(
                        "{\"instrument\":\"SILK-SPARK\",\"side\":\"BUY\",\"type\":\"LIMIT\",\"price\":9000,\"qty\":999999999}"))
                .header("Content-Type", "application/json").header("Authorization", "Bearer " + token).build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(422, r.statusCode(), r.body());
        SpanData engine = await(s -> s.getName().equals("engine.execute")
                && Boolean.FALSE.equals(s.getAttributes().get(AttributeKey.booleanKey("exchange.accepted"))));
        assertEquals("INSUFFICIENT_FUNDS", engine.getAttributes().get(AttributeKey.stringKey("exchange.rejection")));
        assertEquals(io.opentelemetry.api.trace.StatusCode.UNSET, engine.getStatus().getStatusCode());
        SpanData place = await(s -> s.getName().equals("exchange.place") && s.getTraceId().equals(engine.getTraceId()));
        assertEquals("INSUFFICIENT_FUNDS", place.getAttributes().get(AttributeKey.stringKey("exchange.rejection")));
        assertNotNull(meters.find("exchange.orders").tag("outcome", "INSUFFICIENT_FUNDS").counter());
    }

    @Test
    void aTypedInstrumentNeitherGrowsTheMetricsNorReachesASpan() throws Exception {
        HttpClient http = HttpClient.newHttpClient();
        String token = login(http, "trace-typo");
        spans.reset();
        String typed = "my-own-text-" + System.nanoTime();
        HttpResponse<String> r = http.send(HttpRequest.newBuilder(URI.create(base() + "/orders"))
                .POST(HttpRequest.BodyPublishers.ofString(
                        "{\"instrument\":\"" + typed + "\",\"side\":\"BUY\",\"type\":\"MARKET\",\"qty\":1}"))
                .header("Content-Type", "application/json").header("Authorization", "Bearer " + token).build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(404, r.statusCode(), r.body());
        SpanData engine = await(s -> s.getName().equals("engine.execute")
                && "UNKNOWN_INSTRUMENT".equals(s.getAttributes().get(AttributeKey.stringKey("exchange.rejection"))));
        assertEquals("other", engine.getAttributes().get(AttributeKey.stringKey("exchange.instrument")));
        assertTrue(meters.find("exchange.orders").tag("instrument", typed).counters().isEmpty(), "no tag per typed string");
        assertNotNull(meters.find("exchange.orders").tag("instrument", "other").tag("outcome", "UNKNOWN_INSTRUMENT").counter());
        String everything = spans.getFinishedSpanItems().stream().map(s -> s.getName() + " " + s.getAttributes()).toList().toString();
        assertFalse(everything.contains(typed), everything);
    }

    @Test
    void theWebSocketHandshakeDoesNotPutTheTokenInASpan() throws Exception {
        HttpClient http = HttpClient.newHttpClient();
        String token = login(http, NAME);
        spans.reset();
        var ws = http.newWebSocketBuilder().buildAsync(URI.create("ws://localhost:" + port + "/ws?token=" + token),
                new java.net.http.WebSocket.Listener() { }).get(5, TimeUnit.SECONDS);
        SpanData handshake = await(s -> s.getName().toLowerCase(Locale.ROOT).startsWith("http get"));
        ws.abort();
        String everything = spans.getFinishedSpanItems().stream().map(s -> s.getName() + " " + s.getAttributes())
                .toList().toString();
        assertFalse(everything.contains(token), () -> "the token leaks into " + handshake.getName() + ": " + everything);
        assertNoPersonalData(spans.getFinishedSpanItems());
    }

    private void assertNoPersonalData(List<SpanData> all) {
        String account = "acc-" + NAME.toLowerCase(Locale.ROOT).replace(' ', '-');
        for (SpanData s : all) {
            String everything = (s.getName() + " " + s.getAttributes() + " " + s.getEvents() + " "
                    + s.getLinks().stream().map(l -> l.getAttributes().toString()).toList()).toLowerCase(Locale.ROOT);
            for (String secret : List.of(account, "patricia", "quill", IDEMPOTENCY_KEY, NOTE, "bearer")) {
                assertFalse(everything.contains(secret.toLowerCase(Locale.ROOT)),
                        () -> "span " + s.getName() + " leaks '" + secret + "': " + everything);
            }
        }
    }

    private SpanData await(Predicate<SpanData> match) {
        long deadline = System.currentTimeMillis() + 10_000;
        while (System.currentTimeMillis() < deadline) {
            tracerProvider.forceFlush().join(1, TimeUnit.SECONDS);
            Optional<SpanData> found = spans.getFinishedSpanItems().stream().filter(match).findFirst();
            if (found.isPresent()) {
                return found.get();
            }
            try {
                Thread.sleep(50);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new AssertionError(e);
            }
        }
        throw new AssertionError("no matching span in " + names(spans.getFinishedSpanItems()));
    }

    private static Optional<SpanData> parentOf(SpanData child, List<SpanData> trace) {
        return trace.stream().filter(s -> s.getSpanId().equals(child.getParentSpanId())).findFirst();
    }

    private static SpanData only(String name, SpanData parent, List<SpanData> trace) {
        List<SpanData> found = trace.stream()
                .filter(s -> s.getName().equals(name) && s.getParentSpanId().equals(parent.getSpanId())).toList();
        assertEquals(1, found.size(), () -> name + " under " + parent.getName() + ": " + names(trace));
        return found.getFirst();
    }

    private static List<String> names(List<SpanData> all) {
        return all.stream().map(s -> s.getName() + "(" + s.getSpanId() + "←" + s.getParentSpanId() + ")").toList();
    }

    private String base() {
        return "http://localhost:" + port + "/api/v1";
    }

    private String login(HttpClient http, String name) throws Exception {
        HttpResponse<String> r = http.send(HttpRequest.newBuilder(URI.create(base() + "/auth/dev-login"))
                .POST(HttpRequest.BodyPublishers.ofString("{\"name\":\"" + name + "\"}"))
                .header("Content-Type", "application/json").build(), HttpResponse.BodyHandlers.ofString());
        return json.readTree(r.body()).get("token").asString();
    }
}
