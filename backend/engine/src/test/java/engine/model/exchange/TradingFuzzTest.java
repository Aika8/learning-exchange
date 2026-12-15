package engine.model.exchange;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import engine.Accounts;
import engine.Command;
import engine.Conditional;
import engine.Exchange;
import engine.Instrument;
import engine.Ledger;
import engine.Order;
import engine.Outcome;
import engine.Rejection;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * LE-127. The engine is the last line: a journal or a REPL can send it anything. Each generated trading command
 * breaks exactly one rule of an otherwise valid command (a null required field, a qty or price ≤ 0 or
 * {@code Long.MIN_VALUE}, an unknown account/instrument/id, a sub-account as the actor, another owner's id), and
 * must be refused with a {@link Rejection}: no exception, no event, no order id, the fingerprint unchanged.
 */
class TradingFuzzTest {

    private static final String FX = "AMBER-SPARK";
    private static final int COMMANDS = 2_000;
    private static final long[] BAD_NUMBERS = {0, -1, -50_000, Long.MIN_VALUE};
    private static final long[] UNKNOWN_IDS = {999_999, 0, -1, Long.MIN_VALUE, Long.MAX_VALUE};

    /** Two funded accounts, resting orders on both sides, one open position and one stop of alice. */
    private static final class World {
        final Exchange ex = new Exchange(Instrument.ALL);
        long ts;
        final long bobAsk;
        final long aliceBid;
        final long alicePosition;
        final long aliceStop;
        final String aliceSub;

        World() {
            ok(new Command.Deposit(Ledger.BANK_ACCOUNT, "SPARK", 1_000_000_000));
            ok(new Command.Deposit(Ledger.BANK_ACCOUNT, "AMBER", 1_000_000));
            for (String a : List.of("alice", "bob")) {
                ok(new Command.OpenAccount(a, a));
                ok(new Command.Deposit(a, "SPARK", 100_000_000));
                ok(new Command.Deposit(a, "AMBER", 10_000));
            }
            bobAsk = ok(new Command.PlaceOrder("bob", FX, Order.Side.SELL, Order.Type.LIMIT, 50_000, 100, null)).orderId();
            aliceBid = ok(new Command.PlaceOrder("alice", FX, Order.Side.BUY, Order.Type.LIMIT, 49_000, 100, null)).orderId();
            alicePosition = ok(new Command.OpenMargin("alice", FX, Order.Side.BUY, 1, 2)).orderId();
            aliceStop = ok(new Command.PlaceConditional("alice", FX, Conditional.Kind.STOP_MARKET, Order.Side.SELL, 1,
                    40_000, 0, 0, 0, 0)).orderId();
            aliceSub = Accounts.marginAccount("alice", alicePosition);
            assertTrue(ex.hasAccount(aliceSub), "the position's sub-account exists: " + aliceSub);
        }

        Outcome ok(Command c) {
            Outcome o = ex.execute(c, ++ts);
            assertTrue(o.accepted(), c + " → " + o.rejection());
            return o;
        }
    }

    /** One valid command of a kind, and the ways to break exactly one of its rules. */
    private record Kind(String name, Command valid, List<Function<Random, Command>> breaks) {}

    private static List<Kind> kinds(World w) {
        List<Kind> kinds = new ArrayList<>();

        // alice buys 1 at 48 000: rests below the best ask, valid as it is
        Command.PlaceOrder po = new Command.PlaceOrder("alice", FX, Order.Side.BUY, Order.Type.LIMIT, 48_000, 1, null);
        kinds.add(new Kind("PlaceOrder", po, List.of(
                r -> new Command.PlaceOrder(badAccount(r, w), po.instrument(), po.side(), po.type(), po.price(), po.qty(), null),
                r -> new Command.PlaceOrder(po.account(), badInstrument(r), po.side(), po.type(), po.price(), po.qty(), null),
                r -> new Command.PlaceOrder(po.account(), po.instrument(), null, po.type(), po.price(), po.qty(), null),
                r -> new Command.PlaceOrder(po.account(), po.instrument(), po.side(), null, po.price(), po.qty(), null),
                r -> new Command.PlaceOrder(po.account(), po.instrument(), po.side(), po.type(), bad(r), po.qty(), null),
                r -> new Command.PlaceOrder(po.account(), po.instrument(), po.side(), po.type(), po.price(), bad(r), null),
                r -> new Command.PlaceOrder(po.account(), po.instrument(), po.side(), Order.Type.MARKET, 0, bad(r), null))));

        Command.CancelOrder co = new Command.CancelOrder("alice", w.aliceBid);
        kinds.add(new Kind("CancelOrder", co, List.of(
                r -> new Command.CancelOrder(badAccount(r, w), co.orderId()),
                r -> new Command.CancelOrder(co.account(), unknownId(r)),
                r -> new Command.CancelOrder(co.account(), w.bobAsk))));

        Command.PlaceConditional pc = new Command.PlaceConditional("alice", FX, Conditional.Kind.STOP_LIMIT,
                Order.Side.SELL, 1, 41_000, 40_500, 0, 0, 0);
        kinds.add(new Kind("PlaceConditional", pc, List.of(
                r -> new Command.PlaceConditional(badAccount(r, w), pc.instrument(), pc.kind(), pc.side(), pc.qty(),
                        pc.triggerPrice(), pc.limitPrice(), 0, 0, 0),
                r -> new Command.PlaceConditional(pc.account(), badInstrument(r), pc.kind(), pc.side(), pc.qty(),
                        pc.triggerPrice(), pc.limitPrice(), 0, 0, 0),
                r -> new Command.PlaceConditional(pc.account(), pc.instrument(), null, pc.side(), pc.qty(),
                        pc.triggerPrice(), pc.limitPrice(), 0, 0, 0),
                r -> new Command.PlaceConditional(pc.account(), pc.instrument(), pc.kind(), null, pc.qty(),
                        pc.triggerPrice(), pc.limitPrice(), 0, 0, 0),
                r -> new Command.PlaceConditional(pc.account(), pc.instrument(), pc.kind(), pc.side(), bad(r),
                        pc.triggerPrice(), pc.limitPrice(), 0, 0, 0),
                r -> new Command.PlaceConditional(pc.account(), pc.instrument(), pc.kind(), pc.side(), pc.qty(),
                        bad(r), pc.limitPrice(), 0, 0, 0),
                r -> new Command.PlaceConditional(pc.account(), pc.instrument(), pc.kind(), pc.side(), pc.qty(),
                        pc.triggerPrice(), bad(r), 0, 0, 0))));

        Command.CancelConditional cc = new Command.CancelConditional("alice", w.aliceStop);
        kinds.add(new Kind("CancelConditional", cc, List.of(
                r -> new Command.CancelConditional(badAccount(r, w), cc.conditionalId()),
                r -> new Command.CancelConditional(cc.account(), unknownId(r)),
                r -> new Command.CancelConditional("bob", cc.conditionalId()))));

        Command.OpenMargin om = new Command.OpenMargin("alice", FX, Order.Side.BUY, 1, 2);
        kinds.add(new Kind("OpenMargin", om, List.of(
                r -> new Command.OpenMargin(badAccount(r, w), om.instrument(), om.side(), om.qty(), om.leverage()),
                r -> new Command.OpenMargin(om.account(), badInstrument(r), om.side(), om.qty(), om.leverage()),
                r -> new Command.OpenMargin(om.account(), om.instrument(), null, om.qty(), om.leverage()),
                r -> new Command.OpenMargin(om.account(), om.instrument(), om.side(), bad(r), om.leverage()))));

        Command.CloseMargin cm = new Command.CloseMargin("alice", w.alicePosition);
        kinds.add(new Kind("CloseMargin", cm, List.of(
                r -> new Command.CloseMargin(badAccount(r, w), cm.positionId()),
                r -> new Command.CloseMargin(cm.account(), unknownId(r)),
                r -> new Command.CloseMargin("bob", cm.positionId()))));

        Command.AnnotateOrder ao = new Command.AnnotateOrder("alice", w.aliceBid, "why", "calm", "ok", 100);
        kinds.add(new Kind("AnnotateOrder", ao, List.of(
                r -> new Command.AnnotateOrder(badAccount(r, w), ao.orderId(), ao.why(), ao.marketState(), ao.mood(), ao.plannedRisk()),
                r -> new Command.AnnotateOrder(ao.account(), unknownId(r), ao.why(), ao.marketState(), ao.mood(), ao.plannedRisk()),
                r -> new Command.AnnotateOrder(ao.account(), w.bobAsk, ao.why(), ao.marketState(), ao.mood(), ao.plannedRisk()))));
        return kinds;
    }

    private static long bad(Random r) {
        return BAD_NUMBERS[r.nextInt(BAD_NUMBERS.length)];
    }

    private static long unknownId(Random r) {
        return UNKNOWN_IDS[r.nextInt(UNKNOWN_IDS.length)];
    }

    /** Null, unknown, or alice's own margin sub-account acting for itself. */
    private static String badAccount(Random r, World w) {
        return switch (r.nextInt(3)) {
            case 0 -> null;
            case 1 -> "nobody";
            default -> w.aliceSub;
        };
    }

    private static String badInstrument(Random r) {
        return r.nextBoolean() ? null : "NOPE-SPARK";
    }

    /** The fuzz would prove nothing if the unbroken commands were refused too. */
    @Test
    void theUnbrokenCommandsAreAccepted() {
        for (Kind k : kinds(new World())) {
            World fresh = new World();
            Outcome o = fresh.ex.execute(k.valid(), ++fresh.ts);
            assertTrue(o.accepted(), k.name() + " " + k.valid() + " → " + o.rejection());
        }
    }

    @Test
    void malformedCommandsAreRefusedWithoutATrace() {
        World w = new World();
        List<Kind> kinds = kinds(w);
        Random r = new Random(127);
        Map<Rejection, Integer> seen = new EnumMap<>(Rejection.class);
        for (int n = 0; n < COMMANDS; n++) {
            Kind k = kinds.get(r.nextInt(kinds.size()));
            Command c = k.breaks().get(r.nextInt(k.breaks().size())).apply(r);
            String before = w.ex.fingerprint();
            long ts = ++w.ts;
            Outcome o = assertDoesNotThrow(() -> w.ex.execute(c, ts), "#" + n + " threw: " + c);
            String where = "#" + n + " " + c + " → " + o.rejection();
            assertFalse(o.accepted(), "accepted: " + where + ", events " + o.events());
            assertNotNull(o.rejection(), where);
            assertTrue(o.events().isEmpty(), "journalled on refusal: " + where);
            assertEquals(0, o.orderId(), "order id on refusal: " + where);
            assertEquals(before, w.ex.fingerprint(), "state changed on refusal: " + where);
            seen.merge(o.rejection(), 1, Integer::sum);
        }
        System.out.println("TradingFuzzTest rejections over " + COMMANDS + " commands: " + seen);
    }

    /** The finding that started LE-127: a null type went to the book as a market order and stayed "open". */
    @Test
    void anOrderWithoutATypeIsInvalid() {
        World w = new World();
        Outcome o = w.ex.execute(new Command.PlaceOrder("alice", FX, Order.Side.BUY, null, 48_000, 1, null), ++w.ts);
        assertEquals(Rejection.INVALID_ORDER, o.rejection());
    }
}
