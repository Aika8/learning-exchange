package application.review;

import engine.Conditional;
import engine.Event;
import engine.Order;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Stops filled worse than set (field guide idea A10, docs/teaching/field-guide-lessons.md): one row per own
 * {@link Event.ConditionalTriggered} in the session, with how far the fill landed from the trigger and why. A pure
 * function of the journalled events: no clock, no I/O, the same events give the same rows. It names what happened,
 * it does not advise.
 *
 * <p>The game measures the same thing in {@code game3d/scripts/core/session_facts.gd} ({@code STOP_FIRED}); where the
 * two differ, DECISIONS.md (LE-304) says how and why.
 */
public final class StopFills {

    /** Why the fill was where it was. */
    public enum Cause {
        /** The instrument closed for a report night after the rule was placed and it fired at the reopen. */
        REPORT_NIGHT,
        /** As {@link #REPORT_NIGHT}, for any other halt reason. */
        OTHER_HALT,
        /** Fired in normal trading: the price moved past the trigger between trades. */
        FAST_MOVE
    }

    /**
     * One fired rule.
     *
     * @param trigger     the stop level: the placed trigger price; for a trailing exit (no fixed level in the journal)
     *                    the last trade price that fired it
     * @param limit       the generated order's limit price, 0 for a market order or a refused trigger
     * @param filledQty   filled quantity of the generated order within the session
     * @param avgFill     average fill price (notional / filledQty, rounded down), 0 when nothing filled
     * @param slip        how much worse than the trigger, in quote minor units over the filled quantity (exact, from
     *                    the notional, not from the rounded average); positive = worse, 0 when nothing filled
     * @param unfilledQty the rule's quantity minus {@code filledQty}
     * @param rejection   why the generated order was refused (orderId 0), else null
     */
    public record Row(long conditionalId, String instrument, Conditional.Kind kind, Order.Side side, long triggeredAt,
                      long trigger, long limit, long orderId, long filledQty, long avgFill, long slip, long unfilledQty,
                      Cause cause, String rejection) {}

    static final String EARNINGS_NIGHT = "EARNINGS_NIGHT";

    private StopFills() {
    }

    /**
     * @param events  the journal, in order, from its start (the rule may have been placed before the session)
     * @param account the person's account id
     * @param from    session start, inclusive (simulation time)
     * @param to      session end, exclusive; fills at or after it do not count
     * @return rows in the order the rules fired
     */
    public static List<Row> measure(List<Event> events, String account, long from, long to) {
        Map<Long, Event.ConditionalPlaced> placed = new HashMap<>();
        Set<Long> armed = new HashSet<>();
        Map<Long, String> haltSincePlaced = new HashMap<>(); // conditional → reason of the last close after it was placed
        Map<String, Long> reopenedAt = new HashMap<>(); // instrument → ts of its last reopen, until its first trade
        Map<String, Long> firstTradeAfterReopen = new HashMap<>(); // instrument → ts of that first trade
        Map<Long, long[]> fills = new HashMap<>(); // order id → {qty, notional}
        Map<Long, Long> orderPrice = new HashMap<>();
        LinkedHashMap<Long, Event.ConditionalTriggered> fired = new LinkedHashMap<>();
        Map<Long, Cause> causes = new HashMap<>();

        for (Event e : events) {
            if (e.ts() >= to) {
                break;
            }
            switch (e) {
                case Event.ConditionalPlaced c when c.account().equals(account) -> placed.put(c.conditionalId(), c);
                case Event.ConditionalArmed a -> armed.add(a.conditionalId());
                case Event.TradingStatusChanged s -> {
                    if (s.open()) {
                        reopenedAt.put(s.instrument(), s.ts());
                        firstTradeAfterReopen.remove(s.instrument());
                    } else {
                        placed.values().stream()
                                .filter(c -> c.instrument().equals(s.instrument()) && !fired.containsKey(c.conditionalId()))
                                .forEach(c -> haltSincePlaced.put(c.conditionalId(), s.reason()));
                    }
                }
                case Event.TradeExecuted t -> {
                    if (reopenedAt.remove(t.instrument()) != null) {
                        firstTradeAfterReopen.put(t.instrument(), t.ts());
                    }
                    for (long id : new long[] {t.buyOrderId(), t.sellOrderId()}) {
                        long[] f = fills.get(id);
                        if (f != null) {
                            f[0] += t.qty();
                            f[1] += t.price() * t.qty();
                        }
                    }
                }
                case Event.OrderAccepted o when fills.containsKey(o.orderId()) -> orderPrice.put(o.orderId(), o.price());
                case Event.ConditionalTriggered c when placed.containsKey(c.conditionalId()) && c.ts() >= from -> {
                    fired.put(c.conditionalId(), c);
                    if (c.orderId() != 0) {
                        fills.put(c.orderId(), new long[2]); // the trigger is journalled before its order
                    }
                    String halt = haltSincePlaced.get(c.conditionalId());
                    Long open = firstTradeAfterReopen.get(placed.get(c.conditionalId()).instrument());
                    boolean atReopen = halt != null && open != null && open == c.ts();
                    causes.put(c.conditionalId(), !atReopen ? Cause.FAST_MOVE
                            : EARNINGS_NIGHT.equals(halt) ? Cause.REPORT_NIGHT : Cause.OTHER_HALT);
                }
                default -> { }
            }
        }

        List<Row> out = new ArrayList<>();
        for (Event.ConditionalTriggered c : fired.values()) {
            Event.ConditionalPlaced p = placed.get(c.conditionalId());
            boolean fixedLevel = p.kind() == Conditional.Kind.STOP_LIMIT || p.kind() == Conditional.Kind.STOP_MARKET
                    || (p.kind() == Conditional.Kind.TP_SL && !armed.contains(c.conditionalId()));
            long trigger = fixedLevel ? p.triggerPrice() : c.lastPrice();
            long[] f = c.orderId() == 0 ? new long[2] : fills.get(c.orderId());
            long filled = f[0];
            long notional = f[1];
            long slip = filled == 0 ? 0
                    : p.side() == Order.Side.SELL ? trigger * filled - notional : notional - trigger * filled;
            out.add(new Row(c.conditionalId(), p.instrument(), p.kind(), p.side(), c.ts(), trigger,
                    orderPrice.getOrDefault(c.orderId(), 0L), c.orderId(), filled, filled == 0 ? 0 : notional / filled,
                    slip, p.qty() - filled, causes.get(c.conditionalId()), c.rejection()));
        }
        return List.copyOf(out);
    }
}
