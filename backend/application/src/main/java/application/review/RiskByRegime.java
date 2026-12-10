package application.review;

import engine.Event;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Idea A5 of the field guide (docs/teaching/field-guide-lessons.md): the market's state decides how much risk to take,
 * not what will happen. This shows the planned risk the person wrote for their orders, grouped by the market regime
 * the order was placed in, side by side. It never says which regime "deserved" more risk. A pure function of the
 * journalled events: no clock, no I/O, the same events give the same groups.
 *
 * <p>An order counts when it is the person's own ({@link Event.OrderAccepted} with {@code account} equal to theirs,
 * any side, conditional-generated ones too) and accepted in the session. Its regime is the one of the last
 * {@link Event.MarketRegimeChanged} before it in the journal, from the journal's start; {@code CALM} when there is
 * none. Its planned risk is {@link Event.OrderAnnotated#plannedRisk()} of the person's latest note on the order,
 * anywhere in {@code events}; 0 (or no note, or a negative value) means "not given". Those orders are counted in
 * {@link Group#orders()} but not in the median and the maximum.
 *
 * <p>The median is the lower median: with an even count, the smaller of the two middle values — the same definition
 * {@link TradingMistakes} uses for its sizes. Amounts are minor units.
 */
public final class RiskByRegime {

    /** The regime before the first {@link Event.MarketRegimeChanged} (the economy starts calm). */
    static final String DEFAULT_REGIME = "CALM";

    private RiskByRegime() {
    }

    /**
     * @param regime         the market regime at placement (e.g. CALM, STORM)
     * @param orders         own orders placed in the session in this regime
     * @param withRisk       of them, orders with a planned risk given
     * @param medianRisk     lower median of the given planned risks, minor units; 0 when {@code withRisk} is 0
     * @param maxRisk        largest given planned risk, minor units; 0 when {@code withRisk} is 0
     */
    public record Group(String regime, int orders, int withRisk, long medianRisk, long maxRisk) {}

    /**
     * @param events  the journal, in order, from its start
     * @param account the person's account id
     * @param from    session start, inclusive (simulation time)
     * @param to      session end, exclusive
     * @return one group per regime that had at least one order, ordered by regime name
     */
    public static List<Group> of(List<Event> events, String account, long from, long to) {
        Map<Long, Long> plannedRisk = new HashMap<>();
        for (Event e : events) {
            if (e instanceof Event.OrderAnnotated a && a.account().equals(account)) {
                plannedRisk.put(a.orderId(), a.plannedRisk());
            }
        }
        Map<String, Integer> orders = new TreeMap<>();
        Map<String, List<Long>> risks = new HashMap<>();
        String regime = DEFAULT_REGIME;
        for (Event e : events) {
            switch (e) {
                case Event.MarketRegimeChanged r -> regime = r.regime();
                case Event.OrderAccepted o when o.account().equals(account) && o.ts() >= from && o.ts() < to -> {
                    orders.merge(regime, 1, Integer::sum);
                    List<Long> given = risks.computeIfAbsent(regime, k -> new ArrayList<>());
                    long risk = plannedRisk.getOrDefault(o.orderId(), 0L);
                    if (risk > 0) {
                        given.add(risk);
                    }
                }
                default -> { }
            }
        }
        List<Group> out = new ArrayList<>();
        orders.forEach((r, n) -> {
            List<Long> sorted = risks.get(r).stream().sorted().toList();
            long median = sorted.isEmpty() ? 0 : sorted.get((sorted.size() - 1) / 2);
            long max = sorted.isEmpty() ? 0 : sorted.getLast();
            out.add(new Group(r, n, sorted.size(), median, max));
        });
        return List.copyOf(out);
    }
}
