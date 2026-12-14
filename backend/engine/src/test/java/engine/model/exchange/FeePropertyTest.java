package engine.model.exchange;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import engine.Event;
import engine.Instrument;
import engine.Ledger;
import engine.Order;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Fees, read from the journal of many seeded flows: every trade charges both sides exactly the instrument's fee on its
 * notional ({@link Instrument#fee}, rounded down), the fees account holds nothing but those fees, and a limit buy never
 * spends more than the reservation made for the whole order ({@code price × qty + fee(price × qty)}) — the reason the
 * fee rounds down — nor trades above its limit.
 */
class FeePropertyTest {

    private static final int SEEDS = 100;
    private static final int STEPS = 300;

    @Test
    void everyFeeIsTheInstrumentsFeeAndALimitBuyStaysWithinItsReservation() {
        Map<String, Instrument> instruments = new HashMap<>();
        for (Instrument i : Instrument.ALL) {
            instruments.put(i.id(), i);
        }
        long trades = 0;
        long limitBuysTraded = 0;
        for (long seed = 1; seed <= SEEDS; seed++) {
            FlowGen.Flow flow = FlowGen.run(seed, STEPS, false, null);
            Map<Long, Event.OrderAccepted> limitBuys = new HashMap<>();
            Map<Long, Long> spentByLimitBuy = new HashMap<>();
            long feesPaid = 0;
            for (Event e : flow.journal()) {
                if (e instanceof Event.OrderAccepted a && a.side() == Order.Side.BUY && a.type() == Order.Type.LIMIT) {
                    limitBuys.put(a.orderId(), a);
                }
                if (!(e instanceof Event.TradeExecuted t)) {
                    continue;
                }
                trades++;
                String where = "seed " + seed + " trade " + t.tradeId();
                Instrument i = instruments.get(t.instrument());
                assertTrue(i != null, where + ": unknown instrument " + t.instrument());
                assertEquals("SPARK", i.quote(), where + ": fees are summed in SPARK");
                long notional = Math.multiplyExact(t.price(), t.qty());
                assertEquals(i.fee(notional), t.buyerFee(), where + ": buyer fee");
                assertEquals(i.fee(notional), t.sellerFee(), where + ": seller fee");
                feesPaid = Math.addExact(feesPaid, Math.addExact(t.buyerFee(), t.sellerFee()));

                Event.OrderAccepted buy = limitBuys.get(t.buyOrderId());
                if (buy != null) {
                    assertTrue(t.price() <= buy.price(),
                            where + ": price " + t.price() + " above the limit " + buy.price() + " of order " + buy.orderId());
                    spentByLimitBuy.merge(buy.orderId(), Math.addExact(notional, t.buyerFee()), Math::addExact);
                }
            }
            long feesHeld = flow.exchange().ledger().balances(Ledger.FEES_ACCOUNT).stream()
                    .filter(b -> b.asset().equals("SPARK"))
                    .mapToLong(b -> b.total())
                    .sum();
            assertEquals(feesPaid, feesHeld, "seed " + seed + ": SPARK in " + Ledger.FEES_ACCOUNT + " vs fees of all trades");

            for (Map.Entry<Long, Long> spent : spentByLimitBuy.entrySet()) {
                Event.OrderAccepted buy = limitBuys.get(spent.getKey());
                long notional = Math.multiplyExact(buy.price(), buy.qty());
                long reserved = Math.addExact(notional, instruments.get(buy.instrument()).fee(notional));
                assertTrue(spent.getValue() <= reserved, "seed " + seed + " order " + buy.orderId() + ": spent "
                        + spent.getValue() + " but reserved " + reserved);
            }
            limitBuysTraded += spentByLimitBuy.size();
        }
        assertTrue(trades > 1_000, "too few trades to say anything: " + trades);
        assertTrue(limitBuysTraded > 100, "too few limit buys that traded: " + limitBuysTraded);
    }
}
