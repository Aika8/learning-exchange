package application.review;

import application.economy.Funds;
import application.economy.Securities;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Idea A8 of the field guide (docs/teaching/field-guide-lessons.md): several positions on the same goods are one bet.
 * The catalogue has no sector yet, so the theme is the underlying company, seen through the funds (LE-306,
 * DECISIONS.md). A pure function of what the caller hands in: no clock, no I/O. It names a concentration, it does
 * not advise.
 *
 * <p>A stock ({@link Securities#COMPANIES}) counts fully for its company: {@code qty × price}. A fund unit
 * ({@link Funds#FUNDS}) counts for each company it holds by {@code qty × holding × price / units}, and for the fund's
 * cash by {@code qty × cash / units}. Bonds, FX, cash and anything else are outside. Only positive quantities count
 * (spot is long-only); a position whose price is unknown, or a fund with no units outstanding, is left out.
 *
 * <p>Rounding: every division rounds down. The look-through value is the sum of the company exposures, so they add up
 * to it exactly. The fund cash share is reported apart, and so is the premium: what the fund units are worth at their
 * last price minus their look-through (holdings and cash); it also takes the rounding remainders (under one minor unit
 * per fund and holding), so {@code lookThroughValue + fundCash + premium} is the market value of the positions in
 * scope. Shares are basis points of the look-through value, rounded down.
 */
public final class ThemeExposure {

    /** "One bet": a company that at least two positions feed and that is at least 60% of the look-through value. */
    public static final long ONE_BET_BPS = 6_000;

    private ThemeExposure() {
    }

    /**
     * A fund now: units outstanding (outside custody), the current holdings in custody (base asset → qty) and the
     * custody cash, SPARK minor units. The caller reads them from the ledger.
     */
    public record FundState(long units, Map<String, Long> holdings, long cash) {}

    /**
     * @param company   the company's stock instrument (e.g. SILK-SPARK)
     * @param exposure  minor units
     * @param shareBps  of the look-through value
     * @param positions how many positions (instruments) feed it
     */
    public record Theme(String company, long exposure, long shareBps, int positions, boolean oneBet) {}

    /**
     * @param themes           per company, ordered by instrument
     * @param lookThroughValue sum of the exposures
     * @param fundCash         the positions' share of the funds' cash
     * @param premium          fund units at their last price minus their look-through (may be negative: a discount)
     */
    public record Report(List<Theme> themes, long lookThroughValue, long fundCash, long premium) {}

    /**
     * @param positions instrument → qty held
     * @param prices    instrument → last price, minor units
     * @param funds     fund instrument → its state now
     */
    public static Report at(Map<String, Long> positions, Map<String, Long> prices, Map<String, FundState> funds) {
        Map<String, Long> exposure = new TreeMap<>();
        Map<String, Integer> feeders = new TreeMap<>();
        long fundCash = 0;
        long premium = 0;
        for (Map.Entry<String, Long> p : new TreeMap<>(positions).entrySet()) {
            String instrument = p.getKey();
            long qty = p.getValue();
            if (qty <= 0) {
                continue;
            }
            if (isStock(instrument)) {
                Long price = prices.get(instrument);
                if (price == null) {
                    continue;
                }
                add(exposure, feeders, instrument, Math.multiplyExact(qty, price));
            } else if (Funds.fund(instrument).isPresent()) {
                FundState state = funds.get(instrument);
                Long unitPrice = prices.get(instrument);
                if (state == null || state.units() <= 0 || unitPrice == null) {
                    continue;
                }
                long lookThrough = 0;
                for (Map.Entry<String, Long> h : new TreeMap<>(state.holdings()).entrySet()) {
                    String company = Funds.MARKET_OF.get(h.getKey());
                    Long price = company == null ? null : prices.get(company);
                    if (price == null || h.getValue() <= 0) {
                        continue;
                    }
                    long part = Math.multiplyExact(Math.multiplyExact(qty, h.getValue()), price) / state.units();
                    add(exposure, feeders, company, part);
                    lookThrough += part;
                }
                long cash = Math.multiplyExact(qty, Math.max(0, state.cash())) / state.units();
                fundCash += cash;
                premium += Math.multiplyExact(qty, unitPrice) - lookThrough - cash;
            }
        }
        long total = exposure.values().stream().mapToLong(Long::longValue).sum();
        List<Theme> themes = exposure.entrySet().stream().map(e -> {
            long share = total == 0 ? 0 : Math.multiplyExact(e.getValue(), 10_000L) / total;
            int n = feeders.get(e.getKey());
            return new Theme(e.getKey(), e.getValue(), share, n, n >= 2 && share >= ONE_BET_BPS);
        }).toList();
        return new Report(themes, total, fundCash, premium);
    }

    private static boolean isStock(String instrument) {
        return Securities.COMPANIES.stream().anyMatch(c -> c.instrument().equals(instrument));
    }

    private static void add(Map<String, Long> exposure, Map<String, Integer> feeders, String company, long amount) {
        exposure.merge(company, amount, Math::addExact);
        feeders.merge(company, 1, Integer::sum);
    }
}
