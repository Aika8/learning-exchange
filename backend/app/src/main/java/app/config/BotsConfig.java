package app.config;

import app.telemetry.Observability;
import app.telemetry.SpanAttributes;
import application.SimulationClock;
import application.Telemetry;
import application.TradingService;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.Tracer;
import io.opentelemetry.context.Context;
import io.opentelemetry.context.Scope;
import bots.BotConfig;
import bots.BotFactory;
import bots.BotRunner;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Starts the bots from bots.yaml on a scheduler; off in tests ({@code exchange.bots-enabled=false}). Every
 * {@code exchange.telemetry.bot-tick-every}-th tick is a {@code bot.tick} trace (ADR-0043): each bot's decision is a
 * {@code bot.step} span below it, and its orders go down to the engine and the journal like a person's.
 */
@Configuration
@ConditionalOnProperty(name = "exchange.bots-enabled", havingValue = "true")
public class BotsConfig {

    private static final Logger log = LoggerFactory.getLogger(BotsConfig.class);

    @Bean
    BotRunner botRunner(TradingService market, SimulationClock clock, ExchangeProperties props, Telemetry telemetry,
                        Observability observability,
                        @Value("${exchange.telemetry.bot-tick-every:10}") int botTickEvery) throws IOException {
        BotConfig cfg;
        try (InputStream in = Files.newInputStream(Path.of(props.botsFile()))) {
            cfg = BotFactory.parse(in);
        }
        BotRunner runner = BotFactory.runner(cfg, market, clock).withTelemetry(telemetry);
        Tracer tracer = observability.tracer();
        long[] ticks = {0};
        log.info("{} bots on {} markets from {} (seed {})", runner.bots().size(), cfg.markets().size(), props.botsFile(), cfg.seed());
        ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(
                Thread.ofPlatform().name("bots").daemon().factory());
        scheduler.scheduleWithFixedDelay(() -> {
            boolean traced = botTickEvery > 0 && ticks[0]++ % botTickEvery == 0;
            Span span = traced ? tracer.spanBuilder("bot.tick").setParent(Context.root()).startSpan() : Span.getInvalid();
            try (Scope ignored = span.makeCurrent()) {
                runner.tick();
            } catch (RuntimeException e) {
                SpanAttributes.failed(span, e);
                log.warn("bot tick failed", e);
            } finally {
                span.end();
            }
        }, cfg.tickMillis(), cfg.tickMillis(), TimeUnit.MILLISECONDS);
        return runner;
    }
}
