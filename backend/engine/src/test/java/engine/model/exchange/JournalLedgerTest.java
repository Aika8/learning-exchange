package engine.model.exchange;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import engine.Accounts;
import engine.Balance;
import engine.Event;
import engine.Exchange;
import engine.Ledger;
import java.util.HashSet;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

/**
 * Intent 02, invariant 1: balances change only by journalled events. After every step of every seeded flow, each
 * account's total (available + reserved) of each asset must equal what {@link JournalLedger} explains from the
 * journal alone, and every closed margin sub-account must be empty.
 */
class JournalLedgerTest {

    private static final int SEEDS = 100;
    private static final int STEPS = 300;

    @Test
    void everyBalanceIsExplainedByTheJournal() {
        int closedMargins = 0;
        int payouts = 0;
        int dividends = 0;
        for (long seed = 1; seed <= SEEDS; seed++) {
            long s = seed;
            JournalLedger journal = new JournalLedger();
            Set<String> closed = new HashSet<>();
            int[] counts = new int[3];
            FlowGen.run(seed, STEPS, false, new FlowGen.Hook() {
                @Override
                public void after(Exchange ex, FlowGen.Step step) {
                    for (Event e : step.outcome().events()) {
                        journal.apply(e);
                        switch (e) {
                            case Event.MarginPositionClosed c -> {
                                closed.add(Accounts.marginAccount(c.account(), c.positionId()));
                                counts[0]++;
                            }
                            case Event.PayoutPaid ignored -> counts[1]++;
                            case Event.DividendPaid ignored -> counts[2]++;
                            default -> { }
                        }
                    }
                    compare(ex.ledger(), journal, closed, "seed " + s + " step " + step.index() + " (" + step.command() + ")");
                }
            });
            closedMargins += counts[0];
            payouts += counts[1];
            dividends += counts[2];
        }
        assertTrue(closedMargins > 0 && payouts > 0 && dividends > 0,
                "flows too thin: closed margins " + closedMargins + ", payouts " + payouts + ", dividends " + dividends);
    }

    private static void compare(Ledger real, JournalLedger journal, Set<String> closed, String where) {
        Set<String> accounts = new TreeSet<>(real.accountIds());
        accounts.addAll(journal.accounts());
        for (String account : accounts) {
            Set<String> assets = new TreeSet<>(journal.assets(account));
            for (Balance b : real.balances(account)) {
                assets.add(b.asset());
            }
            for (String asset : assets) {
                long actual = real.available(account, asset) + real.reserved(account, asset);
                assertEquals(journal.total(account, asset), actual, where + ": " + account + " " + asset);
                if (closed.contains(account)) {
                    assertEquals(0, actual, where + ": closed margin sub-account " + account + " holds " + asset);
                }
            }
        }
    }
}
