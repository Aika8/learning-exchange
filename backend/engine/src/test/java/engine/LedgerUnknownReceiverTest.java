package engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * A settle or transfer to an account that was never opened is refused before any money leaves the source, so the
 * asset's total never drops (intent 02, invariant 1).
 */
class LedgerUnknownReceiverTest {

    private static final String ASSET = "COIN";

    private Ledger ledger;

    @BeforeEach
    void setUp() {
        ledger = new Ledger();
        ledger.open("alice");
        ledger.deposit("alice", ASSET, 1_000);
        assertTrue(ledger.reserve("alice", ASSET, 400));
    }

    private void assertUnchanged() {
        assertEquals(600, ledger.available("alice", ASSET), "available");
        assertEquals(400, ledger.reserved("alice", ASSET), "reserved");
        assertEquals(1_000, ledger.totalOf(ASSET), "totalOf");
    }

    @Test
    void settleToUnopenedAccountThrowsAndMovesNothing() {
        assertThrows(IllegalStateException.class,
                () -> ledger.settleFromReserved("alice", "nobody", ASSET, 300));
        assertUnchanged();
    }

    @Test
    void transferToUnopenedAccountThrowsAndMovesNothing() {
        assertThrows(IllegalStateException.class,
                () -> ledger.transferAvailable("alice", "nobody", ASSET, 300));
        assertUnchanged();
    }
}
