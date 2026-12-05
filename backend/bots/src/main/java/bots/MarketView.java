package bots;

import engine.OrderView;
import java.util.List;

/**
 * What a bot sees before deciding: the same public data a person sees in a client, plus its own orders and money.
 * Prices in quote minor units; {@code null} when there is none. {@code dawn}: the moment is in the first quarter of the
 * sim day, read from the simulation clock (ADR-0041).
 */
public record MarketView(String instrument, Long bestBid, Long bestAsk, Long lastPrice, long fairValue,
                         List<OrderView> myOpenOrders, long baseAvailable, long quoteAvailable, long baseTotal,
                         List<Long> recentPrices, Long fundamentalValue, long step, boolean dawn) {

    /** M2b shape: the day phase unknown, so not dawn (ADR-0041). */
    public MarketView(String instrument, Long bestBid, Long bestAsk, Long lastPrice, long fairValue,
                      List<OrderView> myOpenOrders, long baseAvailable, long quoteAvailable, long baseTotal,
                      List<Long> recentPrices, Long fundamentalValue, long step) {
        this(instrument, bestBid, bestAsk, lastPrice, fairValue, myOpenOrders, baseAvailable, quoteAvailable, baseTotal,
                recentPrices, fundamentalValue, step, false);
    }

    /** M1/M2a shape: no price history, no published fundamentals. */
    public MarketView(String instrument, Long bestBid, Long bestAsk, Long lastPrice, long fairValue,
                      List<OrderView> myOpenOrders, long baseAvailable, long quoteAvailable, long baseTotal) {
        this(instrument, bestBid, bestAsk, lastPrice, fairValue, myOpenOrders, baseAvailable, quoteAvailable, baseTotal,
                List.of(), null, 0, false);
    }
}
