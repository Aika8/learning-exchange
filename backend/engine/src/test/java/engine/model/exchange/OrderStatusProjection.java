package engine.model.exchange;

import engine.Event;
import engine.Order;
import engine.OrderView;
import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * "My orders" rebuilt from the journal alone, the way a client's read side would (ADR-0005): {@code OrderAccepted}
 * creates a NEW order, each {@code TradeExecuted} adds to the filled quantity of both its orders (PARTIALLY_FILLED,
 * then FILLED), {@code OrderCancelled} makes it CANCELLED and {@code OrderExpired} EXPIRED. Deliberately plain: no
 * engine logic reused, so a difference from {@link engine.Exchange#order(long)} means the events do not carry enough.
 */
final class OrderStatusProjection {

    /** The projected state of one order; {@code createdTs} is the time of its {@code OrderAccepted}. */
    record Projected(long orderId, String account, String instrument, Order.Side side, Order.Type type, long price,
                     long qty, long filledQty, OrderView.Status status, long createdTs) {}

    private final Map<Long, Projected> orders = new TreeMap<>();

    void apply(Event e) {
        switch (e) {
            case Event.OrderAccepted a -> {
                if (orders.containsKey(a.orderId())) {
                    throw new IllegalStateException("order accepted twice: " + a);
                }
                orders.put(a.orderId(), new Projected(a.orderId(), a.account(), a.instrument(), a.side(), a.type(),
                        a.price(), a.qty(), 0, OrderView.Status.NEW, a.ts()));
            }
            case Event.TradeExecuted t -> {
                fill(t.buyOrderId(), t.qty(), t);
                fill(t.sellOrderId(), t.qty(), t);
            }
            case Event.OrderCancelled c -> close(c.orderId(), OrderView.Status.CANCELLED, c);
            case Event.OrderExpired x -> close(x.orderId(), OrderView.Status.EXPIRED, x);
            default -> { } // does not touch an order
        }
    }

    private void fill(long orderId, long qty, Event e) {
        Projected o = known(orderId, e);
        long filled = Math.addExact(o.filledQty(), qty);
        if (filled > o.qty()) {
            throw new IllegalStateException("overfilled order " + orderId + ": " + e);
        }
        OrderView.Status status = filled == o.qty() ? OrderView.Status.FILLED : OrderView.Status.PARTIALLY_FILLED;
        orders.put(orderId, with(o, filled, status));
    }

    private void close(long orderId, OrderView.Status status, Event e) {
        Projected o = known(orderId, e);
        orders.put(orderId, with(o, o.filledQty(), status));
    }

    private Projected known(long orderId, Event e) {
        Projected o = orders.get(orderId);
        if (o == null) {
            throw new IllegalStateException("event for an order never accepted: " + e);
        }
        return o;
    }

    private static Projected with(Projected o, long filled, OrderView.Status status) {
        return new Projected(o.orderId(), o.account(), o.instrument(), o.side(), o.type(), o.price(), o.qty(), filled,
                status, o.createdTs());
    }

    /** The projected order, empty if no {@code OrderAccepted} for it was seen. */
    Optional<Projected> order(long orderId) {
        return Optional.ofNullable(orders.get(orderId));
    }

    /** Ids of every order ever accepted, ascending. */
    java.util.Set<Long> ids() {
        return Collections.unmodifiableSet(orders.keySet());
    }
}
