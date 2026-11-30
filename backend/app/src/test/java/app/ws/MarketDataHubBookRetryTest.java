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
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketMessage;
import org.springframework.web.socket.WebSocketSession;
import tools.jackson.databind.json.JsonMapper;

/** The throttle's promise: a book snapshot that failed once is retried on a later tick, not lost until the next change. */
class MarketDataHubBookRetryTest {

    private static final String INSTRUMENT = "AAA-KZT";
    private static final String OWNER = "acc-aika";
    private static final String BOOK = "market." + INSTRUMENT + ".book";

    @Test
    void aBookSnapshotThatFailedOnceReachesTheSubscriberOnALaterTick() throws Exception {
        AtomicBoolean failNextBook = new AtomicBoolean(false);
        TradingService core = (TradingService) Proxy.newProxyInstance(
                TradingService.class.getClassLoader(), new Class<?>[] {TradingService.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "instruments" -> List.of(new Instrument(INSTRUMENT, "AAA", "KZT", 0));
                    case "trades" -> List.of();
                    case "book" -> {
                        if (failNextBook.getAndSet(false)) {
                            throw new IllegalStateException("book snapshot broken once");
                        }
                        yield new TradingService.BookSnapshot(INSTRUMENT, List.of(), List.of(), 500_00L, 1_000);
                    }
                    case "clock" -> new TradingService.ClockState(0, false, 1);
                    case "account" -> Optional.of(new TradingService.Account((String) args[0], "aika"));
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    case "toString" -> "fake core";
                    default -> null;
                });
        MarketDataHub hub = new MarketDataHub(core, new DevAuth(core), JsonMapper.builder().build());
        hub.stop();

        List<String> got = new CopyOnWriteArrayList<>();
        WebSocketSession session = session(got);
        hub.afterConnectionEstablished(session);
        hub.handleTextMessage(session, new TextMessage("{\"op\":\"subscribe\",\"channel\":\"" + BOOK + "\"}"));
        got.clear();

        failNextBook.set(true);
        hub.onEvents(List.of(new Event.TradeExecuted(1_000, 77, INSTRUMENT, 1, 2, OWNER, "acc-bot",
                500_00, 3, Order.Side.BUY, 0, 0, 500_00)));
        hub.tick();
        assertTrue(got.stream().noneMatch(p -> p.contains("\"" + BOOK + "\"")),
                "the first tick's snapshot failed, nothing went out; got " + got);

        Thread.sleep(MarketDataHub.BOOK_MIN_MILLIS + 50);
        hub.tick();

        assertTrue(got.stream().anyMatch(p -> p.contains("\"" + BOOK + "\"")),
                "the book snapshot is retried on the next allowed tick; got " + got);
    }

    private static WebSocketSession session(List<String> got) {
        Map<String, Object> attributes = new java.util.HashMap<>();
        URI uri = URI.create("ws://localhost/ws?token=" + DevAuth.tokenFor(OWNER));
        return (WebSocketSession) Proxy.newProxyInstance(
                WebSocketSession.class.getClassLoader(), new Class<?>[] {WebSocketSession.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getId" -> "s-1";
                    case "getUri" -> uri;
                    case "isOpen" -> true;
                    case "getAttributes" -> attributes;
                    case "getTextMessageSizeLimit", "getBinaryMessageSizeLimit" -> 1 << 20;
                    case "sendMessage" -> {
                        got.add(String.valueOf(((WebSocketMessage<?>) args[0]).getPayload()));
                        yield null;
                    }
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    case "toString" -> "fake session";
                    default -> null;
                });
    }
}
