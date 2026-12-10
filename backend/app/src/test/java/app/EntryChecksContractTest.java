package app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import tools.jackson.databind.JsonNode;

/**
 * {@code GET /instruments/{id}/entry-checks} (LE-302) answers as {@code api/openapi.yaml} says: the checks for a known
 * instrument, the usual {@code UNKNOWN_INSTRUMENT} problem for an unknown one. Its own context (another economy seed),
 * so the books it fills do not meet the inherited tests' orders.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"exchange.journal=memory", "exchange.bots-enabled=false", "exchange.economy-seed=11"})
class EntryChecksContractTest extends ContractTest {

    @Test
    void aKnownInstrumentAnswersWithItsChecks() throws Exception {
        String dealer = call("POST", "/auth/dev-login", null, "{\"name\":\"entry checks dealer\"}", 200, "LoginResponse")
                .get("token").asString();
        call("POST", "/me/deposits", dealer, "{\"asset\":\"FORGE\",\"amount\":1000}", 200, "AccountDetails");

        // Only an ask: the bid side is empty, so the instrument is illiquid — a red reason not to enter.
        call("POST", "/orders", dealer, "{\"instrument\":\"FORGE-SPARK\",\"side\":\"SELL\",\"type\":\"LIMIT\",\"price\":30000,\"qty\":10}", 201, "Order");
        JsonNode oneSided = call("GET", "/instruments/FORGE-SPARK/entry-checks", null, null, 200, "EntryChecks");
        assertEquals("FORGE-SPARK", oneSided.get("instrument").asString());
        assertTrue(has(oneSided, "RED", "ILLIQUID"), oneSided.toString());

        // Both sides quoted: the empty-side reason is gone.
        call("POST", "/orders", dealer, "{\"instrument\":\"FORGE-SPARK\",\"side\":\"BUY\",\"type\":\"LIMIT\",\"price\":29900,\"qty\":10}", 201, "Order");
        JsonNode twoSided = call("GET", "/instruments/FORGE-SPARK/entry-checks", null, null, 200, "EntryChecks");
        assertTrue(!has(twoSided, "RED", "ILLIQUID"), twoSided.toString());
    }

    @Test
    void anUnknownInstrumentIsTheUsualProblem() throws Exception {
        JsonNode problem = call("GET", "/instruments/NOPE-SPARK/entry-checks", null, null, 404, "Problem");
        assertEquals("UNKNOWN_INSTRUMENT", problem.get("code").asString());
    }

    private static boolean has(JsonNode checks, String level, String check) {
        for (JsonNode f : checks.get("failed")) {
            if (level.equals(f.get("level").asString()) && check.equals(f.get("check").asString())) {
                return true;
            }
        }
        return false;
    }
}
