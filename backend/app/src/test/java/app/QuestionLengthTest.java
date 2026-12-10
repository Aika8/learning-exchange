package app;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * {@code AskRequest.question} and {@code GenUiQuestion.question} are {@code maxLength: 500} in {@code api/openapi.yaml};
 * JSON Schema counts characters (code points), so an emoji (two UTF-16 units) counts once, not twice.
 */
@org.junit.jupiter.api.TestMethodOrder(org.junit.jupiter.api.MethodOrderer.MethodName.class) // inherited M2a checks first
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"exchange.journal=memory", "exchange.bots-enabled=false", "assistant.use-key=false",
                "exchange.economy-seed=11"}) // own context: its orders must not reach other contract tests
class QuestionLengthTest extends ContractTest {

    @Test
    void zQuestionIsMeasuredInCharactersAsTheContractSays() throws Exception {
        String me = call("POST", "/auth/dev-login", null, "{\"name\":\"question length\"}", 200, "LoginResponse").get("token").asString();

        String emoji = "😀".repeat(251); // 502 UTF-16 units, 251 characters
        String tooLong = "я".repeat(501);

        call("POST", "/assistant/ask", me, "{\"question\":\"" + emoji + "\"}", 200, "AssistantAnswer");
        call("POST", "/assistant/ask", me, "{\"question\":\"" + tooLong + "\"}", 400, "Problem");
        call("POST", "/bff/mobile/genui", me, "{\"question\":\"" + emoji + "\"}", 200, "GenUiScreen");
        call("POST", "/bff/mobile/genui", me, "{\"question\":\"" + tooLong + "\"}", 400, "Problem");
    }
}
