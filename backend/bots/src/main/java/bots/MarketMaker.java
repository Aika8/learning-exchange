package bots;

import engine.Order;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Quotes both sides around fair value and earns the spread. Each step it pulls its old quotes and puts new ones.
 * When it holds more than its target inventory it shifts both quotes down (to sell more), and up when it holds less:
 * that inventory skew is how real market makers limit risk.
 *
 * <p>At dawn (the first quarter of a sim day, {@link MarketView#dawn()}) it quotes {@code dawnFactor}× its half-spread
 * and 1/{@code dawnFactor} of its size: nobody wants to carry risk before the day's news is known, so the book is thin
 * and wide. It draws the same random numbers in the same order at dawn as in the day, so seeded runs stay reproducible.
 * See docs/adr/0041-bots-dawn-liquidity.md.
 *
 * @param halfSpread minor units between fair value and the best quote on each side
 * @param step       minor units between its own levels
 * @param levels     price levels per side
 * @param qty        quantity per level
 * @param targetBase inventory it tries to hold
 * @param skewPerUnit minor units of price shift per unit of inventory away from target
 * @param dawnFactor K: spread multiplier and size divisor at dawn; 1 quotes the same all day
 */
public record MarketMaker(long halfSpread, long step, int levels, long qty, long targetBase, double skewPerUnit,
                          int dawnFactor) implements Strategy {

    public MarketMaker {
        if (dawnFactor < 1) {
            throw new IllegalArgumentException("dawnFactor must be 1 or more, got " + dawnFactor);
        }
    }

    public MarketMaker(long halfSpread, long step, int levels, long qty, long targetBase, double skewPerUnit) {
        this(halfSpread, step, levels, qty, targetBase, skewPerUnit, BotConfig.DEFAULT_DAWN_FACTOR);
    }

    @Override
    public List<Intent> decide(MarketView v, Random random) {
        List<Intent> out = new ArrayList<>();
        out.add(new Intent.CancelAllMine());
        long skew = Math.round((v.baseTotal() - targetBase) * skewPerUnit);
        long centre = Math.max(1, v.fairValue() - skew);
        int k = v.dawn() ? dawnFactor : 1;
        long half = k * halfSpread;
        for (int i = 0; i < levels; i++) {
            long jitter = random.nextInt(3);
            long bid = centre - half - i * step - jitter;
            long ask = centre + half + i * step + jitter;
            long dayQ = Math.max(1, qty + random.nextInt((int) Math.max(1, qty / 2)) - qty / 4);
            long q = Math.max(1, dayQ / k);
            if (bid > 0) {
                out.add(new Intent.Place(Order.Side.BUY, Order.Type.LIMIT, bid, q));
            }
            out.add(new Intent.Place(Order.Side.SELL, Order.Type.LIMIT, ask, q));
        }
        return out;
    }
}
