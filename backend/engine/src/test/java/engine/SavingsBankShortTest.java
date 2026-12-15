package engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * A bank that cannot pay a deposit's interest skips it and keeps its last accrual time: the interest is delayed,
 * never lost and never invented, and a deposit the bank cannot pay does not block one it can.
 */
class SavingsBankShortTest {

    private static final long PRINCIPAL = 1_000_000;
    private static final long RATE_BPS = 1_000; // 10 %: 273 a day on PRINCIPAL, more than a poor bank holds
    private static final long DAY = 1;

    /** One exchange and everything ever deposited into it, so money conservation can be checked after every step. */
    private static final class Venue {
        final Exchange ex = new Exchange(Instrument.ALL);
        final List<Event> journal = new ArrayList<>();
        long deposited;

        Outcome run(Command c, long ts) {
            Outcome o = ex.execute(c, ts);
            assertTrue(o.accepted(), () -> c + " rejected: " + o);
            journal.addAll(o.events());
            if (c instanceof Command.Deposit d) {
                deposited += d.amount();
            }
            assertEquals(deposited, ex.ledger().totalOf("SPARK"), "SPARK conserved after " + c);
            return o;
        }

        long openDeposit(String account, long amount, long ts) {
            run(new Command.OpenAccount(account, account), ts);
            run(new Command.Deposit(account, "SPARK", amount), ts);
            return run(new Command.OpenSavings(account, "SPARK", amount, RATE_BPS, DAY), ts).orderId();
        }

        long balance(long depositId) {
            return ex.deposit(depositId).orElseThrow().balance();
        }
    }

    @Test
    void aDryBankDelaysInterestAndPaysExactlyWhatARichTwinPaidOnceFunded() {
        Venue poor = new Venue();
        Venue rich = new Venue();
        poor.run(new Command.Deposit(Ledger.BANK_ACCOUNT, "SPARK", 1), 0);
        rich.run(new Command.Deposit(Ledger.BANK_ACCOUNT, "SPARK", 1_000_000_000), 0);
        long poorId = poor.openDeposit("saver", PRINCIPAL, 0);
        long richId = rich.openDeposit("saver", PRINCIPAL, 0);

        for (long day = 1; day <= 30; day++) {
            Outcome p = poor.run(new Command.AccrueInterest(), day * DAY);
            Outcome r = rich.run(new Command.AccrueInterest(), day * DAY);
            assertTrue(p.events().isEmpty(), "a dry bank journals no interest on day " + day);
            assertEquals(1, r.events().size(), "a rich bank pays every day, day " + day);
        }
        assertEquals(PRINCIPAL, poor.balance(poorId));
        assertTrue(rich.balance(richId) > PRINCIPAL);

        poor.run(new Command.Deposit(Ledger.BANK_ACCOUNT, "SPARK", 1_000_000_000), 30 * DAY);
        Outcome late = poor.run(new Command.AccrueInterest(), 30 * DAY);

        assertEquals(1, late.events().size());
        Event.InterestAccrued e = (Event.InterestAccrued) late.events().getFirst();
        assertEquals(30, e.days());
        assertEquals(rich.balance(richId) - PRINCIPAL, e.amount());
        assertEquals(rich.balance(richId), poor.balance(poorId));
        assertEquals(poor.ex.fingerprint(), Exchange.replay(Instrument.ALL, poor.journal).fingerprint());
        assertEquals(rich.ex.fingerprint(), Exchange.replay(Instrument.ALL, rich.journal).fingerprint());
    }

    @Test
    void aDepositTheBankCannotPayDoesNotBlockOneItCan() {
        Venue v = new Venue();
        v.run(new Command.Deposit(Ledger.BANK_ACCOUNT, "SPARK", 1_000), 0);
        long bigId = v.openDeposit("big", 1_000 * PRINCIPAL, 0);   // 273 972 a day: more than the bank holds
        long smallId = v.openDeposit("small", PRINCIPAL, 0);      // 273 a day: the bank can pay it

        Outcome o = v.run(new Command.AccrueInterest(), DAY);

        assertEquals(1, o.events().size());
        Event.InterestAccrued e = (Event.InterestAccrued) o.events().getFirst();
        assertEquals(smallId, e.depositId());
        assertEquals(273, e.amount());
        assertEquals(PRINCIPAL + 273, v.balance(smallId));
        assertEquals(1_000 * PRINCIPAL, v.balance(bigId));
        assertEquals(1_000 - 273, v.ex.ledger().available(Ledger.BANK_ACCOUNT, "SPARK"));
        assertEquals(v.ex.fingerprint(), Exchange.replay(Instrument.ALL, v.journal).fingerprint());
    }
}
