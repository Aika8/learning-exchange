package app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * {@code POST /bff/mobile/genui} (ADR-0042) against {@code api/openapi.yaml}, with the keyword planner (the key is
 * switched off, so no test ever calls the real API): a coupon screen filled with my bond's coupon, a price chart, a
 * question that asks for advice, and the 400/401 cases.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"exchange.journal=memory", "exchange.bots-enabled=false", "assistant.use-key=false"})
class GenUiContractTest {

    @LocalServerPort
    int port;

    @Autowired
    JsonMapper json;

    final HttpClient http = HttpClient.newHttpClient();

    /** Like {@link ContractTest}'s helper; not inherited, so ContractTest's own checks do not run twice in a shared context. */
    JsonNode call(String method, String path, String token, String body, int status, String schema) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1" + path))
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body))
                .header("Content-Type", "application/json");
        if (token != null) {
            b.header("Authorization", "Bearer " + token);
        }
        HttpResponse<String> res = http.send(b.build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(status, res.statusCode(), method + " " + path + " → " + res.body());
        ContractTest.assertValid(schema, res.body());
        return json.readTree(res.body());
    }

    static List<String> types(JsonNode screen) {
        List<String> out = new ArrayList<>();
        screen.get("blocks").forEach(b -> out.add(b.get("type").asString()));
        return out;
    }

    @Test
    void genUiAnswersAsTheContractSays() throws Exception {
        String me = call("POST", "/auth/dev-login", null, "{\"name\":\"genui\"}", 200, "LoginResponse").get("token").asString();
        call("POST", "/me/deposits", me, "{\"asset\":\"GBND\",\"amount\":10}", 200, "AccountDetails");

        JsonNode coupons = call("POST", "/bff/mobile/genui", me, "{\"question\":\"Какие купоны мне придут в этом году?\",\"lang\":\"ru\"}", 200, "GenUiScreen");
        assertEquals("RULES", coupons.get("origin").asString());
        assertEquals(List.of("summary", "list", "button"), types(coupons));
        JsonNode rows = coupons.get("blocks").get(1).get("rows");
        assertTrue(rows.size() > 0, coupons.toString());
        assertEquals("GBND-SPARK", rows.get(0).get("label").asString());
        assertEquals(10, rows.get(0).get("qty").asLong());
        assertEquals(coupons.get("blocks").get(0).get("amount").get("value").asLong(),
                sum(rows), "the total is the sum of the rows");

        JsonNode chart = call("POST", "/bff/mobile/genui", me, "{\"question\":\"SILK price chart\",\"lang\":\"en\"}", 200, "GenUiScreen");
        assertEquals(List.of("chart", "button"), types(chart));
        assertEquals("instrument", chart.get("blocks").get(1).get("target").asString());

        JsonNode advice = call("POST", "/bff/mobile/genui", me, "{\"question\":\"Что мне купить?\"}", 200, "GenUiScreen");
        assertEquals("TEXT", advice.get("origin").asString());
        assertEquals("ADVICE_QUESTION", advice.get("fallbackReason").asString());
        assertTrue(advice.get("guarded").asBoolean());
        assertEquals(List.of("text"), types(advice));

        call("POST", "/bff/mobile/genui", me, "{\"question\":\"\"}", 400, "Problem");
        call("POST", "/bff/mobile/genui", me, "{\"question\":\"купоны\",\"lang\":\"de\"}", 400, "Problem");
        call("POST", "/bff/mobile/genui", null, "{\"question\":\"купоны\"}", 401, "Problem");
    }

    private static long sum(JsonNode rows) {
        long s = 0;
        for (JsonNode r : rows) {
            s += r.get("amount").get("value").asLong();
        }
        return s;
    }
}
