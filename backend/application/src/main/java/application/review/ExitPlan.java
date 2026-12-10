package application.review;

import application.StatementProjection;
import engine.Accounts;
import engine.Event;
import engine.Instrument;
import engine.Order;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Exit plan kept or changed (idea A9 of docs/teaching/field-guide-lessons.md): how each of the person's exits in one
 * session came about, and a count per class. A pure function of the journalled events: no clock, no I/O, the same
 * events give the same rows. It names what happened; it does not say which class is better.
 *
 * <p>An <i>exit</i> is one fill of an own non-margin SELL order inside the session. Its realised P&amp;L comes from
 * {@link StatementProjection} (average cost, fees included), as in {@link TradingMistakes}. A <i>position's entry</i>
 * is the first own BUY fill that takes the spot holding of the instrument from zero above zero; a SELL rule still
 * waiting at that moment counts as placed with it. A deposit of the instrument's base asset (the starting balance)
 * also opens a position, but an undated one: no plan window applies to it, so the single rule placed on it and left
 * alone is PLANNED. A bond redemption reduces the holding like a sell but is not an exit. Only own SELL conditionals
 * count as exit rules (DECISIONS.md, LE-305).
 */
public final class ExitPlan {

    public enum ExitClass {
        /** Filled by a conditional placed within the plan window of the entry, the only one placed since it. */
        PLANNED,
        /** Filled by a conditional, but not the single rule set with the entry: one was cancelled, added or set late. */
        CHANGED,
        /** A manual sell while an own SELL conditional on the instrument was still waiting. */
        OVERRIDDEN,
        /** A manual sell with no own SELL conditional on the instrument waiting. */
        UNPLANNED
    }

    /** One exit: {@code at} is the fill's simulation time, {@code qty} its quantity, {@code realisedPnl} in minor units. */
    public record Row(String instrument, long at, ExitClass exitClass, long qty, long realisedPnl) {}

    /** The exits of one class: how many, and their realised P&amp;L summed, in minor units. */
    public record Summary(long count, long realisedPnl) {}

    /** The rows in journal order and a summary for every class (zero when a class has no rows). */
    public record Result(List<Row> rows, Map<ExitClass, Summary> summary) {}

    /** The entry time of a position that came from a deposit: no plan window is measured from it. */
    private static final long UNDATED = Long.MIN_VALUE;

    private ExitPlan() {
    }

    /**
     * As {@link #classify(List, List, String, long, long, long)} with {@link TradingMistakes#PLAN_WINDOW}, the same
     * window B3's four-argument {@code missingPlan} uses.
     */
    public static Result classify(List<Event> events, List<Instrument> instruments, String account, long from, long to) {
        return classify(events, instruments, account, from, to, TradingMistakes.PLAN_WINDOW);
    }

