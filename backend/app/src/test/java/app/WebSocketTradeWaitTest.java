package app;

import static org.junit.jupiter.api.Assertions.assertEquals;

import app.support.WsProbe;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The trade stream end to end, waiting for each expected message instead of reading for a fixed window (the old
 * {@code WebSocketTest} read for 3 s and went red on loaded CI runners). The test finds its own trade by id — any
 * trade newer than the last one before its orders, with the buyer as aggressor — so resting orders that earlier test
 * classes left in the shared Spring context cannot hide it.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"exchange.journal=memory", "exchange.bots-enabled=false"})
class WebSocketTradeWaitTest {

    /** Bounded, and long: every wait returns as soon as its message arrives, so this only adds CI headroom. */
    private static final Duration WAIT = Duration.ofSeconds(20);

    @LocalServerPort
    int port;

    @Autowired
    JsonMapper json;

    @Test
    void tradeBookAndAccountNudgeArriveForTheSubscriber() throws Exception {
        HttpClient http = HttpClient.newHttpClient();
        String seller = login(http, "ws-wait-a");
        String buyer = login(http, "ws-wait-b");
        try (WsProbe ws = WsProbe.connect(http, port, buyer, json)) {
            var answers = ws.subscribe(WAIT, "market.SILK-SPARK.trades", "market.SILK-SPARK.book",
                    "account.acc-ws-wait-b", "account.acc-ws-wait-a");
            ContractTest.assertValid("WsTradesMessage", answers.get(0).toString());
            ContractTest.assertValid("WsBookMessage", answers.get(1).toString());
            ContractTest.assertValid("WsAccountMessage", answers.get(2).toString());
            ContractTest.assertValid("WsErrorMessage", answers.get(3).toString());
            assertEquals("UNAUTHORIZED", answers.get(3).get("error").get("code").asString(), answers.get(3).toString());

            // The hub never repeats an identical book (M4): if an earlier test class left this shared context's book
            // empty at our price, a trade at that price would change nothing visible. Trade at another price.
            long lastPrice = answers.get(1).path("data").path("lastPrice").asLong(0);
            long ourPrice = lastPrice == 10300 ? 10200 : 10300;
            long lastTradeBefore = lastTradeId(http);
            int from = ws.mark();
            post(http, seller, "{\"instrument\":\"SILK-SPARK\",\"side\":\"SELL\",\"type\":\"LIMIT\",\"price\":" + ourPrice + ",\"qty\":2}");
            post(http, buyer, "{\"instrument\":\"SILK-SPARK\",\"side\":\"BUY\",\"type\":\"MARKET\",\"qty\":2}");

            JsonNode trades = ws.await("trade newer than #" + lastTradeBefore, from, WAIT,
                    m -> "market.SILK-SPARK.trades".equals(m.path("channel").asString(""))
                            && newestBuy(m, lastTradeBefore) != null);
            ContractTest.assertValid("WsTradesMessage", trades.toString());
            long price = newestBuy(trades, lastTradeBefore).get("price").asLong();

            JsonNode book = ws.await("book with lastPrice " + price, from, WAIT,
                    m -> "market.SILK-SPARK.book".equals(m.path("channel").asString(""))
                            && m.path("data").path("lastPrice").asLong(0) == price);
            ContractTest.assertValid("WsBookMessage", book.toString());

            JsonNode nudge = ws.await("TRADE nudge on account.acc-ws-wait-b", from, WAIT,
                    m -> "account.acc-ws-wait-b".equals(m.path("channel").asString(""))
                            && m.path("data").path("reasons").toString().contains("TRADE"));
            ContractTest.assertValid("WsAccountMessage", nudge.toString());
        }
    }

    /** The last trade in the message newer than {@code after} with the buyer as aggressor, or null. */
    private static JsonNode newestBuy(JsonNode message, long after) {
        JsonNode found = null;
        for (JsonNode t : message.path("data")) {
            if (t.path("tradeId").asLong() > after && "BUY".equals(t.path("aggressorSide").asString(""))) {
                found = t;
            }
        }
        return found;
    }

    private long lastTradeId(HttpClient http) throws Exception {
        HttpResponse<String> r = http.send(HttpRequest.newBuilder(
                URI.create("http://localhost:" + port + "/api/v1/instruments/SILK-SPARK/trades?limit=1")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, r.statusCode(), r.body());
        JsonNode list = json.readTree(r.body());
        return list.isEmpty() ? 0 : list.get(0).get("tradeId").asLong();
    }

    private String login(HttpClient http, String name) throws Exception {
        HttpResponse<String> r = http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/auth/dev-login"))
                .POST(HttpRequest.BodyPublishers.ofString("{\"name\":\"" + name + "\"}"))
                .header("Content-Type", "application/json").build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(200, r.statusCode(), r.body());
        return json.readTree(r.body()).get("token").asString();
    }

    private void post(HttpClient http, String token, String body) throws Exception {
        HttpResponse<String> r = http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/orders"))
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .header("Content-Type", "application/json").header("Authorization", "Bearer " + token).build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(201, r.statusCode(), r.body());
    }
}
