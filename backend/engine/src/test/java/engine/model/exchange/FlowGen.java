package engine.model.exchange;

import engine.Command;
import engine.Conditional;
import engine.Event;
import engine.Exchange;
import engine.Instrument;
import engine.Ledger;
import engine.Order;
import engine.Outcome;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Pattern: Model-based testing — one seeded generator drives the whole exchange (every command kind, every
 * instrument) so that later model and invariant tests check the same rich flows instead of each building its own.
 * See docs/adr/0005-event-sourcing-journal.md.
 *
 * <p>{@link #run(long, int, boolean, Hook)} first executes a fixed setup (bank funded in SPARK and AMBER, the people,
 * issuers and fund custody opened and funded), then {@code steps} random commands. Setup commands are recorded as
 * steps too, so {@link Flow#steps()} has {@code SETUP_STEPS + steps} entries and step indices count from 0 across
 * both. Only {@link java.util.Random} seeded with {@code seed} decides anything: the same seed gives the same
 * commands, times and events. Time never goes backwards; ids for cancels, closes and annotations come from earlier
 * outcomes.
 */
public final class FlowGen {

    /** The four person accounts that trade. */
    public static final List<String> PEOPLE = List.of("p-aru", "p-bek", "p-dana", "p-erzhan");

    public static final String ISSUER_SILK = "issuer-silk";
    public static final String ISSUER_FORGE = "issuer-forge";
    public static final String ISSUER_HBND = "issuer-hbnd";
    public static final String ISSUER_GBND = "issuer-gbnd";
    /** Issuer of each stock and bond, keyed by instrument id. */
    public static final java.util.Map<String, String> ISSUERS = java.util.Map.of(
            "SILK-SPARK", ISSUER_SILK, "FORGE-SPARK", ISSUER_FORGE,
            "HBND-SPARK", ISSUER_HBND, "GBND-SPARK", ISSUER_GBND);

    /** The index fund's custody (holds its basket and cash) and its manager (receives the fee). */
    public static final String FUND_CUSTODY = "fund-idx";
    public static final String FUND_MANAGER = "manager-idx";
    public static final String FUND = "IDX";

    /** A bank day for savings, in simulation milliseconds. */
    public static final long DAY = 5_000;

    /** Base assets every person holds from the start. */
    public static final List<String> BASE_ASSETS = Instrument.ALL.stream().map(Instrument::base).toList();

    /** Every asset that moves in a flow. */
    public static final List<String> ASSETS;

    static {
        List<String> all = new ArrayList<>(BASE_ASSETS);
        all.add("SPARK");
        ASSETS = List.copyOf(all);
    }

    /** Number of setup commands recorded before the first random step. */
    public static final int SETUP_STEPS = setup().size();

    /** Called around every command (setup included); defaults do nothing. */
    public interface Hook {
        default void before(Exchange ex, Command c) {}

        default void after(Exchange ex, Step s) {}
    }

    /** One executed command; fingerprints are {@code null} when they were not asked for. */
    public record Step(int index, long ts, Command command, Outcome outcome, String fingerprintBefore,
                       String fingerprintAfter) {}

    /** A command with the time it was executed at. */
    public record Timed(long ts, Command command) {}

    /**
     * @param steps    every executed command with its outcome, setup first
     * @param journal  all events in order
     * @param batches  the events of each step, same order and size as {@code steps}
     * @param commands every command with its time, setup included (rejected ones too: they are input)
     * @param exchange the exchange after the last step
     */
    public record Flow(List<Step> steps, List<Event> journal, List<List<Event>> batches, List<Timed> commands,
                       Exchange exchange) {}

    private record Known(String account, long id) {}

    private static final List<String> STOCKS = List.of("SILK-SPARK", "FORGE-SPARK");
    private static final List<String> BONDS = List.of("HBND-SPARK", "GBND-SPARK");
    private static final List<String> HALTABLE = List.of("FORGE-SPARK", "AMBER-SPARK");
    private static final long BOND_FACE = 100_000;

    private FlowGen() {}

    public static Flow run(long seed, int steps) {
        return run(seed, steps, true, null);
    }

    public static Flow run(long seed, int steps, boolean fingerprints, Hook hook) {
        return new Runner(seed, fingerprints, hook == null ? new Hook() {} : hook).run(steps);
    }

    private static List<Command> setup() {
        List<Command> cs = new ArrayList<>();
        cs.add(new Command.Deposit(Ledger.BANK_ACCOUNT, "SPARK", 10_000_000_000L));
        cs.add(new Command.Deposit(Ledger.BANK_ACCOUNT, "AMBER", 1_000_000));
        for (String p : PEOPLE) {
            cs.add(new Command.OpenAccount(p, p));
            cs.add(new Command.Deposit(p, "SPARK", 200_000_000));
            for (String base : BASE_ASSETS) {
                cs.add(new Command.Deposit(p, base, 500));
            }
        }
        for (String issuer : List.of(ISSUER_SILK, ISSUER_FORGE, ISSUER_HBND, ISSUER_GBND)) {
            cs.add(new Command.OpenAccount(issuer, issuer));
            cs.add(new Command.Deposit(issuer, "SPARK", 10_000_000_000L));
        }
        cs.add(new Command.OpenAccount(FUND_CUSTODY, FUND_CUSTODY));
        cs.add(new Command.Deposit(FUND_CUSTODY, "SPARK", 100_000_000));
        cs.add(new Command.Deposit(FUND_CUSTODY, "SILK", 1_000));
        cs.add(new Command.Deposit(FUND_CUSTODY, "FORGE", 1_000));
        return cs;
    }

    /** Price centre of each instrument, in SPARK minor units. */
    private static long centre(String instrument) {
        return switch (instrument) {
            case "SILK-SPARK" -> 10_000;
            case "AMBER-SPARK" -> 50_000;
            case "FORGE-SPARK" -> 20_000;
            case "HBND-SPARK" -> 100_000;
            case "GBND-SPARK" -> 80_000;
            default -> 15_000;
        };
    }

    private static final class Runner {
        private final Random r;
        private final boolean fingerprints;
        private final Hook hook;
        private final Exchange ex = new Exchange(Instrument.ALL);
        private final List<Step> steps = new ArrayList<>();
        private final List<Event> journal = new ArrayList<>();
        private final List<List<Event>> batches = new ArrayList<>();
        private final List<Timed> commands = new ArrayList<>();
        private final List<Known> orders = new ArrayList<>();
        private final List<Known> conditionals = new ArrayList<>();
        private final List<Known> positions = new ArrayList<>();
        private final List<Known> deposits = new ArrayList<>();
        private long ts;
        private int publishNo;

        Runner(long seed, boolean fingerprints, Hook hook) {
            this.r = new Random(seed);
            this.fingerprints = fingerprints;
            this.hook = hook;
        }

        Flow run(int n) {
            for (Command c : setup()) {
                Step s = execute(c);
                if (!s.outcome().accepted()) {
                    throw new IllegalStateException("setup refused: " + c + " -> " + s.outcome().rejection());
                }
            }
            for (int i = 0; i < n; i++) {
                ts += r.nextInt(10) == 0 ? DAY * (1 + r.nextInt(3)) : r.nextInt(2_000);
                execute(next());
            }
            return new Flow(List.copyOf(steps), List.copyOf(journal), List.copyOf(batches), List.copyOf(commands), ex);
        }

        private Step execute(Command c) {
            hook.before(ex, c);
            String before = fingerprints ? ex.fingerprint() : null;
            Outcome o = ex.execute(c, ts);
            String after = fingerprints ? ex.fingerprint() : null;
            Step s = new Step(steps.size(), ts, c, o, before, after);
            steps.add(s);
            commands.add(new Timed(ts, c));
            journal.addAll(o.events());
            batches.add(o.events());
            remember(c, o);
            hook.after(ex, s);
            return s;
        }

        private void remember(Command c, Outcome o) {
            if (!o.accepted() || o.orderId() <= 0) {
                return;
            }
            switch (c) {
                case Command.PlaceOrder p -> orders.add(new Known(p.account(), o.orderId()));
                case Command.PlaceConditional p -> conditionals.add(new Known(p.account(), o.orderId()));
                case Command.OpenMargin p -> positions.add(new Known(p.account(), o.orderId()));
                case Command.OpenSavings p -> deposits.add(new Known(p.account(), o.orderId()));
                default -> { }
            }
        }

        private String key() {
            return r.nextInt(5) == 0 ? "k" + r.nextInt(8) : null;
        }

        private <T> T pick(List<T> list) {
            return list.get(r.nextInt(list.size()));
        }

        private long band(long centre, long width) {
            return centre - width + r.nextInt((int) (2 * width));
        }

        private Command next() {
            String a = pick(PEOPLE);
            String instrument = pick(Instrument.ALL).id();
            boolean fx = instrument.equals("AMBER-SPARK");
            long centre = centre(instrument);
            long width = fx ? centre / 7 : centre / 20; // FX swings wide (stop-outs), the rest crosses often
            Order.Side side = r.nextBoolean() ? Order.Side.BUY : Order.Side.SELL;
            int roll = r.nextInt(1000);
            if (roll < 80 && !orders.isEmpty()) {
                Known k = pick(orders);
                return new Command.CancelOrder(k.account(), k.id());
            }
            if (roll < 190) {
                return conditional(a, instrument, side, centre, width);
            }
            if (roll < 220 && !conditionals.isEmpty()) {
                Known k = pick(conditionals);
                return new Command.CancelConditional(k.account(), k.id());
            }
            if (roll < 290) {
                return new Command.OpenMargin(a, "AMBER-SPARK", side, 1 + r.nextInt(40), 1 + r.nextInt(4), key());
            }
            if (roll < 320 && !positions.isEmpty()) {
                Known k = pick(positions);
                return new Command.CloseMargin(k.account(), k.id());
            }
            if (roll < 345) {
                return new Command.OpenSavings(a, "SPARK", 1 + r.nextInt(5_000_000), r.nextInt(3_000), DAY, key());
            }
            if (roll < 360 && !deposits.isEmpty()) {
                Known k = pick(deposits);
                return new Command.CloseSavings(k.account(), k.id());
            }
            if (roll < 400) {
                return new Command.AccrueInterest();
            }
            if (roll < 420) {
                return new Command.SetTradingStatus(pick(HALTABLE), r.nextBoolean(), r.nextBoolean() ? "REPORT_NIGHT" : "OPEN");
            }
            if (roll < 435) {
                String bond = pick(BONDS);
                return new Command.Payout(bond, Event.PayoutKind.COUPON, ISSUERS.get(bond), 1_000 + r.nextInt(5_000));
            }
            if (roll < 438) {
                String bond = pick(BONDS);
                return new Command.DeclareDefault(bond, ISSUERS.get(bond));
            }
            if (roll < 440) {
                String bond = pick(BONDS);
                return new Command.Payout(bond, Event.PayoutKind.REDEMPTION, ISSUERS.get(bond), BOND_FACE);
            }
            if (roll < 455) {
                String stock = pick(STOCKS);
                return new Command.DividendExDate(stock, ISSUERS.get(stock), 50 + r.nextInt(500), ts + DAY, ts + 2 * DAY);
            }
            if (roll < 470) {
                return new Command.PayDividend(pick(STOCKS), r.nextInt(2_000));
            }
            if (roll < 480) {
                long nav = 50_000_000 + r.nextInt(50_000_000);
                return new Command.ChargeFundFee(FUND, FUND_CUSTODY, FUND_MANAGER, "SPARK", r.nextInt(20_000),
                        1 + r.nextInt(5), nav, nav + r.nextInt(1_000_000));
            }
            if (roll < 500 && !orders.isEmpty()) {
                Known k = pick(orders);
                return new Command.AnnotateOrder(k.account(), k.id(), pick(List.of("breakout", "news", "hunch")),
                        pick(List.of("calm", "storm")), pick(List.of("sure", "nervous")), r.nextInt(3) == 0 ? 0 : r.nextInt(100_000));
            }
            if (roll < 540) {
                return new Command.Publish(disclosure(a, side, centre));
            }
            Order.Type type = roll < 700 ? Order.Type.MARKET : Order.Type.LIMIT;
            long qty = 1 + r.nextInt(r.nextInt(20) == 0 ? 300 : 60); // now and then a big sweep
            return new Command.PlaceOrder(a, instrument, side, type, type == Order.Type.MARKET ? 0 : band(centre, width),
                    qty, key());
        }

        private Command conditional(String a, String instrument, Order.Side side, long centre, long width) {
            Conditional.Kind kind = Conditional.Kind.values()[r.nextInt(Conditional.Kind.values().length)];
            long trigger = band(centre, width);
            long activation = side == Order.Side.SELL
                    ? trigger + 1 + r.nextInt((int) width)
                    : Math.max(1, trigger - 1 - r.nextInt((int) width));
            long limit = r.nextInt(3) == 0 ? 0 : Math.max(1, trigger + (side == Order.Side.SELL ? -1 : 1) * r.nextInt(50));
            return new Command.PlaceConditional(a, instrument, kind, side, 1 + r.nextInt(20), trigger, limit, activation,
                    r.nextInt(100), r.nextInt(20) - 5, key());
        }

        private Event.Disclosure disclosure(String a, Order.Side side, long centre) {
            int n = ++publishNo;
            String stock = pick(STOCKS);
            return switch (r.nextInt(10)) {
                case 0 -> new Event.ConsensusPublished(ts, stock, n, ts + 3 * DAY, 1_000_000 + r.nextInt(1_000_000),
                        100_000 + r.nextInt(100_000), 100 + r.nextInt(200));
                case 1 -> new Event.EarningsReported(ts, stock, n, 1_000_000 + r.nextInt(1_000_000),
                        r.nextInt(400_000) - 100_000, r.nextInt(300) - 50, r.nextInt(500_000), r.nextInt(300_000),
                        r.nextInt(200), r.nextInt(300), 10_000, 100 + r.nextInt(200));
                case 2 -> new Event.DividendAnnounced(ts, stock, 50 + r.nextInt(500), ts + DAY);
                case 3 -> new Event.InsiderTradeDisclosed(ts, stock, "director-" + r.nextInt(3), "director", side,
                        1 + r.nextInt(100), centre(stock));
                case 4 -> new Event.RateDecisionScheduled(ts, n, ts + 2 * DAY, 800 + r.nextInt(800), 500 + r.nextInt(800));
                case 5 -> new Event.RateDecided(ts, n, 800 + r.nextInt(800), 800 + r.nextInt(800), 800 + r.nextInt(800),
                        500 + r.nextInt(800));
                case 6 -> new Event.MarketRegimeChanged(ts, r.nextBoolean() ? "STORM" : "CALM", 50 + r.nextInt(250));
                case 7 -> new Event.PaperPositionOpened(ts, n, a, "PAPER-" + r.nextInt(3), side, 1 + r.nextInt(10),
                        centre, ts, "paper-feed", key());
                case 8 -> new Event.PaperPositionClosed(ts, n, a, centre, ts);
                default -> new Event.DividendDeclared(ts, stock, 50 + r.nextInt(500), ts + DAY, ts + 2 * DAY, ts + 3 * DAY);
            };
        }
    }
}
