package engine;

import static engine.Order.Side.BUY;
import static engine.Order.Side.SELL;
import static engine.Order.Type.LIMIT;
import static engine.Order.Type.MARKET;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Conditional orders at their exact boundaries (ADR-0008, {@code Conditional.onTrade} and {@code trail}): every
 * trigger, activation and offset is checked one tick (1 minor unit) on each side.
 */
class ConditionalBoundaryTest {

    private static final String I = "SILK-SPARK";
    private Exchange ex;
    private long ts;

    @BeforeEach
    void setUp() {
        ex = new Exchange(List.of(Instrument.SILK_SPARK));
        for (String a : List.of("alice", "maker", "taker")) {
            run(new Command.OpenAccount(a, a));
            run(new Command.Deposit(a, "SPARK", 100_000_000));
            run(new Command.Deposit(a, "SILK", 1_000));
        }
    }

    @Test
    void buyStopMarketWaitsOneTickBelowAndFiresAtTheTrigger() {
        trade(900);
        long id = conditional(Conditional.Kind.STOP_MARKET, BUY, 5, 1_000, 0, 0, 0, 0);
        place("maker", SELL, 1_010, 10); // liquidity for the market buy

        trade(999);
        assertEquals(ConditionalView.State.WAITING, state(id));

        trade(1_000);
        ConditionalView v = ex.conditional(id).orElseThrow();
        assertEquals(1_000L, v.triggerTradePrice());
        assertEquals(MARKET, ex.order(v.orderId()).orElseThrow().type());
        assertEquals(ConditionalView.State.FILLED, v.state());
    }

    @Test
    void sellStopLimitWaitsOneTickAboveAndFiresALimitAtExactlyTheTrigger() {
        trade(1_000);
        long id = conditional(Conditional.Kind.STOP_LIMIT, SELL, 5, 950, 940, 0, 0, 0);

        trade(951);
        assertEquals(ConditionalView.State.WAITING, state(id));

        trade(950);
        ConditionalView v = ex.conditional(id).orElseThrow();
        assertEquals(950L, v.triggerTradePrice());
        OrderView o = ex.order(v.orderId()).orElseThrow();
        assertEquals(LIMIT, o.type());
        assertEquals(940L, o.price());
    }

    @Test
    void trailingSellArmsAtTheActivationAndFiresOneTickPastTheOffset() {
        trade(1_000);
        long id = conditional(Conditional.Kind.TRAILING_TP, SELL, 3, 0, 0, 1_110, 5, 2);

        trade(1_109);
        assertEquals(ConditionalView.State.WAITING, state(id));
        trade(1_110);
        assertEquals(ConditionalView.State.ARMED, state(id));
        assertEquals(1_110L, ex.conditional(id).orElseThrow().bestPrice());

        trade(1_120); // best B = 1120
        trade(1_115); // B − O: a pull-back of exactly the offset does not fire
        assertEquals(ConditionalView.State.ARMED, state(id));

        trade(1_114); // B − O − 1
        ConditionalView v = ex.conditional(id).orElseThrow();
        assertEquals(1_120L, v.bestPrice());
        assertEquals(1_114L, v.triggerTradePrice());
        OrderView o = ex.order(v.orderId()).orElseThrow();
        assertEquals(LIMIT, o.type());
        assertEquals(1_112L, o.price(), "last 1114 − protective spread 2");
    }

    @Test
    void trailingBuyArmsAtTheActivationAndItsLimitIsCappedAtTheBlockingLevel() {
        trade(1_100);
        long id = conditional(Conditional.Kind.TRAILING_TP, BUY, 3, 0, 0, 1_000, 5, 10);

        trade(1_001);
        assertEquals(ConditionalView.State.WAITING, state(id));
        trade(1_000);
        assertEquals(ConditionalView.State.ARMED, state(id));
        assertEquals(1_000L, ex.conditional(id).orElseThrow().bestPrice());

        trade(1_005); // B + O: does not fire
        assertEquals(ConditionalView.State.ARMED, state(id));

        trade(1_006); // B + O + 1
        ConditionalView v = ex.conditional(id).orElseThrow();
        assertEquals(1_006L, v.triggerTradePrice());
        OrderView o = ex.order(v.orderId()).orElseThrow();
        assertEquals(LIMIT, o.type());
        // last + spread = 1016, cap A + O + spread = 1015: the cap is the smaller one
        assertEquals(1_015L, o.price());
    }

    @Test
    void stopPlacedBeyondItsTriggerWaitsForTheNextTrade() {
        trade(900); // already below the sell stop's trigger
        long id = conditional(Conditional.Kind.STOP_MARKET, SELL, 5, 950, 0, 0, 0, 0);
        place("maker", BUY, 900, 10); // only a quote, not a trade
        assertEquals(ConditionalView.State.WAITING, state(id), "DECISIONS.md M2a: not checked against the current last");

        trade(920);
        ConditionalView v = ex.conditional(id).orElseThrow();
        assertEquals(920L, v.triggerTradePrice());
        assertEquals(ConditionalView.State.FILLED, v.state());
    }

    @Test
    void trailingSellWhoseLimitWouldBeZeroIsRejected() {
        long id = armedTrailingSellThenFireAt(9, 9); // 9 − 9 = 0

        ConditionalView v = ex.conditional(id).orElseThrow();
        assertEquals(ConditionalView.State.REJECTED, v.state());
        assertEquals("INVALID_ORDER", v.rejection());
    }

    @Test
    void trailingSellWhoseLimitIsOneTickAboveZeroIsSubmitted() {
        long id = armedTrailingSellThenFireAt(9, 8); // 9 − 8 = 1

        ConditionalView v = ex.conditional(id).orElseThrow();
        assertNull(v.rejection());
        assertEquals(1L, ex.order(v.orderId()).orElseThrow().price());
    }

    /** A trailing sell with activation 10 and offset 0, armed at 10, then a trade at {@code last}. */
    private long armedTrailingSellThenFireAt(long last, long spread) {
        trade(20);
        long id = conditional(Conditional.Kind.TRAILING_TP, SELL, 3, 0, 0, 10, 0, spread);
        trade(10);
        assertEquals(ConditionalView.State.ARMED, state(id));
        trade(last);
        return id;
    }

    private long conditional(Conditional.Kind kind, Order.Side side, long qty, long trigger, long limit,
                             long activation, long offset, long spread) {
        return run(new Command.PlaceConditional("alice", I, kind, side, qty, trigger, limit, activation, offset, spread)).orderId();
    }

    private ConditionalView.State state(long id) {
        return ex.conditional(id).orElseThrow().state();
    }

    /** One trade of 1 SILK at {@code price} between the maker and the taker. */
    private void trade(long price) {
        place("maker", SELL, price, 1);
        place("taker", BUY, price, 1);
    }

    private void place(String account, Order.Side side, long price, long qty) {
        run(new Command.PlaceOrder(account, I, side, LIMIT, price, qty, null));
    }

    private Outcome run(Command c) {
        Outcome o = ex.execute(c, ++ts);
        assertTrue(o.accepted(), c + " → " + o.rejection());
        return o;
    }
}
