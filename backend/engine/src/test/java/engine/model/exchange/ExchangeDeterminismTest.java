package engine.model.exchange;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import engine.Exchange;
import engine.Instrument;
import engine.Ledger;
import engine.Outcome;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Intent 02, invariant 4: replay assumes the same commands give the same events. The exchange is run twice on the
 * same {@link FlowGen} commands and times; exchange B is queried through every public read method before every
 * command. Some reads tidy internal indexes ({@code ordersOf(…, true, …)} prunes closed orders), so a query must never
 * change what a later command does.
 */
class ExchangeDeterminismTest {

    private static final int SEEDS = 60;
    private static final int STEPS = 300;

    private static final List<String> ACCOUNTS;

    static {
        List<String> all = new ArrayList<>(FlowGen.PEOPLE);
        all.addAll(List.of(FlowGen.ISSUER_SILK, FlowGen.ISSUER_FORGE, FlowGen.ISSUER_HBND, FlowGen.ISSUER_GBND,
                FlowGen.FUND_CUSTODY, FlowGen.FUND_MANAGER, Ledger.BANK_ACCOUNT, "nobody"));
        ACCOUNTS = List.copyOf(all);
    }

    @Test
    void sameCommandsGiveSameOutcomesAndQueriesChangeNothing() {
        int accepted = 0;
        int prunedQueries = 0;
        for (long seed = 1; seed <= SEEDS; seed++) {
            List<FlowGen.Timed> commands = FlowGen.run(seed, STEPS, false, null).commands();
            Exchange a = new Exchange(Instrument.ALL);
            Exchange b = new Exchange(Instrument.ALL);
            for (int i = 0; i < commands.size(); i++) {
                FlowGen.Timed t = commands.get(i);
                prunedQueries += queryEverything(b);
                Outcome oa = a.execute(t.command(), t.ts());
                Outcome ob = b.execute(t.command(), t.ts());
                assertEquals(oa, ob, "seed " + seed + ", step " + i + ", command " + t.command());
                if (oa.accepted()) {
                    accepted++;
                }
            }
            assertEquals(a.fingerprint(), b.fingerprint(), "final fingerprint, seed " + seed);
        }
        assertTrue(accepted > SEEDS * STEPS / 2, "too few accepted commands: " + accepted);
        assertTrue(prunedQueries > 0, "the property is vacuous: no query ever saw a closed order to prune");
    }

    /**
     * Calls every public read method for every account and instrument; returns 1 when the open-orders query returned
     * fewer orders than the full list holds open-or-closed (so the lazy pruning path was exercised).
     */
    private static int queryEverything(Exchange ex) {
        int pruned = 0;
        for (String account : ACCOUNTS) {
            ex.hasAccount(account);
            ex.accountName(account);
            int all = ex.ordersOf(account, false, Integer.MAX_VALUE).size();
            int open = ex.ordersOf(account, true, Integer.MAX_VALUE).size();
            if (open < all) {
                pruned = 1;
            }
            ex.ordersOf(account, true, 1);
            ex.ordersOf(account, false, 1);
            ex.conditionalsOf(account, Integer.MAX_VALUE);
            ex.positionsOf(account, Integer.MAX_VALUE);
            ex.savingsOf(account);
            for (String asset : FlowGen.ASSETS) {
                ex.reservedByOpenOrders(account, asset);
            }
        }
        for (Instrument instrument : Instrument.ALL) {
            String id = instrument.id();
            ex.bids(id, 10);
            ex.asks(id, 10);
            ex.lastPrice(id);
            ex.recentTrades(id, 50);
            ex.isOpen(id);
            ex.isDefaulted(id);
        }
        ex.pendingDividends();
        ex.fingerprint();
        return pruned;
    }
}
