package engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Edges of the Idempotency-Key: a retry returns the first object whatever happened since (a halt, a fill, a cancel,
 * spent money, other parameters); keys are scoped per kind of command; a blank key is no key.
 */
class IdempotencyEdgeTest {

    private static final String AMBER = "AMBER-SPARK";
    private static final String SILK = "SILK-SPARK";

    private final Exchange ex = new Exchange(Instrument.ALL);

    private Outcome ok(Command c) {
        Outcome o = ex.execute(c, 1);
        assertTrue(o.accepted(), () -> c + " -> " + o.rejection());
        return o;
    }

    private void assertRetryReturns(long firstId, Command retry) {
        Outcome again = ok(retry);
        assertEquals(firstId, again.orderId());
        assertTrue(again.events().isEmpty(), () -> "retry journalled " + again.events());
    }

    @BeforeEach
    void setUp() {
        ok(new Command.OpenAccount("a", "a"));
        ok(new Command.OpenAccount("b", "b"));
        ok(new Command.Deposit("a", "SPARK", 100_000_000));
        ok(new Command.Deposit("b", "AMBER", 10_000));
        ok(new Command.Deposit(Ledger.BANK_ACCOUNT, "SPARK", 100_000_000));
        ok(new Command.Deposit(Ledger.BANK_ACCOUNT, "AMBER", 100_000));
        ok(new Command.PlaceOrder("b", AMBER, Order.Side.SELL, Order.Type.LIMIT, 50_000, 1_000, null));
    }

    private static Command.PlaceOrder restingBuy(long price, String key) {
        return new Command.PlaceOrder("a", AMBER, Order.Side.BUY, Order.Type.LIMIT, price, 1, key);
    }

    private static Command.PlaceConditional stop(String key) {
        return new Command.PlaceConditional("a", SILK, Conditional.Kind.STOP_MARKET, Order.Side.SELL, 1,
                9_000, 0, 0, 0, 0, key);
    }

    private static Command.OpenMargin margin(String key) {
        return new Command.OpenMargin("a", AMBER, Order.Side.BUY, 10, 4, key);
    }

    @Test
    void aStopRetriedAfterAHaltReturnsTheFirstStop() {
        long first = ok(stop("k")).orderId();
        ok(new Command.SetTradingStatus(SILK, false, "REPORT"));
        assertRetryReturns(first, stop("k"));
        assertEquals(1, ex.conditionalsOf("a", 10).size());
    }

    @Test
    void anOrderAndAPositionRetriedAfterAHaltReturnTheFirstOnes() {
        long order = ok(restingBuy(40_000, "k")).orderId();
        long position = ok(margin("k")).orderId();
        ok(new Command.SetTradingStatus(AMBER, false, "REPORT"));
        assertRetryReturns(order, restingBuy(40_000, "k"));
        assertRetryReturns(position, margin("k"));
        assertEquals(1, ex.positionsOf("a", 10).size());
    }

    @Test
    void aDepositRetriedAfterTheMoneyIsSpentReturnsTheFirstDeposit() {
        long available = ex.ledger().available("a", "SPARK");
        var all = new Command.OpenSavings("a", "SPARK", available, 1_400, 60_000, "k");
        long first = ok(all).orderId();
        assertEquals(0, ex.ledger().available("a", "SPARK"));
        assertRetryReturns(first, all);
        assertEquals(1, ex.savingsOf("a").size());
    }

    @Test
    void anOrderRetriedAfterItFilledOrWasCancelledReturnsItsId() {
        var market = new Command.PlaceOrder("a", AMBER, Order.Side.BUY, Order.Type.MARKET, 0, 1, "filled");
        long filled = ok(market).orderId();
        assertRetryReturns(filled, market);

        long cancelled = ok(restingBuy(40_000, "cancelled")).orderId();
        ok(new Command.CancelOrder("a", cancelled));
        assertRetryReturns(cancelled, restingBuy(40_000, "cancelled"));
        assertEquals(0, ex.ordersOf("a", true, 10).size());
    }

    @Test
    void theKeyWinsOverDifferentParameters() {
        long order = ok(restingBuy(40_000, "k")).orderId();
        assertRetryReturns(order, restingBuy(30_000, "k"));
        assertEquals(40_000, ex.order(order).orElseThrow().price());

        long stop = ok(stop("k")).orderId();
        assertRetryReturns(stop, new Command.PlaceConditional("a", SILK, Conditional.Kind.STOP_MARKET,
                Order.Side.SELL, 2, 8_000, 0, 0, 0, 0, "k"));

        long position = ok(margin("k")).orderId();
        assertRetryReturns(position, new Command.OpenMargin("a", AMBER, Order.Side.BUY, 20, 2, "k"));

        long deposit = ok(new Command.OpenSavings("a", "SPARK", 1_000, 1_400, 60_000, "k")).orderId();
        assertRetryReturns(deposit, new Command.OpenSavings("a", "SPARK", 5_000, 100, 60_000, "k"));
    }

    @Test
    void oneKeyForEachKindOfCommandCreatesFourObjects() {
        assertFalse(ok(restingBuy(40_000, "same")).events().isEmpty());
        assertFalse(ok(stop("same")).events().isEmpty());
        assertFalse(ok(margin("same")).events().isEmpty());
        assertFalse(ok(new Command.OpenSavings("a", "SPARK", 1_000, 1_400, 60_000, "same")).events().isEmpty());

        assertEquals(1, ex.ordersOf("a", true, 10).size());
        assertEquals(1, ex.conditionalsOf("a", 10).size());
        assertEquals(1, ex.positionsOf("a", 10).size());
        assertEquals(1, ex.savingsOf("a").size());
    }

    @Test
    void aBlankKeyIsNoKey() {
        long first = ok(restingBuy(40_000, "  ")).orderId();
        Outcome second = ok(restingBuy(40_000, "  "));
        assertNotEquals(first, second.orderId());
        assertFalse(second.events().isEmpty());
        assertEquals(2, ex.ordersOf("a", true, 10).size());
    }
}
