package engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** AccrueInterest on a huge or long-compounding deposit never throws, and the other deposits still accrue. */
class SavingsOverflowTest {

    private Exchange ex;
    private final List<Event> journal = new ArrayList<>();

    @BeforeEach
    void setUp() {
        ex = new Exchange(Instrument.ALL);
        run(new Command.Deposit(Ledger.BANK_ACCOUNT, "SPARK", 100_000_000_000_000_000L), 0);
        for (String a : List.of("big", "long", "small")) {
            run(new Command.OpenAccount(a, a), 0);
        }
    }

    private Outcome run(Command c, long ts) {
        Outcome o = ex.execute(c, ts);
        if (o.accepted()) {
            journal.addAll(o.events());
        }
        return o;
    }

    @Test
    void aHugeDepositAccruesExactlyInsteadOfThrowing() {
        run(new Command.Deposit("big", "SPARK", 1_000_000_000_000_000L), 0);
        long id = run(new Command.OpenSavings("big", "SPARK", 1_000_000_000_000_000L, 10_000, 1), 0).orderId();

        Outcome o = run(new Command.AccrueInterest(), 1);

        assertTrue(o.accepted());
        assertEquals(1, o.events().size());
        Event.InterestAccrued e = (Event.InterestAccrued) o.events().getFirst();
        assertEquals(id, e.depositId());
        assertEquals(2_739_726_027_397L, e.amount());
        assertEquals(ex.fingerprint(), Exchange.replay(Instrument.ALL, journal).fingerprint());
    }

    @Test
    void aDepositPastLongMaxIsSkippedAndTheOthersStillAccrue() {
        run(new Command.Deposit("long", "SPARK", 1_000_000), 0);
        run(new Command.Deposit("small", "SPARK", 1_000_000), 0);
        long longId = run(new Command.OpenSavings("long", "SPARK", 1_000_000, 10_000, 1), 0).orderId();
        long smallId = run(new Command.OpenSavings("small", "SPARK", 1_000_000, 1_400, 1), 0).orderId();

        Outcome o = run(new Command.AccrueInterest(), 36_500);

        assertTrue(o.accepted());
        assertEquals(1, o.events().size());
        Event.InterestAccrued e = (Event.InterestAccrued) o.events().getFirst();
        assertEquals(smallId, e.depositId());
        assertEquals("small", e.account());
        assertEquals(1_000_000, ex.deposit(longId).orElseThrow().balance());
        assertTrue(ex.deposit(smallId).orElseThrow().balance() > 1_000_000);
        assertEquals(ex.fingerprint(), Exchange.replay(Instrument.ALL, journal).fingerprint());
    }

    @Test
    void aSkippedDepositKeepsItsLastAccrualTime() {
        // Only the overflowing deposit is open, so AccrueInterest emits nothing and nothing is journaled:
        // replay can match live only if the skip left lastAccrualTs where it was.
        run(new Command.Deposit("long", "SPARK", 1_000_000), 0);
        long longId = run(new Command.OpenSavings("long", "SPARK", 1_000_000, 10_000, 1), 0).orderId();

        Outcome o = run(new Command.AccrueInterest(), 36_500);

        assertTrue(o.accepted());
        assertTrue(o.events().isEmpty());
        assertEquals(1_000_000, ex.deposit(longId).orElseThrow().balance());
        assertEquals(ex.fingerprint(), Exchange.replay(Instrument.ALL, journal).fingerprint());
    }
}
