package app;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * {@code TradeNote.why} is {@code maxLength: 280} in {@code api/openapi.yaml}; JSON Schema counts characters (code points),
 * so an emoji (two UTF-16 units) counts once, not twice.
 */
@org.junit.jupiter.api.TestMethodOrder(org.junit.jupiter.api.MethodOrderer.MethodName.class) // inherited M2a checks first, before these orders
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"exchange.journal=memory", "exchange.bots-enabled=false", "exchange.economy-seed=10"}) // own context: its resting orders must not reach other contract tests
class TradeNoteWhyLengthTest extends ContractTest {

    @Test
    void zWhyIsMeasuredInCharactersAsTheContractSays() throws Exception {
        String me = call("POST", "/auth/dev-login", null, "{\"name\":\"why length\"}", 200, "LoginResponse").get("token").asString();
        call("POST", "/me/deposits", me, "{\"asset\":\"SPARK\",\"amount\":500}", 200, "AccountDetails");

        call("POST", "/orders", me, order("я".repeat(280)), 201, "Order");
        call("POST", "/orders", me, order("я".repeat(281)), 400, "Problem");
        call("POST", "/orders", me, order("😀".repeat(141)), 201, "Order");
    }

    private static String order(String why) {
        return "{\"instrument\":\"SILK-SPARK\",\"side\":\"BUY\",\"type\":\"LIMIT\",\"price\":100,\"qty\":1,"
                + "\"journal\":{\"why\":\"" + why + "\"}}";
    }
}
