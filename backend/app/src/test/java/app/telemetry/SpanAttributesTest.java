package app.telemetry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import engine.Command;
import engine.Order;
import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.common.Attributes;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** ADR-0043: span attributes are an allow-list — accounts, names, keys and notes never get in. */
class SpanAttributesTest {

    private static final String ACCOUNT = "acc-patricia-quill";

    @Test
    void aCommandsPersonalFieldsNeverBecomeAttributes() {
        List<Command> commands = List.of(
                new Command.OpenAccount(ACCOUNT, "Patricia Quill"),
                new Command.Deposit(ACCOUNT, "SPARK", 100),
                new Command.PlaceOrder(ACCOUNT, "SILK-SPARK", Order.Side.BUY, Order.Type.LIMIT, 100, 1, "idem-secret"),
                new Command.CancelOrder(ACCOUNT, 7),
                new Command.AnnotateOrder(ACCOUNT, 7, "my private reason", "TREND", "CALM", 0));
        for (Command c : commands) {
            String all = SpanAttributes.of(c).toString();
            for (String secret : List.of(ACCOUNT, "Patricia", "idem-secret", "private reason")) {
                assertFalse(all.contains(secret), () -> c.getClass().getSimpleName() + " leaks " + secret + ": " + all);
            }
        }
        Attributes place = SpanAttributes.of(commands.get(2));
        assertEquals("SILK-SPARK", place.get(AttributeKey.stringKey("exchange.instrument")));
        assertEquals("BUY", place.get(AttributeKey.stringKey("exchange.side")));
        assertEquals("PlaceOrder", place.get(AttributeKey.stringKey("exchange.command")));
    }

    @Test
    void unknownKeysFromTheCoreAreDropped() {
        Attributes a = SpanAttributes.allowed(Map.of("exchange.instrument", "SILK-SPARK", "account", ACCOUNT,
                "user.name", "Patricia"));
        assertEquals(1, a.size());
        assertEquals("SILK-SPARK", a.get(AttributeKey.stringKey("exchange.instrument")));
    }
}
