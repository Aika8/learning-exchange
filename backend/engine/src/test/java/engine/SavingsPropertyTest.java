package engine;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;
import net.jqwik.api.constraints.Size;

/**
 * Savings deposits (DECISIONS.md, M2a "Deposits"): daily compound interest {@code floor(balance × rate / 365)},
 * and any way of batching the accrual commands pays the same money, to the minor unit.
 */
class SavingsPropertyTest {

    private static final long DAY = 5_000;
    private static final long BANK = 1_000_000_000_000_000L;
    private static final long WALLET = 10_000_000_000L;

    private static Exchange exchange() {
        Exchange ex = new Exchange(Instrument.ALL);
        ex.execute(new Command.Deposit(Ledger.BANK_ACCOUNT, "SPARK", BANK), 0);
        ex.execute(new Command.OpenAccount("aika", "aika"), 0);
        ex.execute(new Command.Deposit("aika", "SPARK", WALLET), 0);
        return ex;
    }

    private static long balance(Exchange ex, long id) {
        return ex.deposit(id).orElseThrow().balance();
    }

    @Property(tries = 300)
    void batchingTheDaysNeverChangesTheMoney(@ForAll @LongRange(min = 1, max = 1_000_000_000) long amount,
                                             @ForAll @IntRange(min = 0, max = 10_000) int rateBps,
                                             @ForAll @IntRange(min = 1, max = 400) int days,
                                             @ForAll @LongRange(min = 0, max = 100_000) long opened,
                                             @ForAll @Size(max = 40) List<@IntRange(min = 0, max = Integer.MAX_VALUE) Integer> times) {
        long end = opened + days * DAY;
        Exchange batched = exchange();
        Exchange once = exchange();
        long a = batched.execute(new Command.OpenSavings("aika", "SPARK", amount, rateBps, DAY), opened).orderId();
        long b = once.execute(new Command.OpenSavings("aika", "SPARK", amount, rateBps, DAY), opened).orderId();

        List<Long> accrualTimes = times.stream().map(t -> opened + t % (days * DAY + 1)).sorted().toList();
        for (long t : accrualTimes) {
            batched.execute(new Command.AccrueInterest(), t);
        }
        batched.execute(new Command.AccrueInterest(), end);
        once.execute(new Command.AccrueInterest(), end);

        long plain = amount;
        for (int day = 0; day < days; day++) {
            plain += plain * rateBps / 3_650_000;
        }
        assertEquals(balance(once, b), balance(batched, a), "batched vs once");
        assertEquals(plain, balance(once, b), "once vs plain loop");
    }

    @Property(tries = 300)
    void aZeroRateNeverPays(@ForAll @LongRange(min = 1, max = 1_000_000_000) long amount,
                            @ForAll @Size(min = 1, max = 20) List<@IntRange(min = 0, max = 2_000_000) Integer> times) {
        Exchange ex = exchange();
        long id = ex.execute(new Command.OpenSavings("aika", "SPARK", amount, 0, DAY), 0).orderId();

        for (long t : times.stream().map(Integer::longValue).sorted().toList()) {
            assertEquals(List.of(), ex.execute(new Command.AccrueInterest(), t).events(), "at " + t);
        }
        assertEquals(amount, balance(ex, id));
    }

    @Property(tries = 300)
    void aDayIsPaidOnlyWhenItIsWhole(@ForAll @LongRange(min = 1, max = 1_000_000_000) long amount,
                                     @ForAll @IntRange(min = 1, max = 10_000) int rateBps,
                                     @ForAll @LongRange(min = 0, max = 100_000) long opened) {
        Exchange ex = exchange();
        long id = ex.execute(new Command.OpenSavings("aika", "SPARK", amount, rateBps, DAY), opened).orderId();

        assertEquals(List.of(), ex.execute(new Command.AccrueInterest(), opened + DAY - 1).events());
        assertEquals(amount, balance(ex, id), "nothing before the day is whole");

        long interest = amount * rateBps / 3_650_000;
        List<Event> events = ex.execute(new Command.AccrueInterest(), opened + DAY).events();
        if (interest == 0) {
            assertEquals(List.of(), events);
        } else {
            assertEquals(List.of(new Event.InterestAccrued(opened + DAY, id, "aika", interest, 1, amount + interest)),
                    events);
        }
        assertEquals(amount + interest, balance(ex, id), "exactly one day");
    }

    @Property(tries = 300)
    void closingPaysPrincipalPlusAccruedInterestAndNothingAfter(
            @ForAll @LongRange(min = 1, max = 1_000_000_000) long amount,
            @ForAll @IntRange(min = 0, max = 10_000) int rateBps,
            @ForAll @Size(max = 20) List<@IntRange(min = 0, max = 2_000_000) Integer> before,
            @ForAll @IntRange(min = 0, max = 2_000_000) int closeAt,
            @ForAll @Size(max = 10) List<@IntRange(min = 0, max = 2_000_000) Integer> after) {
        Exchange ex = exchange();
        long id = ex.execute(new Command.OpenSavings("aika", "SPARK", amount, rateBps, DAY), 0).orderId();
        long accrued = 0;
        for (long t : before.stream().map(Integer::longValue).filter(t -> t <= closeAt).sorted().toList()) {
            for (Event e : ex.execute(new Command.AccrueInterest(), t).events()) {
                accrued += ((Event.InterestAccrued) e).amount();
            }
        }

        Outcome closed = ex.execute(new Command.CloseSavings("aika", id), closeAt);
        long payout = ((Event.SavingsClosed) closed.events().getFirst()).payout();
        assertEquals(amount + accrued, payout);
        long wallet = ex.ledger().available("aika", "SPARK");
        assertEquals(WALLET - amount + payout, wallet);

        for (long t : after.stream().map(i -> closeAt + (long) i).sorted().toList()) {
            assertEquals(List.of(), ex.execute(new Command.AccrueInterest(), t).events(), "at " + t);
        }
        assertEquals(wallet, ex.ledger().available("aika", "SPARK"));
        assertEquals(payout, balance(ex, id));
    }

    @Property(tries = 300)
    void anInvalidDepositIsRefusedAndChangesNothing(@ForAll @IntRange(min = 0, max = 2) int which,
                                                    @ForAll @LongRange(min = 1, max = 1_000_000_000) long amount,
                                                    @ForAll @IntRange(min = 0, max = 10_000) int rateBps,
                                                    @ForAll @IntRange(min = 10_001, max = Integer.MAX_VALUE) int badRate) {
        Command.OpenSavings bad = switch (which) {
            case 0 -> new Command.OpenSavings("aika", "SPARK", amount, badRate, DAY);
            case 1 -> new Command.OpenSavings("aika", "SPARK", amount, rateBps, 0);
            default -> new Command.OpenSavings("aika", "SPARK", 0, rateBps, DAY);
        };
        Exchange ex = exchange();
        String before = ex.fingerprint();

        Outcome o = ex.execute(bad, 0);

        assertEquals(Rejection.INVALID_AMOUNT, o.rejection());
        assertEquals(List.of(), o.events());
        assertEquals(before, ex.fingerprint());
        assertEquals(List.of(), ex.savingsOf("aika"));
    }
}
