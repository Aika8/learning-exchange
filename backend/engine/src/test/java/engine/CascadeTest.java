package engine;

import static engine.Order.Side.BUY;
import static engine.Order.Side.SELL;
import static engine.Order.Type.LIMIT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * One command, a cascade across both mechanisms (ADR-0008, DECISIONS.md M2a): a trade fires A's sell stop, A's
 * sale stops out B's long, B's closing sale fires C's sell stop. Trade prices are drained after the command,
 * conditionals by id and then positions, and everything settles inside that one command.
 * AMBER-SPARK: price 50 000 = 500.00 SPARK per AMBER.
 */
class CascadeTest {

    private static final String FX = "AMBER-SPARK";
    private final List<Event> journal = new ArrayList<>();
    private Exchange ex;
    private long ts;

    @BeforeEach
    void setUp() {
        ex = new Exchange(Instrument.ALL);
        run(new Command.Deposit(Ledger.BANK_ACCOUNT, "SPARK", 1_000_000_000));
        run(new Command.Deposit(Ledger.BANK_ACCOUNT, "AMBER", 1_000_000));
        for (String a : List.of("a", "b", "c", "maker", "taker")) {
            run(new Command.OpenAccount(a, a));
            run(new Command.Deposit(a, "SPARK", 100_000_000));
            run(new Command.Deposit(a, "AMBER", 10_000));
        }
    }

    @Test
    void stopThenStopOutThenStopSettleInsideOneCommand() {
        place("maker", SELL, 50_000, 100);
        long b = run(new Command.OpenMargin("b", FX, BUY, 100, 4)).orderId(); // last price 500.00
        long bStopOut = ex.position(b).orElseThrow().stopOutPrice();
        assertEquals(43_762L, bStopOut, "precondition: B is stopped out at or below 437.62");
        String bSub = Accounts.marginAccount("b", b);

        long a = stop("a", 46_000);
        long c = stop("c", 43_500);
        place("taker", BUY, 44_000, 1);   // A's sale: 440.00 is above B's stop-out ...
        place("taker", BUY, 43_700, 4);   // ... 437.00 is below it, and above C's trigger
        place("taker", BUY, 43_000, 100); // B's closing sale at 430.00 fires C
        place("taker", BUY, 42_000, 5);   // C's sale
        place("maker", SELL, 46_000, 1);

        long commandTs = ts + 1;
        Outcome o = run(new Command.PlaceOrder("taker", FX, BUY, LIMIT, 46_000, 1, null)); // trades at 460.00
        List<Event> events = o.events();

        long aOrder = ex.conditional(a).orElseThrow().orderId();
        long cOrder = ex.conditional(c).orElseThrow().orderId();
        List<String> expected = List.of(
                "accepted taker", "trade 46000",
                "triggered a", "accepted a", "trade 44000 a", "trade 43700 a",
                "stop-out b", "accepted " + bSub, "trade 43000 " + bSub, "closed b",
                "triggered c", "accepted c", "trade 42000 c");
        List<String> actual = events.stream().map(e -> label(e, aOrder, cOrder)).toList();
        assertEquals(expected, actual);

        for (int k = 0; k < events.size(); k++) {
            if (events.get(k) instanceof Event.ConditionalTriggered t) {
                Event next = events.get(k + 1);
                assertInstanceOf(Event.OrderAccepted.class, next, "the trigger comes directly before its order");
                assertEquals(t.orderId(), ((Event.OrderAccepted) next).orderId());
            }
        }
        assertTrue(events.stream().allMatch(e -> e.ts() == commandTs), "every event carries the command's ts");

        assertEquals(ConditionalView.State.FILLED, ex.conditional(a).orElseThrow().state());
        assertEquals(ConditionalView.State.FILLED, ex.conditional(c).orElseThrow().state());
        MarginView pb = ex.position(b).orElseThrow();
        assertEquals(MarginView.Status.CLOSED, pb.status());
        assertEquals("STOP_OUT", pb.closeReason());

        assertEquals(ex.fingerprint(), Exchange.replay(Instrument.ALL, journal).fingerprint());
    }

    private static String label(Event e, long aOrder, long cOrder) {
        return switch (e) {
            case Event.OrderAccepted x -> "accepted " + x.account();
            case Event.TradeExecuted x -> "trade " + x.price()
                    + (x.sellOrderId() == aOrder ? " a" : x.sellOrderId() == cOrder ? " c"
                    : x.seller().equals("maker") ? "" : " " + x.seller());
            case Event.ConditionalTriggered x -> "triggered " + x.account();
            case Event.MarginStopOut x -> "stop-out " + x.account();
            case Event.MarginPositionClosed x -> "closed " + x.account();
            default -> e.getClass().getSimpleName();
        };
    }

    private long stop(String account, long trigger) {
        return run(new Command.PlaceConditional(account, FX, Conditional.Kind.STOP_MARKET, SELL, 5,
                trigger, 0, 0, 0, 0)).orderId();
    }

    private Outcome place(String account, Order.Side side, long price, long qty) {
        return run(new Command.PlaceOrder(account, FX, side, LIMIT, price, qty, null));
    }

    private Outcome run(Command command) {
        Outcome o = ex.execute(command, ++ts);
        assertTrue(o.accepted(), command + " → " + o.rejection());
        journal.addAll(o.events());
        return o;
    }
}
