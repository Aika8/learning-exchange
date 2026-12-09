package application.genui;

import application.StatementProjection;
import application.TradingService;
import application.economy.EconomyViews;
import application.CandleProjection;
import engine.Balance;
import engine.Instrument;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A {@link TradingService} that answers only what the screen resolver reads, from fields the test sets; any other call
 * fails the test. A dynamic proxy keeps it short (the port has ~50 methods).
 */
final class FakeMarket {

    static final long DAY = 60_000;

    long now = 1_000_000;
    final List<Instrument> instruments = List.of(
            new Instrument("SILK-SPARK", "SILK", "SPARK", 10, 1),
            new Instrument("GBND-SPARK", "GBND", "SPARK", 10, 1),
            new Instrument("CBND-SPARK", "CBND", "SPARK", 10, 1));
    final Map<String, List<Balance>> balances = new HashMap<>();
    final Map<String, Long> lastPrices = new HashMap<>();
    final List<EconomyViews.CalendarEntry> calendar = new ArrayList<>();
    final List<String> defaulted = new ArrayList<>();
    final List<StatementProjection.Line> lines = new ArrayList<>();
    final List<CandleProjection.Candle> candles = new ArrayList<>();
    final List<String> calls = new ArrayList<>();
    long[] calendarAsked;

    TradingService service() {
        return (TradingService) Proxy.newProxyInstance(TradingService.class.getClassLoader(), new Class<?>[] {TradingService.class},
                (proxy, m, args) -> {
                    calls.add(m.getName() + (args != null && args.length > 0 && args[0] instanceof String s ? ":" + s : ""));
                    return switch (m.getName()) {
                        case "instruments" -> instruments;
                        case "balances" -> balances.getOrDefault((String) args[0], List.of());
                        case "lastPrice" -> Optional.ofNullable(lastPrices.get((String) args[0]));
                        case "clock" -> new TradingService.ClockState(now, false, 1);
                        case "savingsProduct" -> new TradingService.SavingsProduct("SPARK", 500, DAY);
                        case "calendar" -> {
                            calendarAsked = new long[] {(long) args[0], (long) args[1]};
                            yield calendar.stream().filter(e -> e.at() >= (long) args[0] && e.at() <= (long) args[1]).toList();
                        }
                        case "bonds" -> defaulted.stream().map(FakeMarket::defaultedBond).toList();
                        case "statement" -> new StatementProjection.Statement((long) args[1], (long) args[2], "SPARK", lines,
                                new StatementProjection.Totals(0, 0, 0, 1000, 0, 0, 0, 0));
                        case "candles" -> candles;
                        case "toString" -> "FakeMarket";
                        default -> throw new AssertionError("the resolver must not call " + m.getName());
                    };
                });
    }

    static EconomyViews.Bond defaultedBond(String instrument) {
        return new EconomyViews.Bond(instrument, "issuer", 10_000, 800, 4, 500, 0, "BB", "DEFAULTED", null, 9_000, 900,
                300, null, 1, 3, 800, 500);
    }

    static EconomyViews.CalendarEntry coupon(long at, String instrument, long perUnit) {
        return new EconomyViews.CalendarEntry(at, "COUPON", instrument, false, null, perUnit, null, null);
    }
}
