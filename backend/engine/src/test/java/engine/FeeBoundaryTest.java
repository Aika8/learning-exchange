package engine;

import static engine.Order.Side.BUY;
import static engine.Order.Side.SELL;
import static engine.Order.Type.LIMIT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Fee rounding at the edges (LE-113): {@link Instrument#fee} rounds down, the buyer reserves notional + fee
 * ({@code Exchange.placeInto}) and each trade charges both sides on its own notional ({@code Exchange.settle}).
 * Every case uses its own test instrument T-SPARK and exact minor-unit numbers; every trade leaves the total SPARK
 * over all accounts unchanged.
 */
class FeeBoundaryTest {

    private static final String I = "T-SPARK";
    private static final long BUYER_SPARK = 1_000_000;

    private Exchange ex;
    private long sparkTotal;

    @Test
    void tenBpsChargesNothingBelowOneThousandNotional() {
        market(10);

        Event.TradeExecuted t = trade(999, 1);

        assertEquals(0, t.buyerFee());
        assertEquals(0, t.sellerFee());
        assertEquals(BUYER_SPARK - 999, ex.ledger().available("buyer", "SPARK"));
        assertEquals(999, ex.ledger().available("seller", "SPARK"));
        assertEquals(0, fees());
        assertSparkUnchanged();
    }

    @Test
    void tenBpsChargesOneToEachSideAtOneThousandNotional() {
        market(10);

        Event.TradeExecuted t = trade(1_000, 1);

        assertEquals(1, t.buyerFee());
        assertEquals(1, t.sellerFee());
        assertEquals(BUYER_SPARK - 1_001, ex.ledger().available("buyer", "SPARK"));
        assertEquals(999, ex.ledger().available("seller", "SPARK"));
        assertEquals(2, fees());
        assertSparkUnchanged();
    }

    @Test
    void orderFilledInTwoPartsPaysRoundedDownFeesAndGetsTheLeftoverBack() {
        market(10);
        Outcome buy = place("buyer", BUY, 100, 10);
        assertEquals(1_001, ex.ledger().reserved("buyer", "SPARK"));

        Outcome first = place("seller", SELL, 100, 5);
        Event.TradeExecuted t1 = (Event.TradeExecuted) first.events().get(1);
        assertEquals(0, t1.buyerFee());
        assertEquals(0, t1.sellerFee());
        assertEquals(501, ex.ledger().reserved("buyer", "SPARK"));
        assertSparkUnchanged();

        Outcome second = place("seller", SELL, 100, 5);
        Event.TradeExecuted t2 = (Event.TradeExecuted) second.events().get(1);
        assertEquals(0, t2.buyerFee());
        assertEquals(0, t2.sellerFee());

        assertEquals(OrderView.Status.FILLED, ex.order(buy.orderId()).orElseThrow().status());
        assertEquals(0, ex.ledger().reserved("buyer", "SPARK"));
        assertEquals(BUYER_SPARK - 1_000, ex.ledger().available("buyer", "SPARK"));
        assertEquals(1_000, ex.ledger().available("seller", "SPARK"));
        assertEquals(0, fees());
        assertSparkUnchanged();
    }

    @Test
    void buyFilledBelowItsLimitGetsBackThePriceAndFeeDifference() {
        market(10);
        place("seller", SELL, 900, 10);

        Outcome buy = place("buyer", BUY, 1_000, 10);

        Event.TradeExecuted t = (Event.TradeExecuted) buy.events().get(1);
        assertEquals(9, t.buyerFee());
        assertEquals(9, t.sellerFee());
        // reserved 10 000 + 10; spent 9 000 + 9; the price difference 1 000 and the fee difference 1 came back.
        assertEquals(BUYER_SPARK - 9_009, ex.ledger().available("buyer", "SPARK"));
        assertEquals(0, ex.ledger().reserved("buyer", "SPARK"));
        assertEquals(8_991, ex.ledger().available("seller", "SPARK"));
        assertEquals(18, fees());
        assertSparkUnchanged();
    }

    @Test
    void zeroBpsNeverTouchesTheFeesAccount() {
        market(0);

        trade(1, 1);
        assertEquals(0, fees());
        trade(99_999, 1);
        assertEquals(0, fees());
        Outcome buy = place("buyer", BUY, 7, 3);
        assertEquals(21, ex.ledger().reserved("buyer", "SPARK"));
        place("seller", SELL, 7, 3);
        assertEquals(OrderView.Status.FILLED, ex.order(buy.orderId()).orElseThrow().status());

        assertEquals(0, fees());
        assertEquals(BUYER_SPARK - 1 - 99_999 - 21, ex.ledger().available("buyer", "SPARK"));
        assertSparkUnchanged();
    }

    @Test
    void maximumFeeLeavesTheSellerOneMinorUnit() {
        market(9_999);

        Outcome buy = place("buyer", BUY, 10_000, 1);
        assertEquals(19_999, ex.ledger().reserved("buyer", "SPARK"));
        Outcome sell = place("seller", SELL, 10_000, 1);

        Event.TradeExecuted t = (Event.TradeExecuted) sell.events().get(1);
        assertEquals(9_999, t.buyerFee());
        assertEquals(9_999, t.sellerFee());
        assertEquals(OrderView.Status.FILLED, ex.order(buy.orderId()).orElseThrow().status());
        assertEquals(1, ex.ledger().available("seller", "SPARK"));
        assertEquals(BUYER_SPARK - 19_999, ex.ledger().available("buyer", "SPARK"));
        assertEquals(0, ex.ledger().reserved("buyer", "SPARK"));
        assertEquals(19_998, fees());
        assertSparkUnchanged();
    }

    // ---- helpers ----

    /** A fresh exchange with one test instrument at {@code feeBps}, a buyer with SPARK and a seller with T. */
    private void market(long feeBps) {
        ex = new Exchange(List.of(new Instrument(I, "T", "SPARK", feeBps)));
        open("buyer", "SPARK", BUYER_SPARK);
        open("seller", "T", 1_000);
        sparkTotal = ex.ledger().totalOf("SPARK");
        assertEquals(BUYER_SPARK, sparkTotal);
    }

    private void open(String account, String asset, long amount) {
        assertTrue(ex.execute(new Command.OpenAccount(account, account), 0).accepted());
        assertTrue(ex.execute(new Command.Deposit(account, asset, amount), 0).accepted());
    }

    /** The seller rests a limit sell, the buyer crosses it at the same price; returns the one trade. */
    private Event.TradeExecuted trade(long price, long qty) {
        assertTrue(place("seller", SELL, price, qty).accepted());
        Outcome buy = place("buyer", BUY, price, qty);
        assertTrue(buy.accepted());
        assertSparkUnchanged();
        return (Event.TradeExecuted) buy.events().get(1);
    }

    private Outcome place(String account, Order.Side side, long price, long qty) {
        Outcome o = ex.execute(new Command.PlaceOrder(account, I, side, LIMIT, price, qty, null), 1);
        assertTrue(o.accepted(), () -> "rejected: " + o.rejection());
        return o;
    }

    private long fees() {
        return ex.ledger().available(Ledger.FEES_ACCOUNT, "SPARK");
    }

    private void assertSparkUnchanged() {
        assertEquals(sparkTotal, ex.ledger().totalOf("SPARK"));
    }
}
