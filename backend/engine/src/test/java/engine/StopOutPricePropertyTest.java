package engine;

import static engine.Order.Side.BUY;
import static engine.Order.Side.SELL;
import static engine.Order.Type.LIMIT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.jqwik.api.Assume;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;

/**
 * The stop-out price a player plans with ({@code MarginView.stopOutPrice}) is exact: one tick on the safe side the
 * position stays open, and a trade at that price stops it out in the same command (intent 02, invariant 6).
 */
class StopOutPricePropertyTest {

    private static final String FX = Instrument.AMBER_SPARK.id();

    private Exchange ex;
    private long ts;

    @Property(tries = 300)
    void stopOutPriceIsTheFirstPriceThatStopsOut(@ForAll Order.Side side,
                                                @ForAll @IntRange(min = 1, max = 200) int qty,
                                                @ForAll @IntRange(min = 1, max = 4) int leverage,
                                                @ForAll @LongRange(min = 1_000, max = 100_000) long entry) {
        ex = new Exchange(Instrument.ALL);
        ts = 0;
        run(new Command.Deposit(Ledger.BANK_ACCOUNT, "SPARK", 1_000_000_000_000L));
        run(new Command.Deposit(Ledger.BANK_ACCOUNT, "AMBER", 1_000_000));
        for (String a : List.of("aika", "maker", "seller", "buyer", "liquidity")) {
            run(new Command.OpenAccount(a, a));
            run(new Command.Deposit(a, "SPARK", 1_000_000_000_000L));
            run(new Command.Deposit(a, "AMBER", 1_000_000));
        }

        place("maker", side == BUY ? SELL : BUY, entry, qty);
        long id = run(new Command.OpenMargin("aika", FX, side, qty, leverage)).orderId();
        MarginView opened = ex.position(id).orElseThrow();
        assertEquals(MarginView.Status.OPEN, opened.status());
        Long stop = opened.stopOutPrice();
        Assume.that(stop != null && stop > 2);
        long s = stop;

        // Liquidity for the closing order, two ticks beyond the stop so the probe trades never touch it.
        if (side == BUY) {
            place("liquidity", BUY, s - 2, qty);
        } else {
            place("liquidity", SELL, s + 2, 2L * qty);
        }

        long safe = side == BUY ? s + 1 : s - 1;
        Outcome calm = trade(safe);
        assertTrue(calm.events().stream().noneMatch(e -> e instanceof Event.MarginStopOut), "no stop-out at " + safe);
        assertEquals(MarginView.Status.OPEN, ex.position(id).orElseThrow().status(), "open at " + safe + ", stop " + s);

        Outcome hit = trade(s);
        assertTrue(hit.events().stream().anyMatch(e -> e instanceof Event.MarginStopOut m && m.positionId() == id),
                "stop-out at " + s);
        assertNotEquals(MarginView.Status.OPEN, ex.position(id).orElseThrow().status());
    }

    /** One unit between two accounts that are neither the position's owner nor the closing liquidity. */
    private Outcome trade(long price) {
        place("seller", SELL, price, 1);
        Outcome o = place("buyer", BUY, price, 1);
        assertTrue(o.events().stream().anyMatch(e -> e instanceof Event.TradeExecuted t
                && t.buyer().equals("buyer") && t.seller().equals("seller") && t.price() == price),
                "a trade at " + price);
        return o;
    }

    private Outcome place(String account, Order.Side side, long price, long qty) {
        return run(new Command.PlaceOrder(account, FX, side, LIMIT, price, qty, null));
    }

    private Outcome run(Command c) {
        Outcome o = ex.execute(c, ++ts);
        assertTrue(o.accepted(), c + " → " + o.rejection());
        return o;
    }
}
