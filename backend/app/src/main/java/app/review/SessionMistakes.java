package app.review;

import application.Journal;
import application.TradingService;
import application.review.TradingMistakes;
import engine.Event;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Finds the trading mistakes (field guide, table B) of one person in one period for {@code GET /session-review}
 * (LE-058). The rule lives in {@link TradingMistakes}; this only hands it the journal, the instruments and the length
 * of a bank day (also the B8/B10 "after a loss" window, LE-405, and the B3 plan window, AUTO-20261204-9). B3 comes
 * from {@link TradingMistakes#missingPlan}, merged into {@code find}'s list in time order (AUTO-20261205-3). The journal does not keep book snapshots, so B4 (wide spread) is never found here (DECISIONS.md).
 *
 * <p>Reads the whole journal on every call: fine for a learning exchange, a projection would be the next step.
 */
@Component
public class SessionMistakes {

    private final Journal journal;
    private final TradingService market;

    public SessionMistakes(Journal journal, TradingService market) {
        this.journal = journal;
        this.market = market;
    }

    public List<TradingMistakes.Mistake> find(String accountId, long from, long to) {
        long dayMillis = market.savingsProduct().dayMillis();
        List<Event> events = journal.readAll();
        List<TradingMistakes.Mistake> out = new ArrayList<>(TradingMistakes.find(events, market.instruments(), accountId,
                from, to, dayMillis, List.of(), TradingMistakes.afterLossWindow(dayMillis)));
        out.addAll(TradingMistakes.missingPlan(events, accountId, from, to, TradingMistakes.planWindow(dayMillis)));
        out.sort(Comparator.comparingLong(TradingMistakes.Mistake::at)); // stable: find's codes stay first on a tie
        return List.copyOf(out);
    }
}
