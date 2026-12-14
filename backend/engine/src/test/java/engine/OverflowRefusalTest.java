package engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Arithmetic near Long.MAX_VALUE never pays a wrong amount and never throws: the engine either computes the exact
 * result or refuses with a named code before any event or state change.
 */
class OverflowRefusalTest {

    private static final String ISSUER = "issuer-silk";
    private Exchange ex;
    private List<Event> journal;
    private long ts;

    private Outcome ok(Command c) {
        Outcome o = ex.execute(c, ++ts);
        assertTrue(o.accepted(), () -> c + " -> " + o.rejection());
        journal.addAll(o.events());
        return o;
    }

    /** The exact tax: floor(amount × taxBps / 10 000), computed without any overflow. */
    private static long exactTax(long amount, long taxBps) {
        return BigInteger.valueOf(amount).multiply(BigInteger.valueOf(taxBps))
                .divide(BigInteger.valueOf(10_000)).longValueExact();
    }

    /** One holder with {@code units} SILK, an issuer that can pay {@code units × perShare}; dividend fixed. */
    private void fixDividend(long units, long perShare) {
        ex = new Exchange(Instrument.ALL);
        journal = new ArrayList<>();
        ts = 0;
        for (String a : List.of("a", ISSUER)) {
            ok(new Command.OpenAccount(a, a));
        }
        ok(new Command.Deposit("a", "SILK", units));
        ok(new Command.Deposit(ISSUER, "SPARK", Math.multiplyExact(units, perShare)));
        ok(new Command.DividendExDate("SILK-SPARK", ISSUER, perShare, ts + 10, ts + 20));
    }

    private void assertPaysExactTax(long units, long perShare, long taxBps) {
        fixDividend(units, perShare);
        long amount = units * perShare;
        long tax = exactTax(amount, taxBps);
        Outcome pay = ok(new Command.PayDividend("SILK-SPARK", taxBps));
        assertEquals(new Event.DividendPaid(ts, "SILK-SPARK", "a", units, amount, tax), pay.events().getLast());
        assertEquals(amount - tax, ex.ledger().available("a", "SPARK"));
        assertEquals(tax, ex.ledger().available(Ledger.TAX_ACCOUNT, "SPARK"));
        assertEquals(0, ex.ledger().available(ISSUER, "SPARK"));
        assertEquals(ex.fingerprint(), Exchange.replay(Instrument.ALL, journal).fingerprint());
    }

    @Test
    void dividendTaxOnAnAmountWhoseProductWithTaxBpsOverflowsIsExact() {
        // amount = 10^16 minor units: amount × 900 = 9·10^18 still fits in a long, amount × 1 500 does not
        assertPaysExactTax(10_000_000_000L, 1_000_000L, 1_500);
    }

    @Test
    void dividendTaxNearLongMaxIsExactForEveryTaxRate() {
        long units = Long.MAX_VALUE / 7;
        for (long taxBps : new long[] {1, 3_333, 9_999, 10_000}) {
            assertPaysExactTax(units, 7, taxBps);
        }
    }

    @Test
    void zeroTaxPaysTheWholeAmount() {
        assertPaysExactTax(Long.MAX_VALUE / 3, 3, 0);
    }
}
