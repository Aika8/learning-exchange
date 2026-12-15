package engine;

import static engine.Order.Side.BUY;
import static engine.Order.Side.SELL;
import static engine.Order.Type.LIMIT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;
import net.jqwik.api.constraints.Size;

/**
 * Opening a leveraged position on AMBER-SPARK takes exactly the collateral from the owner and lends exactly the rest
 * (DECISIONS.md M2a, "Leverage and stop-out"): long collateral = ceil(notional / leverage) + fee and the bank lends the
 * rest in SPARK; short collateral = ceil(proceeds / leverage) and the bank lends the AMBER. The expected numbers are
 * computed here by walking the ladder by hand, not by the engine's own helpers. Closing at once only costs money.
 */
class MarginOpenPropertyTest {

    private static final String FX = Instrument.AMBER_SPARK.id();
    private static final String BANK = Ledger.BANK_ACCOUNT;

    private Exchange ex;
    private long ts;

    /** One price level of the ladder a test builds. */
    private record Level(long price, long qty) {}

    @Property(tries = 300)
    void openTakesExactlyTheCollateralAndLendsExactlyTheRest(
            @ForAll Order.Side side,
            @ForAll @IntRange(min = 1, max = 100) int qty,
            @ForAll @IntRange(min = 1, max = 4) int leverage,
            @ForAll @LongRange(min = 50_000, max = 100_000) long bestBid,
            @ForAll @IntRange(min = 1, max = 200) int spread,
            @ForAll @IntRange(min = 2, max = 5) int askLevels,
            @ForAll @IntRange(min = 2, max = 5) int bidLevels,
            @ForAll @Size(5) List<@IntRange(min = 1, max = 200) Integer> askGaps,
            @ForAll @Size(5) List<@IntRange(min = 1, max = 60) Integer> askSizes,
            @ForAll @Size(5) List<@IntRange(min = 1, max = 200) Integer> bidGaps,
            @ForAll @Size(5) List<@IntRange(min = 1, max = 60) Integer> bidSizes) {
        ex = new Exchange(Instrument.ALL);
        ts = 0;
        run(new Command.Deposit(BANK, "SPARK", 1_000_000_000_000L));
        run(new Command.Deposit(BANK, "AMBER", 1_000_000));
        for (String a : List.of("aika", "asks", "bids")) {
            run(new Command.OpenAccount(a, a));
            run(new Command.Deposit(a, "SPARK", 1_000_000_000_000L));
            run(new Command.Deposit(a, "AMBER", 1_000_000));
        }

        // Both sides quoted, each deep enough for qty: asks rise from bestBid + spread, bids fall from bestBid.
        List<Level> asks = ladder(bestBid + spread, +1, askLevels, askGaps, askSizes, qty);
        List<Level> bids = ladder(bestBid, -1, bidLevels, bidGaps, bidSizes, qty);
        asks.forEach(l -> place("asks", SELL, l.price(), l.qty()));
        bids.forEach(l -> place("bids", BUY, l.price(), l.qty()));

        long notional = walk(side == BUY ? asks : bids, qty);
        long expectedCollateral;
        long expectedLoanQuote = 0;
        long expectedLoanBase = 0;
        if (side == BUY) {
            long own = Math.ceilDiv(notional, leverage);
            expectedCollateral = own + Instrument.AMBER_SPARK.fee(notional);
            expectedLoanQuote = notional - own;
        } else {
            expectedCollateral = Math.ceilDiv(notional, leverage);
            expectedLoanBase = qty;
        }

        long ownerSpark = held("aika", "SPARK");
        long ownerAmber = held("aika", "AMBER");
        long bankSpark = held(BANK, "SPARK");
        long bankAmber = held(BANK, "AMBER");

        Outcome open = run(new Command.OpenMargin("aika", FX, side, qty, leverage));
        long id = open.orderId();
        Event.MarginPositionOpened opened = only(open, Event.MarginPositionOpened.class);
        assertEquals(id, opened.positionId());
        assertEquals(qty, opened.qty());
        assertEquals(leverage, opened.leverage());
        assertEquals(expectedCollateral, opened.collateral(), "collateral");
        assertEquals(expectedLoanQuote, opened.loanQuote(), "SPARK loan");
        assertEquals(expectedLoanBase, opened.loanBase(), "AMBER loan");

        assertEquals(ownerSpark - expectedCollateral, held("aika", "SPARK"), "owner pays exactly the collateral");
        assertEquals(ownerAmber, held("aika", "AMBER"), "owner's AMBER untouched");
        assertEquals(bankSpark - expectedLoanQuote, held(BANK, "SPARK"), "bank lends exactly the SPARK loan");
        assertEquals(bankAmber - expectedLoanBase, held(BANK, "AMBER"), "bank lends exactly the AMBER loan");

        MarginView view = ex.position(id).orElseThrow();
        assertEquals(MarginView.Status.OPEN, view.status());
        assertEquals(Math.floorDiv(notional, qty), view.entryPrice(), "entry price");

        // Close at once into the other side of the ladder, which is still quoted.
        Outcome close = run(new Command.CloseMargin("aika", id));
        Event.MarginPositionClosed closed = only(close, Event.MarginPositionClosed.class);
        assertEquals(MarginView.Status.CLOSED, ex.position(id).orElseThrow().status());
        assertEquals(0, closed.badDebtQuote(), "no bad debt");
        assertEquals(0, closed.badDebtBase(), "no bad debt");
        assertEquals(0, closed.returnedBase(), "nothing comes back in AMBER");
        assertTrue(closed.returnedQuote() <= expectedCollateral,
                "returned " + closed.returnedQuote() + " > collateral " + expectedCollateral);
        assertEquals(ownerSpark - expectedCollateral + closed.returnedQuote(), held("aika", "SPARK"));
        assertEquals(ownerAmber, held("aika", "AMBER"));

        String sub = Accounts.marginAccount("aika", id);
        assertEquals(0, held(sub, "SPARK"), "sub-account holds no SPARK");
        assertEquals(0, held(sub, "AMBER"), "sub-account holds no AMBER");
        assertEquals(bankSpark, held(BANK, "SPARK"), "bank has its SPARK back");
        assertEquals(bankAmber, held(BANK, "AMBER"), "bank has its AMBER back");
    }

