package engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * Interest and dividend tax on legal but big amounts (totals below {@code Long.MAX_VALUE}): the intermediate product
 * {@code amount × bps} may not fit in a {@code long}, the result does, so it must be exact and must not throw.
 */
class BigBalanceInterestTest {

    private static final long DAY = 1_000;
    private static final long BIG = 1_000_000_000_000_000L; // 10^15

    private final Exchange ex = new Exchange(Instrument.ALL);
    private final List<Event> journal = new ArrayList<>();
    private long ts;

    private Outcome ok(Command c, long at) {
        ts = at;
        Outcome o = ex.execute(c, at);
        assertTrue(o.accepted(), () -> c + " -> " + o.rejection());
        journal.addAll(o.events());
        return o;
    }

    private Outcome ok(Command c) {
        return ok(c, ts + 1);
    }

    private static long floorMulDiv(long a, long b, long c) {
        return BigInteger.valueOf(a).multiply(BigInteger.valueOf(b)).divide(BigInteger.valueOf(c)).longValueExact();
    }

    @Test
    void interestOnA10To15DepositAt10000BpsIsExact() {
        ok(new Command.Deposit(Ledger.BANK_ACCOUNT, "SPARK", 10 * BIG), 0);
        ok(new Command.OpenAccount("aika", "aika"), 0);
        ok(new Command.Deposit("aika", "SPARK", BIG), 0);
        long total = ex.ledger().totalOf("SPARK");
        long id = ok(new Command.OpenSavings("aika", "SPARK", BIG, 10_000, DAY), 0).orderId();

        ok(new Command.AccrueInterest(), DAY);

        long interest = floorMulDiv(BIG, 10_000, 3_650_000);
        assertEquals(BIG + interest, ex.deposit(id).orElseThrow().balance());
        assertEquals(total, ex.ledger().totalOf("SPARK"), "interest moved from the bank, nothing created");
        assertEquals(ex.fingerprint(), Exchange.replay(Instrument.ALL, journal).fingerprint());
    }

    @Test
    void dividendTaxOnA10To15GrossAt10000BpsIsTheWholeGross() {
        String issuer = "issuer-silk";
        for (String a : List.of("a", issuer)) {
            ok(new Command.OpenAccount(a, a));
        }
        ok(new Command.Deposit("a", "SILK", BIG));
        ok(new Command.Deposit(issuer, "SPARK", BIG));
        long total = ex.ledger().totalOf("SPARK");
        ok(new Command.DividendExDate("SILK-SPARK", issuer, 1, ts + 10, ts + 20));
        long before = ex.ledger().available("a", "SPARK");

        Outcome pay = ok(new Command.PayDividend("SILK-SPARK", 10_000));

        Event.DividendPaid paid = (Event.DividendPaid) pay.events().getLast();
        assertEquals(BIG, paid.gross());
        assertEquals(floorMulDiv(BIG, 10_000, 10_000), paid.tax());
        assertEquals(BIG, paid.tax(), "at 100% the tax is the whole gross");
        assertEquals(before, ex.ledger().available("a", "SPARK"), "nothing left for the holder");
        assertEquals(BIG, ex.ledger().available(Ledger.TAX_ACCOUNT, "SPARK"));
        assertEquals(0, ex.ledger().available(issuer, "SPARK"));
        assertEquals(total, ex.ledger().totalOf("SPARK"), "money is conserved");
        assertEquals(ex.fingerprint(), Exchange.replay(Instrument.ALL, journal).fingerprint());
    }

    @Test
    void mulDivIsTheExactFloorWheneverTheResultFits() {
        Random r = new Random(116);
        for (int i = 0; i < 20_000; i++) {
            long a = (r.nextLong() >>> 1) >>> r.nextInt(63);
            long b = (r.nextLong() >>> 1) >>> r.nextInt(63);
            long c = Math.max(1, (r.nextLong() >>> 1) >>> r.nextInt(63));
            BigInteger exact = BigInteger.valueOf(a).multiply(BigInteger.valueOf(b)).divide(BigInteger.valueOf(c));
            if (exact.bitLength() < 64) {
                assertEquals(exact.longValueExact(), Exchange.mulDiv(a, b, c), a + " * " + b + " / " + c);
            } else {
                assertThrows(ArithmeticException.class, () -> Exchange.mulDiv(a, b, c), a + " * " + b + " / " + c);
            }
        }
        assertEquals(Long.MAX_VALUE, Exchange.mulDiv(Long.MAX_VALUE, Long.MAX_VALUE, Long.MAX_VALUE));
        assertEquals(-2, Exchange.mulDiv(-3, 1, 2), "small products keep floor rounding");
    }
}
