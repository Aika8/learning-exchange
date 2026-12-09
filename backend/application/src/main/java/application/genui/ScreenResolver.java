package application.genui;

import application.StatementProjection;
import application.TradingService;
import application.economy.EconomyViews;
import engine.Balance;
import engine.Instrument;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Fills a validated plan with one person's data from the read models. The account id comes from the caller (the
 * bearer token), never from the plan; every number on the screen is produced here, none by a planner.
 *
 * <p>Pattern: Interpreter — each {@link GenUiCatalog.Source} is evaluated against the {@link TradingService}.
 * See docs/adr/0042-mobile-generative-ui.md.
 */
public final class ScreenResolver {

    static final String CASH = "SPARK";
    static final int CHART_CANDLES = 30;

    private final TradingService market;

    public ScreenResolver(TradingService market) {
        this.market = market;
    }

    public Set<String> instruments() {
        return market.instruments().stream().map(Instrument::id).collect(Collectors.toSet());
    }

    public List<Screen.Block> resolve(String accountId, List<PlanValidator.Valid> blocks) {
        List<Screen.Block> out = new ArrayList<>();
        for (PlanValidator.Valid b : blocks) {
            out.add(switch (b.type()) {
                case BUTTON -> Screen.Block.button(b.title(), b.target().id, b.instrument());
                case SUMMARY -> Screen.Block.summary(b.title(), b.source().id, money(accountId, b));
                case LIST -> Screen.Block.list(b.title(), b.source().id, rows(accountId, b));
                case CHART -> Screen.Block.chart(b.title(), b.source().id, quoteOf(b.instrument()).orElse(CASH),
                        market.candles(b.instrument(), CHART_CANDLES).stream()
                                .map(c -> new Screen.Point(c.start(), c.close())).toList());
            });
        }
        return out;
    }

    private Screen.Amount money(String accountId, PlanValidator.Valid b) {
        return switch (b.source()) {
            case ACCOUNT_BALANCE -> new Screen.Amount(market.balances(accountId).stream()
                    .filter(x -> x.asset().equals(CASH)).mapToLong(Balance::total).sum(), CASH);
            case COUPONS_TOTAL -> new Screen.Amount(coupons(accountId, b.days()).stream()
                    .filter(r -> r.amount().asset().equals(CASH)).mapToLong(r -> r.amount().value()).reduce(0, Math::addExact), CASH);
            default -> throw new IllegalArgumentException(b.source().id + " is not MONEY");
        };
    }

    private List<Screen.Row> rows(String accountId, PlanValidator.Valid b) {
        return switch (b.source()) {
            case PORTFOLIO_POSITIONS -> positions(accountId);
            case COUPONS_UPCOMING -> coupons(accountId, b.days());
            case TRADES_RECENT -> trades(accountId, b.limit());
            default -> throw new IllegalArgumentException(b.source().id + " is not ROWS");
        };
    }

    /** Every non-cash asset I hold, with the last price of its instrument against cash (when it has traded). */
    private List<Screen.Row> positions(String accountId) {
        List<Screen.Row> out = new ArrayList<>();
        for (Balance bal : market.balances(accountId)) {
            if (bal.asset().equals(CASH) || bal.total() <= 0) {
                continue;
            }
            Optional<Instrument> ins = market.instruments().stream()
                    .filter(i -> i.base().equals(bal.asset()) && i.quote().equals(CASH)).findFirst();
            Screen.Amount last = ins.flatMap(i -> market.lastPrice(i.id()))
                    .map(p -> new Screen.Amount(p, CASH)).orElse(null);
            out.add(new Screen.Row(ins.map(Instrument::id).orElse(bal.asset()), last, bal.total(), null, null));
        }
        return out;
    }

    /**
     * Coupons ahead within {@code days} bank days on bonds I hold, from the coupon calendar. Expected amount = the
     * per-unit coupon × units I hold now (the same product the payout uses); a defaulted bond pays none, so it is left out.
     */
    private List<Screen.Row> coupons(String accountId, int days) {
        long now = market.clock().now();
        long to = now + Math.multiplyExact((long) days, market.savingsProduct().dayMillis());
        Map<String, Long> held = new HashMap<>();
        market.balances(accountId).forEach(x -> held.put(x.asset(), x.total()));
        Set<String> defaulted = market.bonds().stream().filter(x -> "DEFAULTED".equals(x.status()))
                .map(EconomyViews.Bond::instrument).collect(Collectors.toSet());
        Map<String, Instrument> byId = market.instruments().stream().collect(Collectors.toMap(Instrument::id, i -> i));
        List<Screen.Row> out = new ArrayList<>();
        for (EconomyViews.CalendarEntry e : market.calendar(now, to)) {
            Instrument ins = byId.get(e.instrument());
            if (!"COUPON".equals(e.kind()) || e.done() || e.actual() == null || ins == null || defaulted.contains(e.instrument())) {
                continue;
            }
            long units = held.getOrDefault(ins.base(), 0L);
            if (units > 0) {
                out.add(new Screen.Row(e.instrument(), new Screen.Amount(Math.multiplyExact(e.actual(), units), ins.quote()),
                        units, e.at(), null));
            }
        }
        return out;
    }

    private List<Screen.Row> trades(String accountId, int limit) {
        List<StatementProjection.Line> lines = market.statement(accountId, 0, market.clock().now() + 1).lines();
        List<Screen.Row> out = new ArrayList<>();
        for (int i = lines.size() - 1; i >= 0 && out.size() < limit; i--) {
            StatementProjection.Line l = lines.get(i);
            if (l.kind() == StatementProjection.Kind.TRADE) {
                out.add(new Screen.Row(l.instrument(), l.price() == null ? null : new Screen.Amount(l.price(), l.asset()),
                        l.qty(), l.ts(), l.side() == null ? null : l.side().name()));
            }
        }
        return out;
    }

    private Optional<String> quoteOf(String instrument) {
        return market.instruments().stream().filter(i -> i.id().equals(instrument)).map(Instrument::quote).findFirst();
    }
}
