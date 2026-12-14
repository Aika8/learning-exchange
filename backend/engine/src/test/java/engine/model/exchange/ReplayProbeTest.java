package engine.model.exchange;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import engine.Command;
import engine.Exchange;
import engine.Instrument;
import engine.Outcome;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Invariant 4 of intent 02 covers the whole state, but {@link Exchange#fingerprint()} leaves out account names, last
 * prices and recent trades, idempotency keys, per-account order indexes and {@code reservedByOpenOrders}. This test
 * compares a live exchange with its replay through public queries only, then probes the idempotency keys by sending
 * every keyed command again to both.
 */
class ReplayProbeTest {

    private static final int SEEDS = 60;
    private static final int STEPS = 300;
    private static final int MAX = Integer.MAX_VALUE;

    @Test
    void replayRebuildsWhatTheFingerprintDoesNotShow() {
        int keyedSeen = 0;
        for (long seed = 1; seed <= SEEDS; seed++) {
            FlowGen.Flow flow = FlowGen.run(seed, STEPS, false, null);
            Exchange live = flow.exchange();
            Exchange replayed = Exchange.replay(Instrument.ALL, flow.journal());
            assertEquals(probe(live), probe(replayed), "seed " + seed + ": probe after replay");

            List<Command> keyed = keyed(flow);
            keyedSeen += keyed.size();
            long ts = flow.commands().getLast().ts() + FlowGen.DAY;
            for (Command c : keyed) {
                ts += 1;
                Outcome a = live.execute(c, ts);
                Outcome b = replayed.execute(c, ts);
                assertEquals(a, b, "seed " + seed + ": resent " + c);
            }
            assertEquals(probe(live), probe(replayed), "seed " + seed + ": probe after resending keyed commands");
        }
        assertTrue(keyedSeen > 0, "the flows carried no idempotency keys, nothing was probed");
    }

    /** Every command of the flow with a non-blank idempotency key, in flow order. */
    private static List<Command> keyed(FlowGen.Flow flow) {
        List<Command> out = new ArrayList<>();
        for (FlowGen.Timed t : flow.commands()) {
            String key = switch (t.command()) {
                case Command.PlaceOrder c -> c.idempotencyKey();
                case Command.PlaceConditional c -> c.idempotencyKey();
                case Command.OpenMargin c -> c.idempotencyKey();
                case Command.OpenSavings c -> c.idempotencyKey();
                default -> null;
            };
            if (key != null && !key.isBlank()) {
                out.add(t.command());
            }
        }
        return out;
    }

    /** One string from public queries only: the state a client can see, account by account and market by market. */
    static String probe(Exchange ex) {
        StringBuilder sb = new StringBuilder();
        for (String a : ex.ledger().accountIds()) {
            sb.append("account ").append(a).append(" name=").append(ex.accountName(a)).append('\n');
            sb.append("  orders ").append(ex.ordersOf(a, false, MAX)).append('\n');
            sb.append("  open ").append(ex.ordersOf(a, true, MAX)).append('\n');
            sb.append("  conditionals ").append(ex.conditionalsOf(a, MAX)).append('\n');
            sb.append("  positions ").append(ex.positionsOf(a, MAX)).append('\n');
            sb.append("  savings ").append(ex.savingsOf(a)).append('\n');
            sb.append("  reserved");
            for (String asset : FlowGen.ASSETS) {
                sb.append(' ').append(asset).append('=').append(ex.reservedByOpenOrders(a, asset));
            }
            sb.append('\n');
        }
        for (Instrument i : Instrument.ALL) {
            String id = i.id();
            sb.append("instrument ").append(id)
                    .append(" last=").append(ex.lastPrice(id))
                    .append(" open=").append(ex.isOpen(id))
                    .append(" defaulted=").append(ex.isDefaulted(id)).append('\n');
            sb.append("  trades ").append(ex.recentTrades(id, 500)).append('\n');
            sb.append("  bids ").append(ex.bids(id, MAX)).append('\n');
            sb.append("  asks ").append(ex.asks(id, MAX)).append('\n');
        }
        sb.append("pendingDividends ").append(ex.pendingDividends()).append('\n');
        return sb.toString();
    }
}
