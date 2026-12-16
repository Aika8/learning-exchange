package engine;

import static engine.Order.Side.BUY;
import static engine.Order.Side.SELL;
import static engine.Order.Type.LIMIT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * A halted instrument refuses margin opens and margin closes with MARKET_CLOSED: a close sends a market order,
 * and new orders are refused during a halt (DECISIONS.md, M2b; ADR-0021). Cancels stay allowed.
 */
class HaltedMarginTest {

    private static final String FX = "AMBER-SPARK";
    private Exchange ex;
    private long ts;

    @BeforeEach
    void setUp() {
        ex = new Exchange(Instrument.ALL);
        run(new Command.Deposit(Ledger.BANK_ACCOUNT, "SPARK", 1_000_000_000));
        run(new Command.Deposit(Ledger.BANK_ACCOUNT, "AMBER", 1_000_000));
        for (String a : List.of("aika", "maker", "taker")) {
            run(new Command.OpenAccount(a, a));
            run(new Command.Deposit(a, "SPARK", 100_000_000));
            run(new Command.Deposit(a, "AMBER", 10_000));
        }
    }

    @Test
    void aCloseOnAHaltedMarketIsRefusedAndChangesNothing() {
        place("maker", SELL, 50_000, 100);
        long id = run(new Command.OpenMargin("aika", FX, BUY, 100, 4)).orderId();
        place("taker", BUY, 49_000, 200); // bids the close would sell into
        run(new Command.SetTradingStatus(FX, false, "TEST"));
        String before = ex.fingerprint();

        Outcome o = ex.execute(new Command.CloseMargin("aika", id), ++ts);

        assertEquals(Rejection.MARKET_CLOSED, o.rejection());
        assertTrue(o.events().isEmpty(), "no events, no trade");
        assertEquals(before, ex.fingerprint());
        assertEquals(MarginView.Status.OPEN, ex.position(id).orElseThrow().status());
    }

    @Test
    void afterTheReopenTheCloseWorks() {
        place("maker", SELL, 50_000, 100);
        long id = run(new Command.OpenMargin("aika", FX, BUY, 100, 4)).orderId();
        place("taker", BUY, 49_000, 200);
        run(new Command.SetTradingStatus(FX, false, "TEST"));
        ex.execute(new Command.CloseMargin("aika", id), ++ts);
        run(new Command.SetTradingStatus(FX, true, "OPEN"));

        Outcome o = run(new Command.CloseMargin("aika", id));

        assertTrue(o.events().stream().anyMatch(e -> e instanceof Event.TradeExecuted));
        assertEquals(MarginView.Status.CLOSED, ex.position(id).orElseThrow().status());
    }

    @Test
    void anOpenOnAHaltedMarketIsRefused() {
        place("maker", SELL, 50_000, 100);
        run(new Command.SetTradingStatus(FX, false, "TEST"));
        String before = ex.fingerprint();

        Outcome o = ex.execute(new Command.OpenMargin("aika", FX, BUY, 100, 4), ++ts);

        assertEquals(Rejection.MARKET_CLOSED, o.rejection());
        assertEquals(before, ex.fingerprint());
    }

    private Outcome place(String account, Order.Side side, long price, long qty) {
        return run(new Command.PlaceOrder(account, FX, side, LIMIT, price, qty, null));
    }

    private Outcome run(Command c) {
        Outcome o = ex.execute(c, ++ts);
        assertTrue(o.accepted(), c + " → " + o.rejection());
        return o;
    }
}
