package app.ws;

import static org.junit.jupiter.api.Assertions.assertEquals;

import app.web.DevAuth;
import application.TradingService;
import engine.Event;
import engine.Instrument;
import engine.Order;
import java.lang.reflect.Proxy;
import java.net.URI;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketMessage;
import org.springframework.web.socket.WebSocketSession;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * A trade reaches a client once. The subscribe snapshot reads the trades the market already has, while their events
 * may still wait in the hub's inbox for the next tick: that tick must not send them again (the apps' trade tapes
 * showed each such trade twice, with a duplicate React key).
 */
class MarketDataHubTradesOnceTest {

    private static final String INSTRUMENT = "AAA-KZT";
    private static final String CHANNEL = "market." + INSTRUMENT + ".trades";
    private static final String OWNER = "acc-aika";
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final List<Event.TradeExecuted> executed = new ArrayList<>();
    private final List<String> sent = new CopyOnWriteArrayList<>();

    @Test
    void aTradeInTheSnapshotIsNotSentAgainByTheNextTick() throws Exception {
        MarketDataHub hub = hub();
        WebSocketSession session = session("s1");
        hub.afterConnectionEstablished(session);

        Event.TradeExecuted t77 = trade(77);
        executed.add(t77);          // the market has it ...
        hub.onEvents(List.of(t77)); // ... and its event waits in the inbox
        subscribe(hub, session);
        hub.tick();

        executed.add(trade(78));
        hub.onEvents(List.of(trade(78)));
        hub.tick();

        assertEquals(List.of(List.of(77L), List.of(78L)), tradeIdsPerMessage());
    }

    @Test
    void afterUnsubscribeAndSubscribeAgainTheSnapshotStartsAfresh() throws Exception {
        MarketDataHub hub = hub();
        WebSocketSession session = session("s2");
        hub.afterConnectionEstablished(session);
        executed.add(trade(5));
        subscribe(hub, session);
        hub.handleTextMessage(session, new TextMessage("{\"op\":\"unsubscribe\",\"channel\":\"" + CHANNEL + "\"}"));
        subscribe(hub, session);
        hub.onEvents(List.of(trade(6)));
        hub.tick();

        assertEquals(List.of(List.of(5L), List.of(5L), List.of(6L)), tradeIdsPerMessage());
    }

    private List<List<Long>> tradeIdsPerMessage() {
        List<List<Long>> out = new ArrayList<>();
        for (String text : sent) {
            JsonNode msg = JSON.readTree(text);
            if (msg.path("channel").asString("").equals(CHANNEL)) {
                List<Long> ids = new ArrayList<>();
                msg.path("data").forEach(t -> ids.add(t.path("tradeId").asLong()));
                out.add(ids);
            }
        }
        return out;
    }

    private static void subscribe(MarketDataHub hub, WebSocketSession session) throws Exception {
        hub.handleTextMessage(session, new TextMessage("{\"op\":\"subscribe\",\"channel\":\"" + CHANNEL + "\"}"));
    }

    private static Event.TradeExecuted trade(long id) {
        return new Event.TradeExecuted(1_000 + id, id, INSTRUMENT, 1, 2, OWNER, "acc-bot", 500_00, 3, Order.Side.BUY, 0, 0, 500_00);
    }

    private MarketDataHub hub() {
        TradingService core = (TradingService) Proxy.newProxyInstance(
                TradingService.class.getClassLoader(), new Class<?>[] {TradingService.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "instruments" -> List.of(new Instrument(INSTRUMENT, "AAA", "KZT", 0));
                    case "trades" -> List.copyOf(executed).reversed(); // newest first, like the real market
                    case "clock" -> new TradingService.ClockState(0, false, 1);
                    case "account" -> Optional.of(new TradingService.Account((String) args[0], "aika"));
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    case "toString" -> "fake core";
                    default -> null;
                });
        MarketDataHub hub = new MarketDataHub(core, new DevAuth(core), JSON);
        hub.stop();
        return hub;
    }

    private WebSocketSession session(String id) {
        Map<String, Object> attributes = new HashMap<>();
        URI uri = URI.create("ws://localhost/ws?token=" + DevAuth.tokenFor(OWNER));
        return (WebSocketSession) Proxy.newProxyInstance(
                WebSocketSession.class.getClassLoader(), new Class<?>[] {WebSocketSession.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getId" -> id;
                    case "getUri" -> uri;
                    case "isOpen" -> true;
                    case "getAttributes" -> attributes;
                    case "getTextMessageSizeLimit", "getBinaryMessageSizeLimit" -> 1 << 20;
                    case "sendMessage" -> {
                        sent.add(((WebSocketMessage<?>) args[0]).getPayload().toString());
                        yield null;
                    }
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    case "toString" -> "fake session " + id;
                    default -> null;
                });
    }
}
