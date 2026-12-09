package bots;

import application.Clock;
import application.Telemetry;
import java.util.List;
import java.util.Map;

/**
 * Drives the bots on simulation time: each {@link #tick()} (called every {@code tickMillis} of real time) runs one
 * step per unit of clock speed, and none while the clock is paused. Each market's fair value steps once per bot step.
 * The day phase (dawn or not, ADR-0041) is read once per tick from the simulation clock — never the wall clock.
 */
public final class BotRunner {

    /** The bots of one market and the fair value they share. */
    public record Group(FairValue fairValue, List<TradingBot> bots) {
        public Group {
            bots = List.copyOf(bots);
        }
    }

    private final List<Group> groups;
    private final Clock clock;
    private WorldFeed world;
    private Telemetry telemetry = Telemetry.NONE;

    /** Each bot's step becomes a {@code bot.step} span when a tick is traced (ADR-0043). */
    public BotRunner withTelemetry(Telemetry telemetry) {
        this.telemetry = telemetry;
        return this;
    }

    public BotRunner withWorld(WorldFeed world) {
        this.world = world;
        return this;
    }

    public WorldFeed world() {
        return world;
    }

    public BotRunner(List<Group> groups, Clock clock) {
        this.groups = List.copyOf(groups);
        this.clock = clock;
    }

    /** One market only (M1 shape). */
    public BotRunner(List<TradingBot> bots, FairValue fairValue, Clock clock) {
        this(List.of(new Group(fairValue, bots)), clock);
    }

    public void tick() {
        if (clock.paused()) {
            return;
        }
        if (world != null) {
            world.refreshBonds();
            world.refreshFunds();
        }
        boolean dawn = world != null && world.dawn(clock.now());
        for (int s = 0; s < clock.speed(); s++) {
            for (Group g : groups) {
                long fv = g.fairValue().step();
                for (TradingBot bot : g.bots()) {
                    telemetry.span("bot.step", Map.of("bot.name", bot.name(), "exchange.instrument", bot.instrument()),
                            () -> {
                                bot.step(fv, dawn);
                                return null;
                            });
                }
            }
        }
    }

    public List<TradingBot> bots() {
        return groups.stream().flatMap(g -> g.bots().stream()).toList();
    }

    public List<Group> groups() {
        return groups;
    }

    /** Fair value of the first market. */
    public long fairValue() {
        return groups.getFirst().fairValue().value();
    }
}
