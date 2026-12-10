package application.review;

import application.StatementProjection;
import engine.Accounts;
import engine.Event;
import engine.Instrument;
import engine.Order;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Trading mistakes of one person in one session from the field guide's table B
 * (docs/teaching/field-guide-lessons.md). First batch: B2 entry before a report, B6 averaging down, B7 no exit plan,
 * B8 size after a loss, B10 revenge. Second batch: B1 chasing a move, B4 entry into a wide spread (from book
 * snapshots, {@link Quote}). B5 (buying before the open after a pre-open rise) is not detected: the simulation has no
 * pre-open phase in which prices move (see DECISIONS.md, LE-057). Third batch (LE-300): B9 entry in a storm, here;
 * B3 entry with no reason written and no exit planned, from {@link #missingPlan} (kept out of {@code find}, so its
 * output stays as it was). LE-324: B8's other half, size after a winning streak. A pure function of the journalled events: no clock, no I/O, the same events give the same list.
 * It names what happened, it does not advise.
 *
 * <p>Only the person's own spot orders count (not margin sub-accounts, not orders a conditional generated). An
 * <i>entry</i> is an own BUY order that got at least one fill (spot is long-only). Realised profit of a sale and the
 * cost basis come from {@link StatementProjection} (average cost, fees included), so the rule lives in one place.
 */
public final class TradingMistakes {

    public enum Code { B1_CHASING_A_MOVE, B2_BEFORE_REPORT, B4_WIDE_SPREAD, B6_AVERAGING_DOWN, B7_NO_EXIT_PLAN, B8_SIZE_AFTER_LOSS, B10_REVENGE,
        B3_NO_REASON, B9_IN_STORM, B8_SIZE_AFTER_STREAK }

    /** {@code at}: simulation time it happened (B7: the end of the session). {@code detail}: the numbers, key=value. */
    public record Mistake(Code code, String instrument, long at, String detail) {}

    /**
     * One snapshot of the top of the book: best bid and best ask at simulation time {@code ts} (0 for an empty side).
     * The journal does not keep the book, so the caller hands the snapshots in (B4).
     */
    public record Quote(long ts, String instrument, long bid, long ask) {}

    static final long SIM_MINUTE = 60_000;
    /** B1: a rise of 5% within one session is "a large move of the same day" for the game's instruments. */
    static final long RISE_BPS = 500;
    /** B4: "several times the usual" — three times the session's median spread. */
    static final long SPREAD_FACTOR = 3;
    /** B4: below three snapshots a session median of the spread means nothing. */
    static final int MIN_QUOTES = 3;
    /**
     * B8/B10, old default: a decision this soon after a closed loss is still the loss talking (field guide: "within
     * minutes"). With {@code day-millis=60000} it is five bank days, so callers that know the bank day pass
     * {@link #afterLossWindow(long)} instead (LE-405).
     */
    static final long AFTER_LOSS_WINDOW = 5 * SIM_MINUTE;
    /** B8/B10: "after a loss" is this many bank days (LE-405, DECISIONS.md). */
    static final long AFTER_LOSS_BANK_DAYS = 1;
    /** B8: twice the usual size is a jump nobody plans by accident. */
    static final long SIZE_FACTOR = 2;
    /** B8: below three earlier orders "usual size" means nothing. */
    static final int MIN_EARLIER_ORDERS = 3;
    /**
     * B8, streak half (LE-324): this many winning sales in a row make "a win streak". Counted over the person's own
     * non-margin sales in journal order, any instrument; a loss resets it, a sale at exactly zero leaves it as it is.
     * A sale is one sell order: its fills count once, by their summed realised P&L, in the order of its first fill.
     */
    static final int STREAK = 3;
    /** B2: the field guide's "within two sim days" of a scheduled report, in bank days. */
    static final long DAYS_BEFORE_REPORT = 2;
    /**
     * B3, old default: an exit rule placed this soon after the fill was planned with the entry, not later. With
     * {@code day-millis=60000} it is five bank days, so callers that know the bank day pass {@link #planWindow(long)}
     * instead (AUTO-20261204-9, the same fix LE-405 made for {@link #AFTER_LOSS_WINDOW}).
     */
    static final long PLAN_WINDOW = 5 * SIM_MINUTE;
    /** B3: "planned with the entry" is this many bank days after the fill, like "after a loss" (DECISIONS.md). */
    static final long PLAN_BANK_DAYS = 1;
    /** B9: the market regime that stands for the field guide's "the market says stay out" (DECISIONS.md, LE-300). */
    static final String STORM = "STORM";

