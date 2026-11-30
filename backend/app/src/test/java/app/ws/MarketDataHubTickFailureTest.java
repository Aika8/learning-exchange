package app.ws;

import static org.junit.jupiter.api.Assertions.assertTrue;

import app.web.DevAuth;
import application.TradingService;
import engine.Event;
import engine.Instrument;
import engine.Order;
import java.lang.reflect.Proxy;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.SessionLimitExceededException;
import tools.jackson.databind.json.JsonMapper;

/** Intent 02, invariant 2: a failing book snapshot or one broken client does not drop the tick's trades. */
class MarketDataHubTickFailureTest {

    private static final String INSTRUMENT = "AAA-KZT";
    private static final String OWNER = "acc-aika";

    @Test
    void tradeAndNudgeReachTheHealthyClientWhenBookAndAnotherClientFail() throws Exception {
        TradingService core = (TradingService) Proxy.newProxyInstance(
                TradingService.class.getClassLoader(), new Class<?>[] {TradingService.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "instruments" -> List.of(new Instrument(INSTRUMENT, "AAA", "KZT", 0));
                    case "trades" -> List.of();
                    case "book" -> throw new IllegalStateException("book snapshot broken");
                    case "clock" -> new TradingService.ClockState(0, false, 1);
                    case "account" -> Optional.of(new TradingService.Account((String) args[0], "aika"));
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    case "toString" -> "fake core";
                    default -> null;
                });
        MarketDataHub hub = new MarketDataHub(core, new DevAuth(core), JsonMapper.builder().build());
        hub.stop();

        AtomicBoolean broken = new AtomicBoolean(false);
        List<String> brokenGot = new CopyOnWriteArrayList<>();
        List<String> healthyGot = new CopyOnWriteArrayList<>();
        WebSocketSession brokenSession = session("s-broken", broken, brokenGot);
        WebSocketSession healthySession = session("s-healthy", new AtomicBoolean(false), healthyGot);

        for (WebSocketSession s : List.of(brokenSession, healthySession)) {
            hub.afterConnectionEstablished(s);
            for (String channel : List.of("market." + INSTRUMENT + ".book", "market." + INSTRUMENT + ".trades",
                    "account." + OWNER)) {
                hub.handleTextMessage(s, new TextMessage("{\"op\":\"subscribe\",\"channel\":\"" + channel + "\"}"));
            }
        }
        broken.set(true);
        healthyGot.clear();

        hub.onEvents(List.of(new Event.TradeExecuted(1_000, 77, INSTRUMENT, 1, 2, OWNER, "acc-bot",
                500_00, 3, Order.Side.BUY, 0, 0, 500_00)));
        hub.tick();

        assertTrue(healthyGot.stream().anyMatch(p -> p.contains("\"market." + INSTRUMENT + ".trades\"")
                        && p.contains("\"tradeId\":77")),
                "the healthy client gets the trade; got " + healthyGot);
        assertTrue(healthyGot.stream().anyMatch(p -> p.contains("\"account." + OWNER + "\"")
                        && p.contains("TRADE")),
                "the owner gets the account nudge; got " + healthyGot);
    }

    private static WebSocketSession session(String id, AtomicBoolean broken, List<String> got) {
        Map<String, Object> attributes = new java.util.HashMap<>();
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
                        if (broken.get()) {
                            throw new SessionLimitExceededException("buffer full", CloseStatus.SESSION_NOT_RELIABLE);
                        }
                        got.add(String.valueOf(((WebSocketMessage<?>) args[0]).getPayload()));
                        yield null;
                    }
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    case "toString" -> "fake session " + id;
                    default -> null;
                });
    }
}