    /**
     * @param events     the journal, in order, from its start (earlier sessions give the open position and its entry)
     * @param account    the person's account id
     * @param from       session start, inclusive (simulation time)
     * @param to         session end, exclusive
     * @param planWindow how long after the entry a conditional still counts as planned with it, in simulation
     *                   milliseconds, inclusive; {@link TradingMistakes#planWindow(long)} gives one bank day
     */
    public static Result classify(List<Event> events, List<Instrument> instruments, String account, long from, long to,
                                  long planWindow) {
        StatementProjection statement = new StatementProjection(instruments);
        statement.onEvents(events);
        List<StatementProjection.Line> trades = statement.statement(account, Long.MIN_VALUE, Long.MAX_VALUE).lines().stream()
                .filter(l -> l.kind() == StatementProjection.Kind.TRADE)
                .toList();
        long ownSides = events.stream()
                .mapToLong(e -> e instanceof Event.TradeExecuted t ? sides(t, account) : 0)
                .sum();
        long skip = ownSides - trades.size(); // the statement keeps a bounded number of lines
        Iterator<StatementProjection.Line> lines = trades.iterator();
        Map<String, String> byBase = new HashMap<>();                    // base asset → instrument id
        for (Instrument i : instruments) {
            byBase.put(i.base(), i.id());
        }

        Map<Long, Event.ConditionalPlaced> exitRules = new HashMap<>(); // own SELL conditionals ever placed, by id
        Set<Long> waiting = new HashSet<>();                             // of those, not yet cancelled or triggered
        Map<Long, Long> generatedBy = new HashMap<>();                   // order id → own SELL conditional id
        Map<String, Long> held = new HashMap<>();                        // instrument → spot quantity
        Map<String, Long> entryAt = new HashMap<>();                     // instrument → ts of the open position's entry
        Map<String, Integer> placedSinceEntry = new HashMap<>();
        Set<String> cancelledSinceEntry = new HashSet<>();
        List<Row> rows = new ArrayList<>();

        for (Event e : events) {
            if (e.ts() >= to) {
                break;
            }
            switch (e) {
                case Event.ConditionalPlaced c when c.account().equals(account) && c.side() == Order.Side.SELL -> {
                    exitRules.put(c.conditionalId(), c);
                    waiting.add(c.conditionalId());
                    if (entryAt.containsKey(c.instrument())) {
                        placedSinceEntry.merge(c.instrument(), 1, Integer::sum);
                    }
                }
                case Event.ConditionalCancelled c when waiting.remove(c.conditionalId()) -> {
                    String instrument = exitRules.get(c.conditionalId()).instrument();
                    if (entryAt.containsKey(instrument)) {
                        cancelledSinceEntry.add(instrument);
                    }
                }
                case Event.ConditionalTriggered c when exitRules.containsKey(c.conditionalId()) -> {
                    waiting.remove(c.conditionalId());
                    generatedBy.put(c.orderId(), c.conditionalId());
                }
                case Event.FundsDeposited d when d.account().equals(account) && byBase.containsKey(d.asset()) -> {
                    String instrument = byBase.get(d.asset());
                    long before = held.getOrDefault(instrument, 0L);
                    if (before <= 0) {
                        enter(instrument, UNDATED, exitRules, waiting, entryAt, placedSinceEntry, cancelledSinceEntry);
                    }
                    held.put(instrument, before + d.amount());
                }
                case Event.PayoutPaid p when p.kind() == Event.PayoutKind.REDEMPTION
                        && !Accounts.isSubAccount(p.holder()) && Accounts.owner(p.holder()).equals(account) ->
                        reduce(p.instrument(), p.units(), held, entryAt);
                case Event.TradeExecuted t -> {
                    for (long k = sides(t, account); k > 0; k--) {
                        if (skip > 0) {
                            skip--;
                            continue;
                        }
                        StatementProjection.Line l = lines.next();
                        if (l.margin()) {
                            continue;
                        }
                        String instrument = l.instrument();
                        long before = held.getOrDefault(instrument, 0L);
                        if (l.side() == Order.Side.BUY) {
                            if (before <= 0) {
                                enter(instrument, l.ts(), exitRules, waiting, entryAt, placedSinceEntry, cancelledSinceEntry);
                            }
                            held.put(instrument, before + l.qty());
                            continue;
                        }
                        if (l.ts() >= from) {
                            rows.add(new Row(instrument, l.ts(), classOf(l, generatedBy, exitRules, waiting, entryAt,
                                    placedSinceEntry, cancelledSinceEntry, planWindow), l.qty(), l.realisedPnl()));
                        }
                        reduce(instrument, l.qty(), held, entryAt);
                    }
                }
                default -> { }
            }
        }

        Map<ExitClass, Summary> summary = new EnumMap<>(ExitClass.class);
        for (ExitClass c : ExitClass.values()) {
            List<Row> of = rows.stream().filter(r -> r.exitClass() == c).toList();
            summary.put(c, new Summary(of.size(), of.stream().mapToLong(Row::realisedPnl).sum()));
        }
        return new Result(List.copyOf(rows), Collections.unmodifiableMap(summary));
    }

    /** A position opens at {@code at} ({@link #UNDATED} for a deposit); a rule already waiting was placed with it (as B3). */
    private static void enter(String instrument, long at, Map<Long, Event.ConditionalPlaced> exitRules, Set<Long> waiting,
                              Map<String, Long> entryAt, Map<String, Integer> placedSinceEntry,
                              Set<String> cancelledSinceEntry) {
        entryAt.put(instrument, at);
        int carried = (int) waiting.stream()
                .filter(id -> exitRules.get(id).instrument().equals(instrument))
                .count();
        placedSinceEntry.put(instrument, carried);
        cancelledSinceEntry.remove(instrument);
    }

    /** The spot holding drops by {@code qty}; at zero the position and its entry are gone. */
    private static void reduce(String instrument, long qty, Map<String, Long> held, Map<String, Long> entryAt) {
        long after = Math.max(0, held.getOrDefault(instrument, 0L) - qty);
        held.put(instrument, after);
        if (after == 0) {
            entryAt.remove(instrument);
        }
    }

    private static ExitClass classOf(StatementProjection.Line sell, Map<Long, Long> generatedBy,
                                     Map<Long, Event.ConditionalPlaced> exitRules, Set<Long> waiting,
                                     Map<String, Long> entryAt, Map<String, Integer> placedSinceEntry,
                                     Set<String> cancelledSinceEntry, long planWindow) {
        String instrument = sell.instrument();
        Long rule = sell.refId() == null ? null : generatedBy.get(sell.refId());
        if (rule == null) {
            boolean ruleWaiting = waiting.stream().anyMatch(id -> exitRules.get(id).instrument().equals(instrument));
            return ruleWaiting ? ExitClass.OVERRIDDEN : ExitClass.UNPLANNED;
        }
        Long entry = entryAt.get(instrument);
        long placed = exitRules.get(rule).ts();
        boolean planned = entry != null
                && !cancelledSinceEntry.contains(instrument)
                && placedSinceEntry.getOrDefault(instrument, 0) == 1
                && (entry == UNDATED || Math.abs(placed - entry) <= planWindow);
        return planned ? ExitClass.PLANNED : ExitClass.CHANGED;
    }

    /** How many statement lines this trade gives the person: one per side they are on (two for a self-trade). */
    private static int sides(Event.TradeExecuted t, String account) {
        return (Accounts.owner(t.buyer()).equals(account) ? 1 : 0) + (Accounts.owner(t.seller()).equals(account) ? 1 : 0);
    }
}
