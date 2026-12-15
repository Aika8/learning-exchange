package engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Coupons, default and redemption at the edges (ADR-0021, DECISIONS.md M2b), on HBND and GBND: what a redemption does
 * to the book and to stops, the zero-recovery default, and every refusal — each one leaves the engine untouched.
 */
class PayoutEdgeTest {

    private static final String ISSUER = "issuer-gbnd";
    private static final String GBND = "GBND-SPARK";
    private static final String HBND = "HBND-SPARK";
    private static final String SILK = "SILK-SPARK";

    private final Exchange ex = new Exchange(Instrument.ALL);
    private final List<Event> journal = new ArrayList<>();

    private Outcome ok(Command c) {
        Outcome o = ex.execute(c, journal.size());
        assertTrue(o.accepted(), () -> c + " -> " + o.rejection());
        journal.addAll(o.events());
        return o;
    }

    private void refusedUnchanged(Command c, Rejection expected) {
        String before = ex.fingerprint();
        Outcome o = ex.execute(c, journal.size());
        assertEquals(expected, o.rejection(), () -> c.toString());
        assertEquals(List.of(), o.events());
        assertEquals(before, ex.fingerprint(), "a refusal changes nothing");
    }

    private long avail(String account, String asset) {
        return ex.ledger().available(account, asset);
    }

    private long reserved(String account, String asset) {
        return ex.ledger().reserved(account, asset);
    }

    private long limit(String account, String instrument, Order.Side side, long price, long qty) {
        return ok(new Command.PlaceOrder(account, instrument, side, Order.Type.LIMIT, price, qty, null)).orderId();
    }

    @BeforeEach
    void accounts() {
        for (String a : List.of("a", "b", ISSUER)) {
            ok(new Command.OpenAccount(a, a));
        }
        ok(new Command.Deposit("a", "GBND", 10));
        ok(new Command.Deposit("b", "GBND", 5));
        ok(new Command.Deposit("a", "SPARK", 1_000_000));
        ok(new Command.Deposit("b", "SPARK", 1_000_000));
        ok(new Command.Deposit("a", "SILK", 10));
    }

    @Test
    void redemptionCancelsOnlyTheBondsOrdersInIdOrderPaysEveryoneAndClosesTheMarket() {
        ok(new Command.Deposit(ISSUER, "SPARK", 1_500));
        long sellA = limit("a", GBND, Order.Side.SELL, 99_000, 4);
        long silkSell = limit("a", SILK, Order.Side.SELL, 50_000, 3);
        long buyB = limit("b", GBND, Order.Side.BUY, 90_000, 2);
        long silkBuy = limit("b", SILK, Order.Side.BUY, 40_000, 1);
        assertEquals(4, reserved("a", "GBND"));
        assertTrue(reserved("b", "SPARK") > 0);

        Outcome r = ok(new Command.Payout(GBND, Event.PayoutKind.REDEMPTION, ISSUER, 100));

        List<Long> cancelled = r.events().stream().filter(e -> e instanceof Event.OrderCancelled)
                .map(e -> ((Event.OrderCancelled) e).orderId()).toList();
        assertEquals(List.of(sellA, buyB), cancelled, "only the bond's orders, in id order");
        assertEquals(OrderView.Status.NEW, ex.order(silkSell).orElseThrow().status());
        assertEquals(OrderView.Status.NEW, ex.order(silkBuy).orElseThrow().status());
        assertEquals(0, reserved("a", "GBND"));
        assertEquals(3, reserved("a", "SILK"), "the SILK reservation stays");
        assertEquals(ex.reservedByOpenOrders("b", "SPARK"), reserved("b", "SPARK"),
                "only the SILK buy still holds money");

        // a's 10 units (4 of them were reserved) and b's 5 are paid 100 each and go back to the issuer
        assertEquals(1_000_000 + 1_000, avail("a", "SPARK"));
        assertEquals(0, avail("a", "GBND"));
        assertEquals(0, avail("b", "GBND"));
        assertEquals(15, avail(ISSUER, "GBND"));
        assertEquals(0, avail(ISSUER, "SPARK"));

        Event last = r.events().getLast();
        assertTrue(last instanceof Event.TradingStatusChanged, () -> last.toString());
        Event.TradingStatusChanged closed = (Event.TradingStatusChanged) last;
        assertEquals(GBND, closed.instrument());
        assertFalse(closed.open());
        assertEquals("REDEEMED", closed.reason());
        assertFalse(ex.isOpen(GBND));
        assertTrue(ex.isOpen(SILK));

        refusedUnchanged(new Command.PlaceOrder("b", GBND, Order.Side.BUY, Order.Type.LIMIT, 90_000, 1, null),
                Rejection.MARKET_CLOSED);
        assertEquals(ex.fingerprint(), Exchange.replay(Instrument.ALL, journal).fingerprint());
    }

