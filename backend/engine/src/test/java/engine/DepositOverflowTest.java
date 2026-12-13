package engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** A deposit that would push an asset's total past Long.MAX_VALUE is refused, so every later sum fits in a long. */
class DepositOverflowTest {

    private Exchange ex;

    @BeforeEach
    void setUp() {
        ex = new Exchange(Instrument.ALL);
        ex.execute(new Command.OpenAccount("a", "a"), 0);
        ex.execute(new Command.OpenAccount("b", "b"), 0);
    }

    private void assertRefusedUnchanged(Command.Deposit deposit) {
        String before = ex.fingerprint();
        Outcome out = ex.execute(deposit, 1);
        assertEquals(Rejection.INVALID_AMOUNT, out.rejection());
        assertTrue(out.events().isEmpty(), "no events");
        assertEquals(before, ex.fingerprint(), "state unchanged");
    }

    @Test
    void secondDepositPastMaxOnSameAccountIsRefused() {
        assertTrue(ex.execute(new Command.Deposit("a", "SPARK", Long.MAX_VALUE), 0).accepted());
        assertRefusedUnchanged(new Command.Deposit("a", "SPARK", 1));
        assertEquals(Long.MAX_VALUE, ex.ledger().totalOf("SPARK"));
    }

    @Test
    void depositsToDifferentAccountsCannotPassMaxTogether() {
        assertTrue(ex.execute(new Command.Deposit("a", "SPARK", Long.MAX_VALUE - 10), 0).accepted());
        assertRefusedUnchanged(new Command.Deposit("b", "SPARK", 11));
        assertEquals(Long.MAX_VALUE - 10, ex.ledger().totalOf("SPARK"));
    }

    @Test
    void depositReachingExactlyMaxIsAccepted() {
        assertTrue(ex.execute(new Command.Deposit("a", "SPARK", Long.MAX_VALUE - 10), 0).accepted());
        assertTrue(ex.execute(new Command.Deposit("b", "SPARK", 10), 0).accepted());
        assertEquals(Long.MAX_VALUE, ex.ledger().totalOf("SPARK"));
    }

    @Test
    void bankAccountObeysTheSameRule() {
        assertTrue(ex.execute(new Command.Deposit("a", "SPARK", Long.MAX_VALUE - 5), 0).accepted());
        assertRefusedUnchanged(new Command.Deposit(Ledger.BANK_ACCOUNT, "SPARK", 6));
        assertTrue(ex.execute(new Command.Deposit(Ledger.BANK_ACCOUNT, "SPARK", 5), 0).accepted());
        assertRefusedUnchanged(new Command.Deposit(Ledger.BANK_ACCOUNT, "SPARK", 1));
    }
}
