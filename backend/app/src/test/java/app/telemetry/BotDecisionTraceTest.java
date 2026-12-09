package app.telemetry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import app.journal.TracingJournal;
import application.ExchangeService;
import application.InMemoryJournal;
import application.ManualClock;
import bots.BotFactory;
import bots.BotRunner;
import engine.Instrument;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.Tracer;
import io.opentelemetry.context.Scope;
import io.opentelemetry.sdk.testing.exporter.InMemorySpanExporter;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.opentelemetry.sdk.trace.export.SimpleSpanProcessor;
import java.io.StringReader;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * ADR-0043 without Spring: a traced bot tick is {@code bot.tick} → {@code bot.step} per bot → {@code exchange.place}
 * → {@code engine.execute} and {@code journal.append}, carried onto the sequencer thread by the port. Untraced work
 * (an economy timer) makes no spans at all, but is still measured.
 */
class BotDecisionTraceTest {

    private static final String BOTS = """
            seed: 7
            tickMillis: 500
            markets:
              - instrument: SILK-SPARK
                fairValue: { start: 10000, volatilityBps: 4, floor: 100 }
                bots:
                  - { name: bot-mm, strategy: market-maker, capital: { SPARK: 100000000, SILK: 10000 },
                      params: { halfSpread: 10, step: 5, levels: 2, qty: 5, targetBase: 10000 } }
                  - { name: bot-noise, strategy: noise, capital: { SPARK: 5000000, SILK: 100 } }
            """;

    private final InMemorySpanExporter exporter = InMemorySpanExporter.create();
    private final SdkTracerProvider provider = SdkTracerProvider.builder()
            .addSpanProcessor(SimpleSpanProcessor.create(exporter)).build();
    private final Tracer tracer = provider.get(Observability.SCOPE);
    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();

    @Test
    void aTracedTickShowsEachBotsDecisionDownToTheJournal() throws Exception {
        OtelTelemetry telemetry = new OtelTelemetry(tracer, meters);
        ManualClock clock = new ManualClock(0);
        try (ExchangeService market = new ExchangeService(Instrument.ALL,
                new TracingJournal(new InMemoryJournal(), tracer, meters), clock, Map.of("SPARK", 1_000_000L),
                ExchangeService.Options.DEFAULT.observedBy(telemetry))) {
            BotRunner runner = BotFactory.runner(BotFactory.parse(new StringReader(BOTS)), market, clock)
                    .withTelemetry(telemetry);
            assertTrue(exporter.getFinishedSpanItems().isEmpty(), () -> "logging the bots in started no trace: "
                    + exporter.getFinishedSpanItems());
            Span tick = tracer.spanBuilder("bot.tick").startSpan();
            try (Scope ignored = tick.makeCurrent()) {
                runner.tick();
            } finally {
                tick.end();
            }
            int traced = exporter.getFinishedSpanItems().size();
            double placed = meters.find("exchange.orders").counters().stream().mapToDouble(c -> c.count()).sum();
            for (int i = 0; i < 5; i++) {
                clock.advance(500);
                runner.tick(); // untraced: measured, but no spans
            }
            assertEquals(traced, exporter.getFinishedSpanItems().size(), "an untraced tick makes no spans");
            assertTrue(meters.find("exchange.engine.execute").timers().stream().mapToLong(t -> t.count()).sum() > placed,
                    "untraced engine calls are still measured");
        }
        List<SpanData> spans = exporter.getFinishedSpanItems();
        String tickId = spans.stream().filter(s -> s.getName().equals("bot.tick")).findFirst().orElseThrow().getSpanId();
        List<SpanData> steps = spans.stream().filter(s -> s.getName().equals("bot.step")).toList();
        assertEquals(List.of("bot-mm", "bot-noise"),
                steps.stream().map(s -> s.getAttributes().get(AttributeKey.stringKey("bot.name"))).sorted().toList());
        steps.forEach(s -> assertEquals(tickId, s.getParentSpanId()));
        SpanData mm = steps.stream()
                .filter(s -> "bot-mm".equals(s.getAttributes().get(AttributeKey.stringKey("bot.name")))).findFirst().orElseThrow();
        assertEquals("SILK-SPARK", mm.getAttributes().get(AttributeKey.stringKey("exchange.instrument")));
        // A bot places through the same port as a person: bot.step → exchange.place → engine.execute, journal.append.
        List<SpanData> places = spans.stream().filter(s -> s.getName().equals("exchange.place")
                && s.getParentSpanId().equals(mm.getSpanId())).toList();
        assertFalse(places.isEmpty(), "the market maker quotes: its orders are exchange.place under its step");
        SpanData place = places.getFirst();
        assertTrue(spans.stream().anyMatch(s -> s.getName().equals("engine.execute") && s.getParentSpanId().equals(place.getSpanId())
                && "PlaceOrder".equals(s.getAttributes().get(AttributeKey.stringKey("exchange.command")))));
        assertTrue(spans.stream().anyMatch(s -> s.getName().equals("journal.append") && s.getParentSpanId().equals(place.getSpanId())));
        assertTrue(spans.stream().allMatch(s -> s.getTraceId().equals(mm.getTraceId())), "one tick, one trace");
        spans.forEach(s -> assertFalse(s.getAttributes().toString().contains("acc-"), () -> s.getName() + " has an account id"));
        assertTrue(meters.find("exchange.orders").counters().stream().mapToDouble(c -> c.count()).sum() > 0);
    }
}
