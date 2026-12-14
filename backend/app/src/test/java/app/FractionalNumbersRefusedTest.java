package app;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import tools.jackson.databind.JsonNode;

/**
 * Prices, quantities and amounts are integer minor units (CLAUDE.md, {@code api/openapi.yaml} types them as integers).
 * A JSON number with a fractional part is a malformed request: 400 {@code BAD_REQUEST}, never truncated to a smaller
 * whole number. Every float is refused, even one with no fraction ({@code 10010.0}).
 */
@org.junit.jupiter.api.TestMethodOrder(org.junit.jupiter.api.MethodOrderer.MethodName.class) // inherited M2a checks first, before these orders
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"exchange.journal=memory", "exchange.bots-enabled=false", "exchange.economy-seed=11"}) // own context: its resting orders must not reach other contract tests
class FractionalNumbersRefusedTest extends ContractTest {

    @Test
    void zEveryFloatIsRefusedForPriceQtyAndAmountEvenWithoutAFraction() throws Exception {
        String me = call("POST", "/auth/dev-login", null, "{\"name\":\"fractions\"}", 200, "LoginResponse").get("token").asString();
        call("POST", "/me/deposits", me, "{\"asset\":\"SPARK\",\"amount\":500}", 200, "AccountDetails");

        assertBadRequest(call("POST", "/me/deposits", me, "{\"asset\":\"SPARK\",\"amount\":0.5}", 400, "Problem"));
        int before = callArray("GET", "/orders?open=true", me, 200, "Order").size();

        assertBadRequest(call("POST", "/orders", me, limit("100.10", "1"), 400, "Problem"));
        assertBadRequest(call("POST", "/orders", me, limit("100", "1.5"), 400, "Problem"));
        assertBadRequest(call("POST", "/orders", me,
                "{\"instrument\":\"SILK-SPARK\",\"side\":\"BUY\",\"type\":\"MARKET\",\"qty\":1.5}", 400, "Problem"));
        assertBadRequest(call("POST", "/orders", me, limit("10010.0", "1"), 400, "Problem"));
        assertEquals(before, callArray("GET", "/orders?open=true", me, 200, "Order").size(), "no order is created");
        assertEquals(0, callArray("GET", "/orders", me, 200, "Order").size(), "no order at all, not even a cancelled one");

        JsonNode placed = call("POST", "/orders", me, limit("10010", "1"), 201, "Order");
        assertEquals(10010, placed.get("price").asLong());
    }

    private static void assertBadRequest(JsonNode problem) {
        assertEquals("BAD_REQUEST", problem.get("code").asString());
    }

    private static String limit(String price, String qty) {
        return "{\"instrument\":\"SILK-SPARK\",\"side\":\"BUY\",\"type\":\"LIMIT\",\"price\":" + price + ",\"qty\":" + qty + "}";
    }
}