    /**
     * {@code levels} price levels starting at {@code first} and moving by the gaps in {@code direction}; the last level
     * is topped up so the whole ladder holds at least {@code qty}.
     */
    private static List<Level> ladder(long first, int direction, int levels, List<Integer> gaps, List<Integer> sizes,
                                      long qty) {
        List<Level> out = new ArrayList<>();
        long price = first;
        long depth = 0;
        for (int k = 0; k < levels; k++) {
            if (k > 0) {
                price += (long) direction * gaps.get(k);
            }
            long size = sizes.get(k);
            if (k == levels - 1) {
                size = Math.max(size, qty - depth);
            }
            depth += size;
            out.add(new Level(price, size));
        }
        return out;
    }

    /** What filling {@code qty} against the ladder (best level first) costs or brings, before the fee. */
    private static long walk(List<Level> ladder, long qty) {
        long sum = 0;
        long left = qty;
        for (Level l : ladder) {
            long take = Math.min(left, l.qty());
            sum += take * l.price();
            left -= take;
        }
        assertEquals(0, left, "ladder deep enough");
        return sum;
    }

    private long held(String account, String asset) {
        return ex.ledger().available(account, asset) + ex.ledger().reserved(account, asset);
    }

    private static <E extends Event> E only(Outcome o, Class<E> type) {
        List<E> found = o.events().stream().filter(type::isInstance).map(type::cast).toList();
        assertEquals(1, found.size(), type.getSimpleName() + " in " + o.events());
        return found.get(0);
    }

    private void place(String account, Order.Side side, long price, long qty) {
        run(new Command.PlaceOrder(account, FX, side, LIMIT, price, qty, null));
    }

    private Outcome run(Command c) {
        Outcome o = ex.execute(c, ++ts);
        assertTrue(o.accepted(), c + " → " + o.rejection());
        return o;
    }
}
