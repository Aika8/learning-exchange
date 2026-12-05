package bots;

import java.util.List;
import java.util.Map;

/**
 * Parsed {@code bots.yaml}: one or more markets, each with its fair value and its bots, and the dawn factor K every
 * market maker applies in the first quarter of a sim day (ADR-0041; 1 switches dawn off).
 */
public record BotConfig(long seed, long tickMillis, List<MarketConfig> markets, int dawnFactor) {

    /** K of ADR-0041 when {@code bots.yaml} has no {@code dawnFactor}: at dawn makers quote 3× wider and 1/3 the size. */
    public static final int DEFAULT_DAWN_FACTOR = 3;

    public BotConfig {
        if (dawnFactor < 1) {
            throw new IllegalArgumentException("dawnFactor in bots.yaml must be 1 or more, got " + dawnFactor);
        }
    }

    public BotConfig(long seed, long tickMillis, List<MarketConfig> markets) {
        this(seed, tickMillis, markets, DEFAULT_DAWN_FACTOR);
    }

    public record FairValueConfig(long start, double volatilityBps, long floor) {}

    /** The bots of one instrument and the fair value they quote around. */
    public record MarketConfig(String instrument, FairValueConfig fairValue, List<BotSpec> bots) {}

    /** One line of the file: {@code count} bots of one strategy with its parameters and their starting capital. */
    public record BotSpec(String name, String strategy, int count, Map<String, Long> capital, Map<String, Object> params) {}

    /** The first market (M1 files have only one). */
    public MarketConfig market() {
        return markets.getFirst();
    }
}