    private TradingMistakes() {
    }

    /**
     * @param events      the journal, in order, from its start (earlier sessions give the position and usual size)
     * @param account     the person's account id
     * @param from        session start, inclusive (simulation time)
     * @param to          session end, exclusive
     * @param dayMillis   one bank day in simulation milliseconds (the economy's day)
     */
    public static List<Mistake> find(List<Event> events, List<Instrument> instruments, String account, long from, long to,
                                     long dayMillis) {
        return find(events, instruments, account, from, to, dayMillis, List.of());
    }

    /**
     * As {@link #find(List, List, String, long, long, long)}, with book snapshots for B4.
     *
     * @param quotes top-of-book snapshots, any order; only those inside the session count (none: B4 finds nothing)
     */
    public static List<Mistake> find(List<Event> events, List<Instrument> instruments, String account, long from, long to,
                                     long dayMillis, List<Quote> quotes) {
        return find(events, instruments, account, from, to, dayMillis, quotes, AFTER_LOSS_WINDOW);
    }

    /** The B8/B10 window of one bank day ({@link #AFTER_LOSS_BANK_DAYS} times {@code dayMillis}). */
    public static long afterLossWindow(long dayMillis) {
        return AFTER_LOSS_BANK_DAYS * dayMillis;
    }

    /**
     * As {@link #find(List, List, String, long, long, long, List)}, with the B8/B10 window given.
     *
     * @param afterLossWindow how long after a closed loss an entry still counts as "after the loss", in simulation
     *                        milliseconds, inclusive; {@link #afterLossWindow(long)} gives one bank day
     */
    public static List<Mistake> find(List<Event> events, List<Instrument> instruments, String account, long from, long to,
                                     long dayMillis, List<Quote> quotes, long afterLossWindow) {
        Map<String, List<Quote>> sessionQuotes = new HashMap<>();
        quotes.stream()
                .filter(q -> inSession(q.ts(), from, to) && q.bid() > 0 && q.ask() > q.bid())
                .sorted(Comparator.comparingLong(Quote::ts))
                .forEach(q -> sessionQuotes.computeIfAbsent(q.instrument(), k -> new ArrayList<>()).add(q));
        Map<String, Long> medianSpread = new HashMap<>();
        sessionQuotes.forEach((instrument, qs) -> {
            if (qs.size() >= MIN_QUOTES) {
                medianSpread.put(instrument, median(qs.stream().map(q -> q.ask() - q.bid()).toList()));
            }
        });
        Map<String, Long> firstPrice = new HashMap<>(); // instrument → price of its first trade in the session
        Map<String, Long> lastPrice = new HashMap<>();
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

        Set<Long> entries = new HashSet<>();
        entries(events, account, from, to).forEach(o -> entries.add(o.orderId()));
        String regime = null;
        long regimeSince = 0; // ts of the change that started the current regime (a repeat does not restart it)

        Map<String, long[]> position = new HashMap<>(); // instrument → {qty, cost}
        Map<String, List<Long>> entrySizes = new HashMap<>();
        Map<Long, Event.ConditionalPlaced> conditionals = new LinkedHashMap<>();
        Set<Long> generated = new HashSet<>();
        Map<String, Long> reportAt = new HashMap<>();
        Set<Long> averagedDown = new HashSet<>();
        Map<Long, long[]> beforeOrder = new HashMap<>(); // B6: order id → the holding [qty, cost] it was placed on
        Set<String> enteredInSession = new HashSet<>();
        long lastLossAt = Long.MIN_VALUE;
        long lastLoss = 0;
        Map<String, Long> lastLossAtByInstrument = new HashMap<>();
        Map<String, Long> lastLossByInstrument = new HashMap<>();
        // B8 streak half: one sale is one sell order (its fills share refId), judged by its summed realised P&L.
        LinkedHashMap<Long, long[]> sales = new LinkedHashMap<>(); // sell order id → {realised P&L, ts of last fill}
        int wins = 0; // winning sales in a row
        long streakAt = Long.MIN_VALUE; // ts of the latest win while the run is at least STREAK long
        List<Mistake> out = new ArrayList<>();

        for (Event e : events) {
            if (e.ts() >= to) {
                break; // the session is over: B7 looks at the position as it stood then
            }
            switch (e) {
                case Event.ConsensusPublished c -> reportAt.put(c.instrument(), c.reportAt());
                case Event.MarketRegimeChanged r -> {
                    if (!r.regime().equals(regime)) {
                        regimeSince = r.ts();
                    }
                    regime = r.regime();
                }
                case Event.ConditionalPlaced c when c.account().equals(account) -> conditionals.put(c.conditionalId(), c);
                case Event.ConditionalCancelled c -> conditionals.remove(c.conditionalId());
                case Event.ConditionalTriggered c -> {
                    conditionals.remove(c.conditionalId());
                    generated.add(c.orderId());
                }
                case Event.OrderAccepted o when o.account().equals(account) && o.side() == Order.Side.BUY
                        && !generated.contains(o.orderId()) -> {
                    long[] holding = position.get(o.instrument()); // B6: what the order was placed on
                    beforeOrder.put(o.orderId(), holding == null ? new long[2] : new long[] {holding[0], holding[1]});
                    List<Long> earlier = entrySizes.computeIfAbsent(o.instrument(), k -> new ArrayList<>());
                    if (entries.contains(o.orderId())) {
                        enteredInSession.add(o.instrument());
                        if (STORM.equals(regime)) {
                            out.add(new Mistake(Code.B9_IN_STORM, o.instrument(), o.ts(), "stormSince=" + regimeSince));
                        }
                        long sinceLoss = o.ts() - lastLossAt;
                        if (lastLossAt != Long.MIN_VALUE && sinceLoss <= afterLossWindow && earlier.size() >= MIN_EARLIER_ORDERS) {
                            long median = median(earlier);
                            if (o.qty() >= SIZE_FACTOR * median) {
                                out.add(new Mistake(Code.B8_SIZE_AFTER_LOSS, o.instrument(), o.ts(), "qty=" + o.qty()
                                        + " median=" + median + " lossAgoMs=" + sinceLoss + " loss=" + lastLoss));
                            }
                        }
                        long sinceStreak = o.ts() - streakAt;
                        if (streakAt != Long.MIN_VALUE && sinceStreak <= afterLossWindow && earlier.size() >= MIN_EARLIER_ORDERS) {
                            long median = median(earlier);
                            if (o.qty() >= SIZE_FACTOR * median) {
                                out.add(new Mistake(Code.B8_SIZE_AFTER_STREAK, o.instrument(), o.ts(), "qty=" + o.qty()
                                        + " median=" + median + " streak=" + wins + " streakAgoMs=" + sinceStreak));
                            }
                        }
                        Long lossAt = lastLossAtByInstrument.get(o.instrument());
                        if (lossAt != null && o.ts() - lossAt <= afterLossWindow) {
                            out.add(new Mistake(Code.B10_REVENGE, o.instrument(), o.ts(), "lossAgoMs=" + (o.ts() - lossAt)
                                    + " loss=" + lastLossByInstrument.get(o.instrument())));
                        }
                        Long first = firstPrice.get(o.instrument());
                        Long last = lastPrice.get(o.instrument());
                        // B1: the price the person saw (the last trade before the order) is well above the session's first.
                        if (first != null && (last - first) * 10_000 >= RISE_BPS * first) {
                            out.add(new Mistake(Code.B1_CHASING_A_MOVE, o.instrument(), o.ts(), "first=" + first
                                    + " last=" + last + " riseBps=" + (last - first) * 10_000 / first));
                        }
                        Long usual = medianSpread.get(o.instrument());
                        Quote seen = usual == null ? null : latest(sessionQuotes.get(o.instrument()), o.ts());
                        if (seen != null && seen.ask() - seen.bid() >= SPREAD_FACTOR * usual) {
                            out.add(new Mistake(Code.B4_WIDE_SPREAD, o.instrument(), o.ts(), "spread="
                                    + (seen.ask() - seen.bid()) + " median=" + usual + " quotedAt=" + seen.ts()));
                        }
                        Long report = reportAt.get(o.instrument());
                        if (report != null && o.ts() < report && report - o.ts() <= DAYS_BEFORE_REPORT * dayMillis) {
                            out.add(new Mistake(Code.B2_BEFORE_REPORT, o.instrument(), o.ts(), "reportAt=" + report
                                    + " daysBefore=" + Math.floorDiv(report - o.ts(), dayMillis)));
                        }
                    }
                    earlier.add(o.qty());
                }
                case Event.TradeExecuted t -> {
                    if (inSession(t.ts(), from, to)) {
                        firstPrice.putIfAbsent(t.instrument(), t.price());
                        lastPrice.put(t.instrument(), t.price());
                    }
                    for (long k = sides(t, account); k > 0; k--) {
                        if (skip > 0) {
                            skip--;
                            continue;
                        }
                        StatementProjection.Line l = lines.next();
                        if (l.margin()) {
                            continue;
                        }
                        long[] p = position.computeIfAbsent(l.instrument(), x -> new long[2]);
                        if (l.side() == Order.Side.BUY) {
                            // B6: a new order adds to a holding that is worth less at this price than it cost (fees
                            // included). The holding is the one the order was placed on (before its first fill, for an
                            // order generated by a rule): neither its own later pieces nor another order placed at the
                            // same time and filled first make it a new decision at a loss. A fill of an order a
                            // conditional generated still moves the position, but is not judged (LE-318).
                            long[] was = beforeOrder.computeIfAbsent(l.refId(), id -> new long[] {p[0], p[1]});
                            if (was[0] > 0 && l.price() * was[0] < was[1] && inSession(l.ts(), from, to)
                                    && !generated.contains(l.refId()) && averagedDown.add(l.refId())) {
                                out.add(new Mistake(Code.B6_AVERAGING_DOWN, l.instrument(), l.ts(), "price=" + l.price()
                                        + " avgCost=" + was[1] / was[0] + " held=" + was[0] + " added=" + l.qty()));
                            }
                            p[0] += l.qty();
                            p[1] += -l.amount();
                        } else {
                            p[0] -= l.qty();
                            p[1] -= l.amount() - l.realisedPnl();
                            if (p[0] <= 0 || p[1] < 0) {
                                p[0] = Math.max(0, p[0]);
                                p[1] = p[0] == 0 ? 0 : Math.max(0, p[1]);
                            }
                            if (l.realisedPnl() < 0) {
                                lastLossAt = l.ts();
                                lastLoss = l.realisedPnl();
                                lastLossAtByInstrument.put(l.instrument(), l.ts());
                                lastLossByInstrument.put(l.instrument(), l.realisedPnl());
                            }
                            long[] sale = sales.computeIfAbsent(l.refId(), id -> new long[2]);
                            sale[0] += l.realisedPnl();
                            sale[1] = l.ts();
                            // The run: latest sales back to the last losing one; zero sales neither extend nor end it.
                            wins = 0;
                            long latestWin = Long.MIN_VALUE;
                            for (long[] s : sales.sequencedValues().reversed()) {
                                if (s[0] < 0) {
                                    break;
                                }
                                if (s[0] > 0) {
                                    wins++;
                                    latestWin = Math.max(latestWin, s[1]);
                                }
                            }
                            streakAt = wins >= STREAK ? latestWin : Long.MIN_VALUE;
                        }
                    }
                }
                default -> { }
            }
        }

        // B7: a position entered in this session and still open at its end, not covered by a waiting sell rule.
        position.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(p -> {
            long held = p.getValue()[0];
            if (held > 0 && enteredInSession.contains(p.getKey())) {
                long covered = conditionals.values().stream()
                        .filter(c -> c.instrument().equals(p.getKey()) && c.side() == Order.Side.SELL)
                        .mapToLong(Event.ConditionalPlaced::qty)
                        .sum();
                if (covered < held) {
                    out.add(new Mistake(Code.B7_NO_EXIT_PLAN, p.getKey(), to, "held=" + held + " covered=" + covered));
                }
            }
        });
        out.sort(Comparator.comparingLong(Mistake::at));
        return List.copyOf(out);
    }

