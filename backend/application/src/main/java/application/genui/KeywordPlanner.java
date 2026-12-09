package application.genui;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * The offline planner: a few ru/en keyword rules that build the same kind of plan the model would. It answers when no
 * key is configured, when the model fails, and in tests. It knows only the words below; anything else gets no plan
 * (and the text answer).
 *
 * <p>Pattern: Adapter of the {@link ScreenPlanner} port (the "template" of ADR-0013, for screens).
 * See docs/adr/0042-mobile-generative-ui.md.
 */
public final class KeywordPlanner implements ScreenPlanner {

    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS;
    private static final Pattern COUPONS = Pattern.compile("купон|coupon", FLAGS);
    private static final Pattern BALANCE = Pattern.compile("баланс|деньг|денег|налич|кэш|сколько у меня|balance|cash|money", FLAGS);
    private static final Pattern PORTFOLIO = Pattern.compile("портфел|позици|держу|владею|portfolio|position|holding|\\bhold\\b|\\bown\\b", FLAGS);
    private static final Pattern TRADES = Pattern.compile("сделк|trade", FLAGS);
    private static final Pattern PRICE = Pattern.compile("график|цен|котировк|chart|price", FLAGS);
    private static final Pattern WEEK = Pattern.compile("недел|week", FLAGS);
    private static final Pattern YEAR = Pattern.compile("\\bгод|year", FLAGS);

    private final Supplier<? extends Collection<String>> instruments;

    public KeywordPlanner(Supplier<? extends Collection<String>> instruments) {
        this.instruments = instruments;
    }

    @Override
    public String origin() {
        return "RULES";
    }

    @Override
    public Optional<ScreenPlan> plan(String question, String lang) {
        if (question == null) {
            return Optional.empty();
        }
        boolean en = "en".equals(lang);
        List<ScreenPlan.Block> blocks = new ArrayList<>();
        String title = null;
        if (COUPONS.matcher(question).find()) {
            int days = WEEK.matcher(question).find() ? 7 : YEAR.matcher(question).find() ? 365 : GenUiCatalog.DEFAULT_DAYS;
            title = en ? "Your coupons" : "Ваши купоны";
            blocks.add(data("summary", en ? "Coupons ahead, total" : "Придёт купонов всего", "coupons.total", days, null, null));
            blocks.add(data("list", en ? "Coupon dates" : "Даты купонов", "coupons.upcoming", days, null, null));
            blocks.add(button(en ? "My bonds" : "Мои облигации", "bonds", null));
        }
        if (PORTFOLIO.matcher(question).find()) {
            title = title != null ? title : en ? "Your portfolio" : "Ваш портфель";
            blocks.add(data("list", en ? "What you hold" : "Что у вас есть", "portfolio.positions", null, null, null));
        }
        if (BALANCE.matcher(question).find()) {
            title = title != null ? title : en ? "Your cash" : "Ваши деньги";
            blocks.add(data("summary", en ? "Cash, SPARK" : "Деньги, SPARK", "account.balance", null, null, null));
        }
        if (TRADES.matcher(question).find()) {
            title = title != null ? title : en ? "Your trades" : "Ваши сделки";
            blocks.add(data("list", en ? "Recent trades" : "Последние сделки", "trades.recent", null, GenUiCatalog.DEFAULT_LIMIT, null));
            blocks.add(button(en ? "Statement" : "Выписка", "statement", null));
        }
        String instrument = mentioned(question);
        if (instrument != null && PRICE.matcher(question).find()) {
            title = title != null ? title : instrument;
            blocks.add(data("chart", en ? "Daily closes" : "Цены закрытия по дням", "price.history", null, null, instrument));
            blocks.add(button(en ? "Open " + instrument : "Открыть " + instrument, "instrument", instrument));
        }
        if (blocks.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new ScreenPlan(title, blocks.subList(0, Math.min(blocks.size(), GenUiCatalog.MAX_BLOCKS))));
    }

    /** An instrument named by its id («SILK-SPARK») or its base asset («silk»). */
    private String mentioned(String question) {
        String q = question.toUpperCase(Locale.ROOT);
        for (String id : instruments.get()) {
            String base = id.contains("-") ? id.substring(0, id.indexOf('-')) : id;
            if (q.contains(id) || Pattern.compile("\\b" + Pattern.quote(base) + "\\b").matcher(q).find()) {
                return id;
            }
        }
        return null;
    }

    private static ScreenPlan.Block data(String type, String title, String source, Integer days, Integer limit, String instrument) {
        return new ScreenPlan.Block(type, title, source, days, limit, instrument, null);
    }

    private static ScreenPlan.Block button(String label, String target, String instrument) {
        return new ScreenPlan.Block("button", label, null, null, null, instrument, target);
    }
}
