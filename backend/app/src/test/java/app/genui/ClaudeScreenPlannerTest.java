package app.genui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import app.assistant.AnthropicMessages;
import application.genui.ScreenPlan;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The Claude planner against a fake HTTP transport: the real API is never called here (no key in CI). */
class ClaudeScreenPlannerTest {

    final JsonMapper json = JsonMapper.builder().build();
    final List<String> sent = new ArrayList<>();

    ClaudeScreenPlanner with(int status, String reply) {
        return new ClaudeScreenPlanner(new AnthropicMessages((uri, headers, body) -> {
            sent.add(body);
            return new AnthropicMessages.Transport.Response(status, reply);
        }, "https://fake.local", "test-key", json), "claude-haiku-5-5", 1024);
    }

    static final String TOOL_REPLY = """
            {"id":"msg_1","type":"message","role":"assistant","stop_reason":"tool_use","content":[
              {"type":"text","text":"Here is your screen."},
              {"type":"tool_use","id":"tu_1","name":"render_screen","input":{"title":"Купоны в этом месяце","blocks":[
                {"type":"summary","title":"Всего","source":"coupons.total","days":30,"limit":null,"instrument":null,"target":null},
                {"type":"list","title":"Даты","source":"coupons.upcoming","days":"30","limit":null,"instrument":null,"target":null},
                {"type":"button","title":"Облигации","source":null,"days":null,"limit":null,"instrument":null,"target":"bonds"}]}}]}
            """;

    @Test
    void sendsOnlyTheQuestionAndLanguageAfterACachedPromptAndTool() {
        with(200, TOOL_REPLY).plan("Какие купоны мне придут в этом месяце?", "ru");
        JsonNode body = json.readTree(sent.getFirst());
        assertEquals("claude-haiku-5-5", body.get("model").asString());
        assertEquals("ephemeral", body.get("system").get(0).get("cache_control").get("type").asString());
        assertTrue(body.get("system").get(0).get("text").asString().contains("coupons.upcoming"), "the catalog is in the prompt");
        JsonNode tool = body.get("tools").get(0);
        assertEquals("render_screen", tool.get("name").asString());
        assertTrue(tool.get("strict").asBoolean());
        JsonNode blockProps = tool.get("input_schema").get("properties").get("blocks").get("items").get("properties");
        assertEquals("[\"summary\",\"list\",\"chart\",\"button\"]", blockProps.get("type").get("enum").toString());
        assertEquals("auto", body.get("tool_choice").get("type").asString());
        assertTrue(body.get("tool_choice").get("disable_parallel_tool_use").asBoolean());
        assertEquals(1, body.get("messages").size());
        assertEquals("<question>Какие купоны мне придут в этом месяце?</question>\nlanguage: Russian",
                body.get("messages").get(0).get("content").asString());
    }

    @Test
    void readsThePlanFromTheToolCallAndMarksANonIntegerParameterAsInvalid() {
        ScreenPlan plan = with(200, TOOL_REPLY).plan("q", "ru").orElseThrow();
        assertEquals("Купоны в этом месяце", plan.title());
        assertEquals(new ScreenPlan.Block("summary", "Всего", "coupons.total", 30, null, null, null), plan.blocks().get(0));
        assertEquals(-1, plan.blocks().get(1).days(), "\"30\" as a string is not a number; the validator rejects -1");
        assertEquals("bonds", plan.blocks().get(2).target());
    }

    @Test
    void noToolCallOrARefusalIsNoPlan() {
        assertTrue(with(200, "{\"stop_reason\":\"end_turn\",\"content\":[{\"type\":\"text\",\"text\":\"Купите облигации\"}]}")
                .plan("q", "ru").isEmpty());
        assertTrue(with(200, "{\"stop_reason\":\"refusal\",\"content\":[]}").plan("q", "ru").isEmpty());
    }

    @Test
    void anErrorStatusThrowsWithTheApiMessageButNotTheKey() {
        var e = assertThrows(AnthropicMessages.ApiError.class, () -> with(400,
                "{\"type\":\"error\",\"error\":{\"type\":\"invalid_request_error\",\"message\":\"schema not supported\"}}").plan("q", "en"));
        assertEquals(400, e.status);
        assertTrue(e.getMessage().contains("schema not supported"));
        assertFalse(e.getMessage().contains("test-key"));
        assertThrows(IllegalStateException.class, () -> with(529, "overloaded").plan("q", "en"));
    }
}