    /**
     * B3: entries of the session with no reason written ({@link Event.OrderAnnotated} with a non-blank {@code why},
     * any time in {@code events}) and no own SELL conditional on the instrument placed between the order's acceptance
     * and {@link #PLAN_WINDOW} after its first fill, inclusive. The field guide's "right after a rumour" is not checked:
     * the journal has no rumour event (DECISIONS.md, LE-300). In time order; {@code at} is the entry's acceptance.
     */
    public static List<Mistake> missingPlan(List<Event> events, String account, long from, long to) {
        return missingPlan(events, account, from, to, PLAN_WINDOW);
    }

    /** The B3 window of one bank day ({@link #PLAN_BANK_DAYS} times {@code dayMillis}). */
    public static long planWindow(long dayMillis) {
        return PLAN_BANK_DAYS * dayMillis;
    }

    /**
     * As {@link #missingPlan(List, String, long, long)}, with the window given.
     *
     * @param planWindow how long after the first fill an exit rule still counts as planned with the entry, in
     *                   simulation milliseconds, inclusive; {@link #planWindow(long)} gives one bank day
     */
    public static List<Mistake> missingPlan(List<Event> events, String account, long from, long to, long planWindow) {
        Map<Long, Long> firstFill = new HashMap<>();
        Set<Long> reasoned = new HashSet<>();
        List<Event.ConditionalPlaced> exits = new ArrayList<>();
        for (Event e : events) {
            switch (e) {
                case Event.TradeExecuted t -> firstFill.putIfAbsent(t.buyOrderId(), t.ts());
                case Event.OrderAnnotated a when a.account().equals(account) && a.why() != null && !a.why().isBlank() ->
                        reasoned.add(a.orderId());
                case Event.ConditionalPlaced c when c.account().equals(account) && c.side() == Order.Side.SELL -> exits.add(c);
                default -> { }
            }
        }
        List<Mistake> out = new ArrayList<>();
        for (Event.OrderAccepted o : entries(events, account, from, to)) {
            if (reasoned.contains(o.orderId())) {
                continue;
            }
            long filled = firstFill.get(o.orderId());
            boolean planned = exits.stream().anyMatch(c -> c.instrument().equals(o.instrument())
                    && c.ts() >= o.ts() && c.ts() - filled <= planWindow);
            if (!planned) {
                out.add(new Mistake(Code.B3_NO_REASON, o.instrument(), o.ts(), "filledAt=" + filled
                        + " planWindowMs=" + planWindow));
            }
        }
        return List.copyOf(out);
    }

