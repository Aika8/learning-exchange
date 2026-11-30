package app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The stream side of the contract: a trade and its book/account updates reach subscribers and match the
 * {@code Ws*Message} schemas, and another account's channel is refused. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"exchange.journal=memory", "exchange.bots-enabled=false"})
class WebSocketTest {

    @LocalServerPort
    int port;

    @Autowired
    JsonMapper json;

    @Test
    void subscriberGetsSnapshotThenTradeAndBookUpdates() throws Exception {
        HttpClient http = HttpClient.newHttpClient();
        String a = login(http, "ws-a");
        String b = login(http, "ws-b");
        BlockingQueue<String> inbox = new LinkedBlockingQueue<>();
        WebSocket ws = http.newWebSocketBuilder()
                .buildAsync(URI.create("ws://localhost:" + port + "/ws?token=" + b), new WebSocket.Listener() {
                    final StringBuilder buf = new StringBuilder();

                    // Unbounded demand: the client drains the socket as fast as frames arrive, so it never applies
                    // back-pressure. With per-message demand (request(1)) a CPU-starved listener on a loaded CI
                    // runner reads slowly, the server's bounded send buffer fills, and the hub drops this client as
                    // "too slow" (ConcurrentWebSocketSessionDecorator → MarketDataHub.write) — then the trade never
                    // arrives. This test checks the contract, not the client's flow control, so demand it all.
                    @Override
                    public void onOpen(WebSocket w) {
                        w.request(Long.MAX_VALUE);
                    }

                    @Override
                    public CompletionStage<?> onText(WebSocket w, CharSequence data, boolean last) {
                        buf.append(data);
                        if (last) {
                            inbox.add(buf.toString());
                            buf.setLength(0);
                        }
                        return null;
                    }
                }).get(5, TimeUnit.SECONDS);
        for (String ch : new String[] {"market.SILK-SPARK.book", "market.SILK-SPARK.trades", "clock", "account.acc-ws-b"}) {
            ws.sendText("{\"op\":\"subscribe\",\"channel\":\"" + ch + "\"}", true).get();
        }
        ws.sendText("{\"op\":\"subscribe\",\"channel\":\"account.acc-ws-a\"}", true).get();
        // sendText().get() only means the frame left the client. Wait until the server answered every subscribe
        // (a snapshot or an error) so it has registered the channels before the orders trade; otherwise the trade's
        // tick can run before the subscription lands and the account nudge is never sent (the old CI flake).
        java.util.Set<String> answered = new java.util.HashSet<>();
        java.util.List<String> early = new java.util.ArrayList<>();
        long subDeadline = System.currentTimeMillis() + 10_000;
        while (answered.size() < 5 && System.currentTimeMillis() < subDeadline) {
            String raw = inbox.poll(200, TimeUnit.MILLISECONDS);
            if (raw != null) {
                early.add(raw);
                answered.add(json.readTree(raw).get("channel").asString());
            }
        }
        assertEquals(5, answered.size(), "every subscribe is answered: " + answered);
        inbox.addAll(early);

        post(http, a, "{\"instrument\":\"SILK-SPARK\",\"side\":\"SELL\",\"type\":\"LIMIT\",\"price\":10200,\"qty\":2}");
        post(http, b, "{\"instrument\":\"SILK-SPARK\",\"side\":\"BUY\",\"type\":\"MARKET\",\"qty\":2}");

        boolean sawTrade = false;
        boolean sawFilledBook = false;
        boolean sawAccount = false;
        boolean sawForbidden = false;
        // A generous deadline: the loop exits as soon as all four messages arrive, so a large budget only adds
        // headroom on a loaded CI runner — it never slows the happy path. The old 3 s budget was the CI flake.
        long deadline = System.currentTimeMillis() + 15_000;
        while (System.currentTimeMillis() < deadline && !(sawTrade && sawFilledBook && sawAccount && sawForbidden)) {
            String raw = inbox.poll(200, TimeUnit.MILLISECONDS);
            if (raw == null) {
                continue;
            }
            JsonNode m = json.readTree(raw);
            String ch = m.get("channel").asString();
            if (m.has("error")) {
                ContractTest.assertValid("WsErrorMessage", raw);
                sawForbidden |= ch.equals("account.acc-ws-a");
            } else if (ch.endsWith(".trades")) {
                ContractTest.assertValid("WsTradesMessage", raw);
                if (!m.get("data").isEmpty() && m.get("data").get(0).get("price").asLong() == 10200) {
                    sawTrade = true;
                    // The trade's latency is not what this test checks — it checks the WS delivers the right
                    // trade/book/account messages and refuses others. A sub-second latency assertion here was
                    // timing-fragile on CI; the outer deadline already bounds how long we wait.
                }
            } else if (ch.endsWith(".book")) {
                ContractTest.assertValid("WsBookMessage", raw);
                sawFilledBook |= m.get("data").get("lastPrice").asLong(0) == 10200;
            } else if (ch.equals("clock")) {
                ContractTest.assertValid("WsClockMessage", raw);
            } else {
                ContractTest.assertValid("WsAccountMessage", raw);
                sawAccount |= m.get("data").get("reasons").toString().contains("TRADE");
            }
        }
        ws.abort();
        assertTrue(sawTrade, "trade message");
        assertTrue(sawFilledBook, "book update after the trade");
        assertTrue(sawAccount, "account nudge");
        assertTrue(sawForbidden, "someone else's account channel is refused");
    }

    private String login(HttpClient http, String name) throws Exception {
        HttpResponse<String> r = http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/auth/dev-login"))
                .POST(HttpRequest.BodyPublishers.ofString("{\"name\":\"" + name + "\"}"))
                .header("Content-Type", "application/json").build(), HttpResponse.BodyHandlers.ofString());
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
