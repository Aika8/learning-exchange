package application.review;

import application.StatementProjection;
import engine.Event;
import engine.Instrument;
import java.util.ArrayList;
import java.util.List;

/**
 * Spread paid by quarter of the sim day (field guide ideas A1 and A2, docs/teaching/field-guide-lessons.md): the spread
 * is the cost of hurrying, and it differs by the time of day. Each own trade line of the session falls into one of four
 * equal quarters of the sim day by {@code floorMod(ts − epoch, dayMillis)}; per quarter it gives the trades, the
 * notional, the spread paid and that spread as basis points of the notional. A pure function of the journalled events:
 * no clock, no I/O. It only measures; it does not advise.
 *
 * <p>The spread of each line comes from {@link StatementProjection} ({@code TradeExecuted.mid}), so the rule lives in
 * one place.
 */
public final class SpreadByTime {

    /** The four equal quarters of the sim day, in order from the day's start ({@code epoch}). */
    public enum Quarter { DAWN, MORNING, MIDDAY, EVENING }

    /**
     * @param trades      own trade lines in this quarter
     * @param notional    sum of price × qty over them, quote minor units
     * @param spreadPaid  spread paid against the mid, quote minor units (negative when the trades were inside the mid)
     * @param spreadBps   {@code spreadPaid × 10 000 / notional}, rounded toward zero; null when the notional is 0
     */
    public record Row(Quarter quarter, long trades, long notional, long spreadPaid, Long spreadBps) {}

    /**
     * @param quarters         always four rows, DAWN to EVENING
     * @param spreadPaid       the session's spread paid, quote minor units
     * @param realisedPnl      the session's realised result (statement totals)
     * @param spreadOfResultBps {@code spreadPaid × 10 000 / |realisedPnl|}, rounded toward zero; null when the result is 0
     */
    public record Report(List<Row> quarters, long spreadPaid, long realisedPnl, Long spreadOfResultBps) {}

    private SpreadByTime() {
    }

    /**
     * @param events      the journal, in order, from its start (the cost basis needs earlier buys)
     * @param instruments the instruments the journal trades
     * @param account     the person's account id
     * @param from        session start, inclusive (simulation time)
     * @param to          session end, exclusive
     * @param epoch       simulation time of the start of a sim day
     * @param dayMillis   length of one sim day, positive
     */
    public static Report of(List<Event> events, List<Instrument> instruments, String account, long from, long to,
                            long epoch, long dayMillis) {
        if (dayMillis <= 0) {
            throw new IllegalArgumentException("dayMillis must be positive: " + dayMillis);
        }
        StatementProjection projection = new StatementProjection(instruments);
        projection.onEvents(events);
        StatementProjection.Statement statement = projection.statement(account, from, to);

        int n = Quarter.values().length;
        long[] trades = new long[n];
        long[] notional = new long[n];
        long[] spread = new long[n];
        for (StatementProjection.Line l : statement.lines()) {
            if (l.kind() != StatementProjection.Kind.TRADE) {
                continue;
            }
            int q = quarterOf(l.ts(), epoch, dayMillis);
            trades[q]++;
            notional[q] += Math.multiplyExact(l.price(), l.qty());
            spread[q] += l.spreadPaid();
        }
        List<Row> rows = new ArrayList<>(n);
        for (Quarter q : Quarter.values()) {
            int i = q.ordinal();
            rows.add(new Row(q, trades[i], notional[i], spread[i], bps(spread[i], notional[i])));
        }
        long spreadPaid = statement.totals().spreadPaid();
        long realised = statement.totals().realisedPnl();
        return new Report(List.copyOf(rows), spreadPaid, realised, bps(spreadPaid, Math.abs(realised)));
    }

    /** Index of the quarter of the sim day that {@code ts} falls in; times before {@code epoch} wrap the same way. */
    static int quarterOf(long ts, long epoch, long dayMillis) {
        long inDay = Math.floorMod(ts - epoch, dayMillis);
        return (int) (Math.multiplyExact(inDay, 4L) / dayMillis);
    }

    private static Long bps(long part, long whole) {
        return whole == 0 ? null : Math.multiplyExact(part, 10_000L) / whole;
    }
}