    /**
     * The entries of the session, in journal order: the person's own BUY orders accepted in it, not generated by a
     * conditional, with at least one fill. The one definition of "entry" for every code.
     */
    private static List<Event.OrderAccepted> entries(List<Event> events, String account, long from, long to) {
        Set<Long> filled = new HashSet<>();
        for (Event e : events) {
            if (e instanceof Event.TradeExecuted t) {
                filled.add(t.buyOrderId());
            }
        }
        Set<Long> generated = new HashSet<>();
        List<Event.OrderAccepted> out = new ArrayList<>();
        for (Event e : events) {
            if (e instanceof Event.ConditionalTriggered c) {
                generated.add(c.orderId());
            } else if (e instanceof Event.OrderAccepted o && o.account().equals(account) && o.side() == Order.Side.BUY
                    && !generated.contains(o.orderId()) && filled.contains(o.orderId()) && inSession(o.ts(), from, to)) {
                out.add(o);
            }
        }
        return out;
    }

    private static boolean inSession(long ts, long from, long to) {
        return ts >= from && ts < to;
    }

    /** How many statement lines this trade gives the person: one per side they are on (two for a self-trade). */
    private static int sides(Event.TradeExecuted t, String account) {
        return (Accounts.owner(t.buyer()).equals(account) ? 1 : 0) + (Accounts.owner(t.seller()).equals(account) ? 1 : 0);
    }

    /** The last snapshot taken at or before {@code ts}, or null; {@code sorted} is in time order. */
    private static Quote latest(List<Quote> sorted, long ts) {
        Quote seen = null;
        for (Quote q : sorted) {
            if (q.ts() > ts) {
                break;
            }
            seen = q;
        }
        return seen;
    }

    /** The lower median: with an even count, the smaller of the two middle sizes. */
    private static long median(List<Long> sizes) {
        List<Long> sorted = sizes.stream().sorted().toList();
        return sorted.get((sorted.size() - 1) / 2);
    }
}
