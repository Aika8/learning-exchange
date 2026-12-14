package engine.model.exchange;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import engine.Event;
import engine.Exchange;
import engine.Instrument;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

/**
 * What the ledger holds as reserved must be exactly what open orders still hold, after every command — also through
 * halts, coupons, redemptions (which cancel orders), dividends and fund fees, which the M2a flow never runs. Every
 * account the ledger knows (sub-accounts and the exchange's own included) and every asset of every instrument is
 * checked; balances never go negative, and an account without open orders has nothing reserved.
 */
class ReservationPropertyTest {

    private static final int SEEDS = 100;
    private static final int STEPS = 300;

    /** Base and quote of every instrument. */
    private static final Set<String> ASSETS = new TreeSet<>();

    static {
        for (Instrument i : Instrument.ALL) {
            ASSETS.add(i.base());
            ASSETS.add(i.quote());
        }
    }

    @Test
    void reservedEqualsWhatOpenOrdersHoldAfterEveryStep() {
        Set<Class<? extends Event>> seen = new HashSet<>();
        int[] checks = {0};
        for (long seed = 1; seed <= SEEDS; seed++) {
            long s = seed;
            FlowGen.Flow flow = FlowGen.run(seed, STEPS, false, new FlowGen.Hook() {
                @Override
                public void after(Exchange ex, FlowGen.Step step) {
                    checks[0] += check(ex, s, step);
                }
            });
            flow.journal().forEach(e -> seen.add(e.getClass()));
        }

        assertTrue(checks[0] > 0, "something was checked");
        for (Class<? extends Event> kind : List.of(Event.TradingStatusChanged.class, Event.PayoutPaid.class,
                Event.OrderCancelled.class)) {
            assertTrue(seen.contains(kind), "flows cover " + kind.getSimpleName() + ", saw " + seen);
        }
    }

    private static int check(Exchange ex, long seed, FlowGen.Step step) {
        int n = 0;
        for (String account : ex.ledger().accountIds()) {
            boolean noOpenOrders = ex.ordersOf(account, true, 1).isEmpty();
            for (String asset : ASSETS) {
                String where = "seed " + seed + ", step " + step.index() + " (" + step.command() + "), " + account
                        + " " + asset;
                long reserved = ex.ledger().reserved(account, asset);
                long available = ex.ledger().available(account, asset);
                assertEquals(ex.reservedByOpenOrders(account, asset), reserved, "reserved vs open orders: " + where);
                assertTrue(available >= 0, "available " + available + " < 0: " + where);
                assertTrue(reserved >= 0, "reserved " + reserved + " < 0: " + where);
                if (noOpenOrders) {
                    assertEquals(0, reserved, "reserved without open orders: " + where);
                }
                n++;
            }
        }
        return n;
    }
}