    @Test
    void aStopOnTheRedeemedBondNeverFiresAndCanStillBeCancelled() {
        ok(new Command.Deposit(ISSUER, "SPARK", 1_500));
        long stop = ok(new Command.PlaceConditional("a", GBND, Conditional.Kind.STOP_MARKET, Order.Side.SELL, 2,
                95_000, 0, 0, 0, 0)).orderId();
        ok(new Command.Payout(GBND, Event.PayoutKind.REDEMPTION, ISSUER, 100));

        // trades elsewhere move nothing on the bond
        limit("a", SILK, Order.Side.SELL, 50_000, 1);
        limit("b", SILK, Order.Side.BUY, 50_000, 1);
        assertEquals(ConditionalView.State.WAITING, ex.conditional(stop).orElseThrow().state());
        assertTrue(ex.ordersOf("a", false, 100).stream().noneMatch(o -> o.instrument().equals(GBND)),
                "the stop never generated an order");

        ok(new Command.CancelConditional("a", stop));
        assertEquals(ConditionalView.State.CANCELLED, ex.conditional(stop).orElseThrow().state());
    }

    @Test
    void aRedemptionAtZeroAfterDefaultIsAcceptedAndStillTakesTheUnitsBack() {
        ok(new Command.DeclareDefault(GBND, ISSUER));

        Outcome r = ok(new Command.Payout(GBND, Event.PayoutKind.REDEMPTION, ISSUER, 0));

        Event.PayoutStarted started = (Event.PayoutStarted) r.events().getFirst();
        assertEquals(15, started.units());
        assertEquals(0, started.total());
        assertEquals(1_000_000, avail("a", "SPARK"));
        assertEquals(0, avail("a", "GBND"));
        assertEquals(0, avail("b", "GBND"));
        assertEquals(15, avail(ISSUER, "GBND"));
        assertFalse(ex.isOpen(GBND));
    }

    @Test
    void aCouponAtZeroIsInvalid() {
        ok(new Command.Deposit(ISSUER, "SPARK", 1_500));
        refusedUnchanged(new Command.Payout(GBND, Event.PayoutKind.COUPON, ISSUER, 0), Rejection.INVALID_AMOUNT);
    }

    @Test
    void aCouponAfterDefaultIsRefused() {
        ok(new Command.Deposit(ISSUER, "SPARK", 1_500));
        ok(new Command.DeclareDefault(GBND, ISSUER));
        refusedUnchanged(new Command.Payout(GBND, Event.PayoutKind.COUPON, ISSUER, 10), Rejection.DEFAULTED);
    }

    @Test
    void aSecondDefaultIsRefused() {
        ok(new Command.DeclareDefault(GBND, ISSUER));
        refusedUnchanged(new Command.DeclareDefault(GBND, ISSUER), Rejection.DEFAULTED);
    }

    @Test
    void anIssuerShortOfTheWholeAmountPaysNobody() {
        ok(new Command.Deposit(ISSUER, "SPARK", 15 * 100 - 1)); // one minor unit short of 15 units × 100
        refusedUnchanged(new Command.Payout(GBND, Event.PayoutKind.COUPON, ISSUER, 100), Rejection.INSUFFICIENT_FUNDS);
        refusedUnchanged(new Command.Payout(GBND, Event.PayoutKind.REDEMPTION, ISSUER, 100),
                Rejection.INSUFFICIENT_FUNDS);
        assertEquals(1_000_000, avail("a", "SPARK"));
        assertEquals(1_000_000, avail("b", "SPARK"));
        assertTrue(ex.isOpen(GBND), "a refused redemption does not close the market");
    }

    @Test
    void theIssuersOwnBondsAndTheExchangesAccountsAreNotPaid() {
        String hIssuer = "issuer-hbnd";
        ok(new Command.OpenAccount(hIssuer, hIssuer));
        ok(new Command.OpenAccount(Ledger.TAX_ACCOUNT, "tax"));
        ok(new Command.Deposit("a", "HBND", 3));
        ok(new Command.Deposit(hIssuer, "HBND", 100));
        ok(new Command.Deposit(Ledger.FEES_ACCOUNT, "HBND", 7));
        ok(new Command.Deposit(Ledger.BANK_ACCOUNT, "HBND", 8));
        ok(new Command.Deposit(Ledger.TAX_ACCOUNT, "HBND", 9));
        ok(new Command.Deposit(hIssuer, "SPARK", 1_000));

        Outcome r = ok(new Command.Payout(HBND, Event.PayoutKind.COUPON, hIssuer, 50));

        Event.PayoutStarted started = (Event.PayoutStarted) r.events().getFirst();
        assertEquals(3, started.units(), "only a's units count");
        assertEquals(150, started.total());
        List<String> paid = r.events().stream().filter(e -> e instanceof Event.PayoutPaid)
                .map(e -> ((Event.PayoutPaid) e).holder()).toList();
        assertEquals(List.of("a"), paid);
        assertEquals(1_000 - 150, avail(hIssuer, "SPARK"));
        assertEquals(0, avail(Ledger.FEES_ACCOUNT, "SPARK"));
        assertEquals(0, avail(Ledger.BANK_ACCOUNT, "SPARK"));
        assertEquals(0, avail(Ledger.TAX_ACCOUNT, "SPARK"));
        assertEquals(100, avail(hIssuer, "HBND"), "a coupon takes no units back");
    }
}
