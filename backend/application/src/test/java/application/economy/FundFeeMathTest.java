package application.economy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

class FundFeeMathTest {

    @Test
    void oneDayOfASmallFund() {
        assertEquals(5, Funds.feeFor(1_000_000, 20, 1));
    }

    @Test
    void largeFundOverALongGapIsExact() {
        assertEquals(2_000_000_000_000_000L, Funds.feeFor(1_000_000_000_000_000L, 200, 36_500));
    }

    @Test
    void feeThatDoesNotFitIsCappedNotThrown() {
        assertEquals(Long.MAX_VALUE, Funds.feeFor(Long.MAX_VALUE, 10_000, 36_500));
    }

    @Test
    void negativeNavPaysNothing() {
        assertEquals(0, Funds.feeFor(-1_000_000, 20, 10));
    }

    @Test
    void equalsTheOldFormulaWhereverItFitted() {
        Random rnd = new Random(20261215L);
        int compared = 0;
        for (int i = 0; i < 1_000; i++) {
            long nav = (long) (rnd.nextDouble() * 1_000_000_000_001L);
            long ter = rnd.nextInt(501);
            int days = 1 + rnd.nextInt(36_500);
            long product;
            try {
                product = Math.multiplyExact(Math.multiplyExact(nav, ter), (long) days);
            } catch (ArithmeticException wrapped) {
                continue; // the old formula wrapped here: that is the bug, there is nothing to equal
            }
            long old = product / 10_000 / 365;
            assertEquals(old, Funds.feeFor(nav, ter, days), () -> nav + " " + ter + " " + days);
            compared++;
        }
        assertTrue(compared > 900, "compared only " + compared);
    }
}
