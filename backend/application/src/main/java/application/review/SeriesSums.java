package application.review;

import application.StatementProjection;
import engine.Event;
import engine.Instrument;
import engine.Order;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A series of round trips as a product of multipliers (field guide idea A13, docs/teaching/field-guide-lessons.md):
 * losses compound like gains, fees compound too, streaks happen. The game does the same maths for its lessons
 * ({@code game3d/scripts/core/lessons.gd}); this one runs over the person's real sales. A pure function of the
 * journalled events: no clock, no I/O, the same events give the same result. It names what happened, it does not
 * advise.
 *
 * <p>A <i>sale</i> is one own non-margin SELL order with fills in the session (its fills share {@code refId}),
 * taken from {@link StatementProjection} so realised profit and the cost basis (average cost, fees included) have one
 * rule. Per sale: cost = Σ(amount − realisedPnl) over its fills, as {@link TradingMistakes} derives it, and the return
 * r = realisedPnl × 10 000 / cost in basis points.
 *
 * <p>Rounding, all integer: r is rounded toward minus infinity ({@link Math#floorDiv}); the compounded result starts at
 * 10 000 and each step is c × (10 000 + r) / 10 000, rounded toward minus infinity at that step; the fee share is
 * fees × 10 000 / gross, rounded toward minus infinity. A sale with cost ≤ 0 (nothing held when it was sold) counts
 * with r = 0.
 *
 * <p>Fees here are the sale fees (the sell side's fee on each fill). The buy fee is already inside the cost basis
 * (StatementProjection adds it there), so the per-sale return is net of it and it is not counted twice. Gross = net
 * realised + those fees (DECISIONS.md, LE-308).
 *
 * <p>Streaks follow B8's rule in {@link TradingMistakes}: a sale with realised P&amp;L exactly 0 neither extends nor
 * ends a run of wins or of losses.
 */
public final class SeriesSums {

    /** One sale: the sell order id, its realised P&L and cost basis (minor units), its return (bps). */
    public record Sale(long orderId, String instrument, long ts, long realisedPnl, long cost, long fee, long returnBps) {}

    /**
     * @param sumBps          plain sum of the sales' returns, bps
     * @param compoundedBps   10 000 × Π (10 000 + r) / 10 000, bps (10 000 = where the series started)
     * @param netPnl          Σ realised P&L of the sales, minor units
     * @param fees            Σ sale fees, minor units
     * @param grossPnl        netPnl + fees: the result before fees
     * @param feesBpsOfGross  fees as bps of grossPnl; null when grossPnl ≤ 0
     * @param longestLosing   longest run of losing sales
     * @param longestWinning  longest run of winning sales
     */
    public record Result(List<Sale> sales, long sumBps, long compoundedBps, long netPnl, long fees, long grossPnl,
                         Long feesBpsOfGross, int longestLosing, int longestWinning) {}

    static final long ONE = 10_000;

    private SeriesSums() {
    }

    /**
     * @param events      the journal, in order, from its start (the cost basis may come from before the session)
     * @param instruments the catalogue
     * @param account     the person's account id
     * @param from        session start, inclusive (simulation time)
     * @param to          session end, exclusive
     */
    public static Result of(List<Event> events, List<Instrument> instruments, String account, long from, long to) {
        StatementProjection statement = new StatementProjection(instruments);
        statement.onEvents(events);
        Map<Long, long[]> byOrder = new LinkedHashMap<>(); // sell order id → {realised, cost, fee, ts}
        Map<Long, String> instrumentOf = new LinkedHashMap<>();
        for (StatementProjection.Line l : statement.statement(account, from, to).lines()) {
            if (l.kind() != StatementProjection.Kind.TRADE || l.margin() || l.side() != Order.Side.SELL) {
                continue;
            }
            long[] s = byOrder.computeIfAbsent(l.refId(), id -> new long[4]);
            s[0] += l.realisedPnl();
            s[1] += l.amount() - l.realisedPnl();
            s[2] += l.fee();
            s[3] = l.ts();
            instrumentOf.putIfAbsent(l.refId(), l.instrument());
        }

        List<Sale> sales = new ArrayList<>();
        long sum = 0;
        long compounded = ONE;
        long net = 0;
        long fees = 0;
        int losing = 0;
        int winning = 0;
        int longestLosing = 0;
        int longestWinning = 0;
        for (Map.Entry<Long, long[]> e : byOrder.entrySet()) {
            long[] s = e.getValue();
            long r = s[1] > 0 ? Math.floorDiv(Math.multiplyExact(s[0], ONE), s[1]) : 0;
            sales.add(new Sale(e.getKey(), instrumentOf.get(e.getKey()), s[3], s[0], s[1], s[2], r));
            sum += r;
            compounded = Math.floorDiv(Math.multiplyExact(compounded, ONE + r), ONE);
            net += s[0];
            fees += s[2];
            if (s[0] < 0) {
                losing++;
                winning = 0;
            } else if (s[0] > 0) {
                winning++;
                losing = 0;
            }
            longestLosing = Math.max(longestLosing, losing);
            longestWinning = Math.max(longestWinning, winning);
        }
        long gross = net + fees;
        Long feeShare = gross > 0 ? Math.floorDiv(Math.multiplyExact(fees, ONE), gross) : null;
        return new Result(List.copyOf(sales), sum, compounded, net, fees, gross, feeShare, longestLosing, longestWinning);
    }
}
