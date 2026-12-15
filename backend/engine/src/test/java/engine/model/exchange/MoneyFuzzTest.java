package engine.model.exchange;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import engine.Accounts;
import engine.Command;
import engine.Event;
import engine.Exchange;
import engine.Instrument;
import engine.Ledger;
import engine.Outcome;
import engine.Rejection;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * LE-128. Like {@code TradingFuzzTest}, for money and corporate-action commands: each generated command breaks
 * exactly one rule of an otherwise valid one (a null required field, a negative amount/perUnit/taxBps/days, an
 * unknown account/instrument/deposit, another owner's deposit) and must be refused: no exception, no event, the
 * fingerprint unchanged. Amounts stay below 10^12 (huge deposits are LE-114's).
 */
class MoneyFuzzTest {

    private static final String BOND = "GBND-SPARK";
    private static final String STOCK = "FORGE-SPARK";
    private static final String BOND_ISSUER = "issuer-gbnd";
    private static final String STOCK_ISSUER = "issuer-forge";
    private static final String CUSTODY = "fund-idx";
    private static final String MANAGER = "manager-idx";
    private static final long FAR = 1_000_000_000L; // a record date no fuzz step reaches
    private static final int COMMANDS = 2_000;
    /** Invalid where a value must be positive. */
    private static final long[] NOT_POSITIVE = {0, -1, -50_000, -999_999_999_999L, Long.MIN_VALUE};
    /** Invalid where zero is allowed. */
    private static final long[] NEGATIVE = {-1, -50_000, -999_999_999_999L, Long.MIN_VALUE};
    private static final int[] NEGATIVE_DAYS = {0, -1, -365, Integer.MIN_VALUE};
    private static final long[] UNKNOWN_IDS = {999_999, 0, -1, Long.MIN_VALUE, Long.MAX_VALUE};

    /** alice and bob hold coins, bonds and shares; alice has a savings deposit; a dividend waits to be paid. */
    private static final class World {
        final Exchange ex = new Exchange(Instrument.ALL);
        long ts;
        final long aliceDeposit;
        final String aliceSavingsSub;

        World() {
            for (String a : List.of("alice", "bob", BOND_ISSUER, STOCK_ISSUER, CUSTODY)) {
                ok(new Command.OpenAccount(a, a));
                ok(new Command.Deposit(a, "SPARK", 100_000_000));
            }
            for (String a : List.of("alice", "bob")) {
                ok(new Command.Deposit(a, "GBND", 20));
                ok(new Command.Deposit(a, "FORGE", 50));
            }
            aliceDeposit = ok(new Command.OpenSavings("alice", "SPARK", 10_000, 500, 1_000)).orderId();
            aliceSavingsSub = Accounts.savingsAccount("alice", aliceDeposit);
            assertTrue(ex.hasAccount(aliceSavingsSub), "the deposit's sub-account exists: " + aliceSavingsSub);
            ok(new Command.DividendExDate(STOCK, STOCK_ISSUER, 10, FAR, FAR + 1));
        }

        Outcome ok(Command c) {
            Outcome o = ex.execute(c, ++ts);
            assertTrue(o.accepted(), c + " → " + o.rejection());
            return o;
        }
    }

    /** One valid command of a kind, and the ways to break exactly one of its rules. */
    private record Kind(String name, Command valid, List<Function<Random, Command>> breaks) {}

    private static List<Kind> kinds(World w) {
        List<Kind> kinds = new ArrayList<>();

        Command.Deposit d = new Command.Deposit("alice", "SPARK", 1_000);
        kinds.add(new Kind("Deposit", d, List.of(
                r -> new Command.Deposit(badAccount(r), d.asset(), d.amount()),
                r -> new Command.Deposit(d.account(), null, d.amount()),
                r -> new Command.Deposit(d.account(), d.asset(), pick(r, NOT_POSITIVE)))));

        Command.OpenSavings os = new Command.OpenSavings("alice", "SPARK", 1_000, 500, 1_000);
        kinds.add(new Kind("OpenSavings", os, List.of(
                r -> new Command.OpenSavings(r.nextInt(3) == 0 ? w.aliceSavingsSub : badAccount(r), os.asset(),
                        os.amount(), os.rateBps(), os.dayMillis()),
                r -> new Command.OpenSavings(os.account(), null, os.amount(), os.rateBps(), os.dayMillis()),
                r -> new Command.OpenSavings(os.account(), os.asset(), pick(r, NOT_POSITIVE), os.rateBps(), os.dayMillis()),
                r -> new Command.OpenSavings(os.account(), os.asset(), os.amount(), pick(r, NEGATIVE), os.dayMillis()),
                r -> new Command.OpenSavings(os.account(), os.asset(), os.amount(), os.rateBps(), pick(r, NOT_POSITIVE)))));

        Command.CloseSavings cs = new Command.CloseSavings("alice", w.aliceDeposit);
        kinds.add(new Kind("CloseSavings", cs, List.of(
                r -> new Command.CloseSavings(badAccount(r), cs.depositId()),
                r -> new Command.CloseSavings("bob", cs.depositId()),
                r -> new Command.CloseSavings(cs.account(), pick(r, UNKNOWN_IDS)))));

        Command.SetTradingStatus st = new Command.SetTradingStatus(BOND, false, "TEST");
        kinds.add(new Kind("SetTradingStatus", st, List.of(
                r -> new Command.SetTradingStatus(badInstrument(r), st.open(), st.reason()))));

        Command.Payout p = new Command.Payout(BOND, Event.PayoutKind.COUPON, BOND_ISSUER, 100);
        kinds.add(new Kind("Payout", p, List.of(
                r -> new Command.Payout(badInstrument(r), p.kind(), p.issuer(), p.perUnit()),
                r -> new Command.Payout(p.instrument(), null, p.issuer(), p.perUnit()),
                r -> new Command.Payout(p.instrument(), p.kind(), badAccount(r), p.perUnit()),
                r -> new Command.Payout(p.instrument(), p.kind(), p.issuer(), pick(r, NEGATIVE)))));

        Command.DeclareDefault dd = new Command.DeclareDefault(BOND, BOND_ISSUER);
        kinds.add(new Kind("DeclareDefault", dd, List.of(
                r -> new Command.DeclareDefault(badInstrument(r), dd.issuer()),
                r -> new Command.DeclareDefault(dd.instrument(), badAccount(r)))));

        Command.DividendExDate ex = new Command.DividendExDate(STOCK, STOCK_ISSUER, 10, FAR, FAR + 1);
        kinds.add(new Kind("DividendExDate", ex, List.of(
                r -> new Command.DividendExDate(badInstrument(r), ex.issuer(), ex.perShare(), ex.recordDate(), ex.payDate()),
                r -> new Command.DividendExDate(ex.instrument(), badAccount(r), ex.perShare(), ex.recordDate(), ex.payDate()),
                r -> new Command.DividendExDate(ex.instrument(), ex.issuer(), pick(r, NOT_POSITIVE), ex.recordDate(),
                        ex.payDate()))));

        Command.PayDividend pd = new Command.PayDividend(STOCK, 1_000);
        kinds.add(new Kind("PayDividend", pd, List.of(
                r -> new Command.PayDividend(badInstrument(r), pd.taxBps()),
                r -> new Command.PayDividend(pd.instrument(), pick(r, NEGATIVE)))));

        Command.ChargeFundFee ff = new Command.ChargeFundFee("IDX", CUSTODY, MANAGER, "SPARK", 100, 1, 0, 0);
        kinds.add(new Kind("ChargeFundFee", ff, List.of(
                r -> new Command.ChargeFundFee(ff.fund(), badAccount(r), ff.manager(), ff.asset(), ff.amount(), ff.days(),
                        ff.nav(), ff.basketValue()),
                r -> new Command.ChargeFundFee(ff.fund(), ff.custody(), null, ff.asset(), ff.amount(), ff.days(),
                        ff.nav(), ff.basketValue()),
                r -> new Command.ChargeFundFee(ff.fund(), ff.custody(), ff.manager(), null, ff.amount(), ff.days(),
                        ff.nav(), ff.basketValue()),
                r -> new Command.ChargeFundFee(ff.fund(), ff.custody(), ff.manager(), ff.asset(), pick(r, NEGATIVE),
                        ff.days(), ff.nav(), ff.basketValue()),
                r -> new Command.ChargeFundFee(ff.fund(), ff.custody(), ff.manager(), ff.asset(), ff.amount(),
                        NEGATIVE_DAYS[r.nextInt(NEGATIVE_DAYS.length)], ff.nav(), ff.basketValue()))));
        return kinds;
    }

    private static long pick(Random r, long[] values) {
        return values[r.nextInt(values.length)];
    }

    private static String badAccount(Random r) {
        return r.nextBoolean() ? null : "nobody";
    }

    private static String badInstrument(Random r) {
        return r.nextBoolean() ? null : "NOPE-SPARK";
    }

    /** The fuzz would prove nothing if the unbroken commands were refused too. */
    @Test
    void theUnbrokenCommandsAreAccepted() {
        for (Kind k : kinds(new World())) {
            World fresh = new World();
            Outcome o = fresh.ex.execute(k.valid(), ++fresh.ts);
            assertTrue(o.accepted(), k.name() + " " + k.valid() + " → " + o.rejection());
            assertFalse(o.events().isEmpty(), k.name() + " journals something when valid");
        }
    }

    @Test
    void malformedCommandsAreRefusedWithoutATrace() {
        World w = new World();
        List<Kind> kinds = kinds(w);
        Random r = new Random(128);
        Map<Rejection, Integer> seen = new EnumMap<>(Rejection.class);
        for (int n = 0; n < COMMANDS; n++) {
            Kind k = kinds.get(r.nextInt(kinds.size()));
            Command c = k.breaks().get(r.nextInt(k.breaks().size())).apply(r);
            String before = w.ex.fingerprint();
            long ts = ++w.ts;
            Outcome o = assertDoesNotThrow(() -> w.ex.execute(c, ts), "#" + n + " threw: " + c);
            String where = "#" + n + " " + c + " → " + o.rejection();
            assertFalse(o.accepted(), "accepted: " + where + ", events " + o.events());
            assertNotNull(o.rejection(), where);
            assertTrue(o.events().isEmpty(), "journalled on refusal: " + where);
            assertEquals(before, w.ex.fingerprint(), "state changed on refusal: " + where);
            seen.merge(o.rejection(), 1, Integer::sum);
        }
        System.out.println("MoneyFuzzTest rejections over " + COMMANDS + " commands: " + seen);
    }

    /** Known finding: the ledger's map threw a NullPointerException on a fee in no asset. */
    @Test
    void aFundFeeWithoutAnAssetIsAnInvalidAmount() {
        World w = new World();
        Outcome o = w.ex.execute(new Command.ChargeFundFee("IDX", CUSTODY, MANAGER, null, 100, 1, 0, 0), ++w.ts);
        assertEquals(Rejection.INVALID_AMOUNT, o.rejection());
    }

    /** Known finding: a payout of no kind was accepted and journalled. */
    @Test
    void aPayoutWithoutAKindIsAnInvalidAmount() {
        World w = new World();
        Outcome o = w.ex.execute(new Command.Payout(BOND, null, BOND_ISSUER, 100), ++w.ts);
        assertEquals(Rejection.INVALID_AMOUNT, o.rejection());
    }

    /** Found by the fuzz: a default by an issuer the exchange does not know was accepted and journalled. */
    @Test
    void aDefaultByAnUnknownIssuerIsAnInvalidAmount() {
        World w = new World();
        Outcome o = w.ex.execute(new Command.DeclareDefault(BOND, "nobody"), ++w.ts);
        assertEquals(Rejection.INVALID_AMOUNT, o.rejection());
    }

    /** Found by the fuzz: a fee to no manager opened a ledger account named null. */
    @Test
    void aFundFeeWithoutAManagerIsAnInvalidAmount() {
        World w = new World();
        String before = w.ex.fingerprint();
        Outcome o = w.ex.execute(new Command.ChargeFundFee("IDX", CUSTODY, null, "SPARK", 100, 1, 0, 0), ++w.ts);
        assertEquals(Rejection.INVALID_AMOUNT, o.rejection());
        assertEquals(before, w.ex.fingerprint());
    }
}
