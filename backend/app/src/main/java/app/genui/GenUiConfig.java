package app.genui;

import app.assistant.ObservedTransport;
import app.telemetry.Observability;
import app.assistant.AnthropicMessages;
import application.TradingService;
import application.assistant.AdviceGuard;
import application.assistant.Assistant;
import application.assistant.FactsCollector;
import application.genui.GenUiService;
import application.genui.KeywordPlanner;
import application.genui.PlanValidator;
import application.genui.ScreenPlanner;
import application.genui.ScreenResolver;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

/**
 * Wires generative UI (ADR-0042): the Claude planner when {@code ANTHROPIC_API_KEY} is set, then the keyword planner,
 * then the assistant's text answer. Model, token cap and timeout come from {@code genui.*}; the API URL and the
 * key switch are the assistant's ({@code assistant.base-url}, {@code assistant.use-key}).
 *
 * <p>Pattern: Factory — the chain is assembled once, here.
 */
@Configuration
public class GenUiConfig {

    private static final Logger log = LoggerFactory.getLogger(GenUiConfig.class);

    @Bean
    GenUiService genUiService(@Value("${genui.model:claude-haiku-5-5}") String model,
                              @Value("${genui.max-tokens:2048}") int maxTokens,
                              @Value("${genui.timeout-seconds:10}") int timeoutSeconds,
                              @Value("${assistant.base-url:https://api.anthropic.com}") String baseUrl,
                              @Value("${assistant.use-key:true}") boolean useKey,
                              TradingService market, Assistant assistant, FactsCollector facts, JsonMapper json,
                              Observability observability) {
        ScreenResolver resolver = new ScreenResolver(market);
        List<ScreenPlanner> planners = new ArrayList<>();
        String key = System.getenv("ANTHROPIC_API_KEY");
        if (useKey && key != null && !key.isBlank()) {
            AnthropicMessages.Transport transport = new ObservedTransport(
                    AnthropicMessages.Transport.jdk(Duration.ofSeconds(timeoutSeconds)), "genui",
                    observability.tracer(), observability.meters(), json);
            AnthropicMessages api = new AnthropicMessages(transport, baseUrl, key, json);
            planners.add(new ClaudeScreenPlanner(api, model, maxTokens));
            log.info("genui: {} with keyword and text fallbacks", model);
        } else {
            log.info("genui: keyword planner only (no ANTHROPIC_API_KEY)");
        }
        planners.add(new KeywordPlanner(resolver::instruments));
        AdviceGuard guard = new AdviceGuard();
        return new GenUiService(planners, new PlanValidator(guard), resolver, guard,
                (account, question) -> assistant.answer(question, facts.collect(account, null)));
    }
}
