package application.assistant;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The assistant without a key: picks a topic by keywords and fills fixed ru/en sentences with the computed facts.
 * Always available, deterministic, used in tests and in the demo.
 *
 * <p>Pattern: Template-based adapter of the {@link Assistant} port and the fallback of {@link FallbackAssistant}.
 * See docs/adr/0013-assistant-llm-with-fallback.md.
 */
public final class TemplateAssistant implements Assistant {

    enum Topic { EXPECTATIONS, COSTS, GAME, SUMMARY }

    /** Words that may come before the question words without making it another question: «а что такое…», «can you explain…». */
    private static final String LEAD_IN_WORDS = "а|ну|и|так|скажи|скажите|подскажи|подскажите|пожалуйста|объясните"
            + "|so|and|ok|okay|please|can\\s+you|could\\s+you|tell\\s+me";

    /** AUTO-20261129-4: politeness words dropped from both ends of the asked phrase: «объясни, пожалуйста» asks no term. */
    private static final String POLITENESS_WORDS = "пожалуйста|please";
    private static final Pattern POLITENESS_AT_ENDS = Pattern.compile(
            "^(?:(?:" + POLITENESS_WORDS + ")(?:\\s+|$))+|(?:(?:^|\\s+)(?:" + POLITENESS_WORDS + "))+$");

    /**
     * AUTO-20261130-3: the question words of a question nested after «объясни» / «explain»: «объясни, что такое спред».
     * Bare «what» counts only with a trailing word ({@link #NESTED_QUESTION_TAIL}): «explain what happened» stays ordinary.
     * «как», «почему», «how», «why» are not here: «объясни, как прошла сессия» is an ordinary question (LE-406).
     * «what's» is matched as «what s»: the asked phrase has its apostrophes turned into spaces by then.
     */
    private static final String NESTED_QUESTION_WORDS = "что такое|что значит|что означает|what is|what s|what are|what does";
    /** AUTO-20261130-3: the words that close a nested term question: «explain what a spread is», «what spread means». */
    private static final String NESTED_QUESTION_TAIL = "is|are|means|mean|значит|означает";
    private static final Pattern NESTED_QUESTION = Pattern.compile(
            "^(?:(?:" + NESTED_QUESTION_WORDS + ")\\s+(.+?)(?:\\s+(?:" + NESTED_QUESTION_TAIL + "))?"
            + "|what\\s+(.+?)\\s+(?:" + NESTED_QUESTION_TAIL + "))$");

    /**
     * «What is X?» in ru and en, the question words starting the question after lead-ins; group 1 is what follows them.
     * AUTO-20261202-2: «what are» too, so «What are fees?» reaches the plural and synonym lookups.
     */
    private static final Pattern TERM_QUESTION = Pattern.compile(
            "(?s)[^\\p{L}\\p{N}]*(?:(?:" + LEAD_IN_WORDS + ")[^\\p{L}\\p{N}]+)*"
            + "(?:что такое|что значит|что означает|объясните|объясни|what is|what are|what's|what does|explain|meaning of)"
            + "[^\\p{L}\\p{N}]+(.*)");

    /** A phrase that starts with a question word asks how or why, not for a word: «объясни, как прошла сессия». */
    private static final Pattern STARTS_WITH_QUESTION_WORD = Pattern.compile(
            "(?U)^(?:как|каким|какой|какая|какие|почему|зачем|что|сколько|где|когда|how|why|what|when|where|which|who)\\b.*");

    /** The question is also about the asker's own numbers: «my», «мой», «я», «потерял», «заплатил»… */
    private static final Pattern ABOUT_ME = Pattern.compile(
            "(?U)(?s).*\\b(?:my|mine|i|me|lost|paid|мой|моя|моё|мое|мои|моего|моей|моих|моим|моими|я|мне|меня|мной"
            + "|потерял\\w*|заплатил\\w*)\\b.*");

    /**
     * AUTO-20261130-20: pronouns, demonstratives and everyday words that a peeled phrase like «explain what this is»,
     * «what's going on», «что значит этот результат» is made of. Such a phrase (optionally followed by one noun:
     * «этот результат», «the problem») is an ordinary question, not an unknown term. AUTO-20261202-2: «you», «they»,
     * «we» and their possessives «your», «their», «our» too, since «what are» starts a term question: «What are you
     * doing?» peels to «you doing», «What are your fees?» to «your fees». AUTO-20261202-5: up to three
     * {@link #FILLER_WORDS} may close it too: «it all about», «this all for», «это всё вообще». AUTO-20261209-4: a
     * leading «all», «всё» or «все» may stand before the pronoun («all this», «всё это»), but «все сделки» stays a term.
     * AUTO-20261209-24: «all of» too («all of this»), but «all of a sudden» stays a term.
     */
    private static final String NOT_A_TERM_WORDS = "it|you|they|we|your|their|our|going on|happening|problem|происходит|"
            + Demonstrative.WORDS;
    /** AUTO-20261202-5: words that add no term to a pronoun phrase: «what is it all about», «что значит это всё вообще». */
    private static final String FILLER_WORDS = "all|about|for|of|вообще|всё|все";
    private static final Pattern NOT_A_TERM = Pattern.compile(
            "(?U)^(?:(?:all\\s+of|" + Demonstrative.ALL + ")\\s+)?(?:" + NOT_A_TERM_WORDS + ")(?:\\s+[\\p{L}\\p{N}-]+)?"
            + "(?:\\s+(?:" + FILLER_WORDS + ")){0,3}$");

    /**
     * AUTO-20261130-25: the demonstratives that may stand before a term: «что значит этот спред», «what does this
     * spread mean». Also part of {@link #NOT_A_TERM_WORDS}, so one list serves both rules.
     */
    private static final class Demonstrative {
        static final String WORDS = "this|that|these|those|этот|эта|это|эти|то";
        /** A demonstrative followed by more words; group 1 is the rest of the phrase. */
        static final Pattern FIRST = Pattern.compile("(?U)^(?:" + WORDS + ")\\s+(.+)$");
        /** AUTO-20261209-4: the «all» that may stand before a demonstrative: «all this», «всё это», «все эти спреды». */
        static final String ALL = "all|всё|все";
        /** AUTO-20261209-25: «all» followed by a demonstrative phrase; group 1 is that phrase («these spreads»). */
        static final Pattern ALL_FIRST = Pattern.compile("(?U)^(?:" + ALL + ")\\s+((?:" + WORDS + ")\\s+.+)$");
    }

    /** The longest phrase (in words) tried as a term name; the glossary's longest names have four words. */
    private static final int MAX_TERM_WORDS = 4;

    /**
     * AUTO-20261130-24: everyday names a newcomer uses for a glossary term, mapped to a name the glossary knows. Keys are
     * written like the asked phrase with hyphens as spaces («стоп-заявка» = «стоп заявка»). The one place for synonyms:
     * the glossary data keeps only the real and lore names.
     */
    private static final Map<String, String> SYNONYMS = Map.of(
            "stop order", "stop-loss",
            "stop orders", "stop-loss",
            "стоп заявка", "stop-loss",
            "стоп заявки", "stop-loss",
            "стоп ордер", "stop-loss");

    /**
     * AUTO-20261201-3: singular forms to try for a word asked in the plural, in order — English drops a final «es»,
     * then a final «s» (`stop-losses` → `stop-loss`, `fees` → `fee`); Russian drops a final «ы» or turns a final «и»
     * into «я» or «а» (`спреды` → `спред`, `комиссии` → `комиссия`, `заявки` → `заявка`); after г, к, х, ж, ш, ч, щ
     * it also drops the final «и», last (AUTO-20261202-7: `налоги` → `налог`, `риски` → `риск`, `банки` → `банк`).
     * Empty for any other ending.
     * A crude rule on purpose: a wrong form simply finds nothing in the glossary.
     */
    /** AUTO-20261202-7: the letters after which a Russian masculine noun forms its plural in «-и», not «-ы». */
    private static final String AFTER_VELAR_OR_HUSHING = "гкхжшчщ";

    static List<String> singulars(String word) {
        List<String> out = new ArrayList<>();
        if (word.endsWith("es")) {
            out.add(word.substring(0, word.length() - 2));
        }
        if (word.endsWith("s")) {
            out.add(word.substring(0, word.length() - 1));
        }
        if (word.endsWith("ы")) {
            out.add(word.substring(0, word.length() - 1));
        }
        if (word.endsWith("и")) {
            String stem = word.substring(0, word.length() - 1);
            out.add(stem + "я");
            out.add(stem + "а");
            if (!stem.isEmpty() && AFTER_VELAR_OR_HUSHING.indexOf(stem.charAt(stem.length() - 1)) >= 0) {
                out.add(stem);
            }
        }
        out.removeIf(String::isEmpty);
        return out;
    }

    private final GlossaryTerms glossary;
    /** False for the old constructor: a term question then gets the usual answer, with no «I don't know that word». */
    private final boolean hasGlossary;

    /** Without a glossary: term questions get the usual answer from the numbers, as before LE-096. */
    public TemplateAssistant() {
        this.glossary = GlossaryTerms.empty();
        this.hasGlossary = false;
    }

    /** With a glossary: «what is X?» answers with X's name and definition, or says the word is unknown. */
    public TemplateAssistant(GlossaryTerms glossary) {
        this.glossary = glossary == null ? GlossaryTerms.empty() : glossary;
        this.hasGlossary = glossary != null;
    }

    @Override
    public Answer answer(Question q, Facts f) {
        boolean en = q.english();
        List<String> parts = new ArrayList<>();
        if (new AdviceGuard().asksForAdvice(q.text())) {
            parts.add(en ? "I don't say what to buy or sell. Here is what your own numbers show."
                    : "Я не говорю, что покупать или продавать. Вот что показывают ваши собственные цифры.");
        }
        Optional<String> asked = termAsked(q.text());
        if (asked.isPresent()) {
            Optional<GlossaryTerms.Term> term = lookUp(asked.get(), q.lang());
            if (term.isPresent()) {
                parts.add(define(term.get(), q.persona()));
                if (!aboutMe(asked.get())) {
                    return new Answer(String.join(" ", parts), Source.TEMPLATE, null, Assistant.disclaimer(q.lang()), false, f.facts());
                }
            } else if (hasGlossary && looksLikeATerm(asked.get())) {
                parts.add(en ? "I don't know that word yet — here are your numbers."
                        : "Этого слова я пока не знаю — вот ваши цифры.");
            }
        }
        topicNumbers(q, f, en, parts);
        return new Answer(String.join(" ", parts), Source.TEMPLATE, null, Assistant.disclaimer(q.lang()), false, f.facts());
    }

    private static void topicNumbers(Question q, Facts f, boolean en, List<String> parts) {
        switch (topic(q, f)) {
            case EXPECTATIONS -> expectations(f, en, parts);
            case COSTS -> costs(f, en, parts);
            case GAME -> game(f, en, parts);
            case SUMMARY -> summary(f, en, parts);
        }
    }

    /**
     * LE-406: an asked phrase not found in the glossary counts as an unknown word only when it is short enough to be a
     * term (at most {@link #MAX_TERM_WORDS} words), does not start with a question word, is not made of
     * {@link #NOT_A_TERM_WORDS} (AUTO-20261130-20) and is not about the asker's own numbers; otherwise the question
     * is an ordinary one («What is my result?»).
     */
    static boolean looksLikeATerm(String asked) {
        return asked.split(" ").length <= MAX_TERM_WORDS
                && !STARTS_WITH_QUESTION_WORD.matcher(asked).matches()
                && !NOT_A_TERM.matcher(asked).matches()
                && !aboutMe(asked);
    }

    /** LE-406: «что такое спред и сколько я на нём потерял» also asks for the asker's numbers after the definition. */
    static boolean aboutMe(String asked) {
        return ABOUT_ME.matcher(asked).matches();
    }

    /** The phrase after «что такое» / «what is» etc., lower-cased; empty when the question is not about a term. */
    static Optional<String> termAsked(String text) {
        if (text == null) {
            return Optional.empty();
        }
        Matcher m = TERM_QUESTION.matcher(plainApostrophes(text).toLowerCase(Locale.ROOT));
        if (!m.matches()) {
            return Optional.empty();
        }
        String rest = m.group(1).replaceAll("[^\\p{L}\\p{N}\\s-]", " ").trim().replaceAll("\\s+", " ");
        rest = POLITENESS_AT_ENDS.matcher(rest).replaceAll("").trim();
        Matcher nested = NESTED_QUESTION.matcher(rest);
        if (nested.matches()) {
            rest = nested.group(1) != null ? nested.group(1) : nested.group(2);
            // «что такое, пожалуйста, спред»: the politeness word reaches an end of the phrase only after the peel.
            rest = POLITENESS_AT_ENDS.matcher(rest).replaceAll("").trim();
        }
        rest = rest.replaceFirst("^(a|an|the)\\s+", "");
        return rest.isEmpty() ? Optional.empty() : Optional.of(rest);
    }

    /** AUTO-20261130-2: phone keyboards type «What’s»; the typographic apostrophes become the ASCII one before matching. */
    private static String plainApostrophes(String text) {
        return text.replaceAll("[\u2019\u2018\u02BC\u2032]", "'");
    }

    /**
     * Tries the asked phrase from its longest start to its first word, so «спред и почему я теряю деньги» and
     * «what does spread mean» still find «спред» / «spread», and «stop loss order» finds «stop loss». A phrase that is
     * one of the {@link #SYNONYMS} is looked up by the name it stands for (AUTO-20261130-24). When nothing matches as
     * typed, the same starts are tried with a singular last word («спреды», «stop-losses»).
     */
    private Optional<GlossaryTerms.Term> lookUp(String asked, String lang) {
        Optional<GlossaryTerms.Term> term = lookUpWords(asked, lang);
        if (term.isEmpty()) {
            // AUTO-20261209-25: «all these spreads», «все эти спреды» — first drop the «all» before the demonstrative.
            Matcher all = Demonstrative.ALL_FIRST.matcher(asked);
            String phrase = all.matches() ? all.group(1) : asked;
            // AUTO-20261130-25: «этот спред», «this spread mean» — once more without the leading demonstrative.
            Matcher m = Demonstrative.FIRST.matcher(phrase);
            if (m.matches()) {
                term = lookUpWords(m.group(1), lang);
            }
        }
        return term;
    }

    private Optional<GlossaryTerms.Term> lookUpWords(String asked, String lang) {
        String[] words = asked.split(" ");
        for (int n = Math.min(words.length, MAX_TERM_WORDS); n >= 1; n--) {
            String phrase = String.join(" ", Arrays.copyOf(words, n));
            Optional<GlossaryTerms.Term> term = glossary.find(phrase, lang);
            if (term.isEmpty()) {
                String name = SYNONYMS.get(phrase.replace('-', ' ').replaceAll("\\s+", " ").trim());
                if (name != null) {
                    term = glossary.find(name, lang);
                }
            }
            if (term.isPresent()) {
                return term;
            }
        }
        // AUTO-20261201-3: nothing as typed — once more with the last word of each start in a singular form.
        for (int n = Math.min(words.length, MAX_TERM_WORDS); n >= 1; n--) {
            String head = String.join(" ", Arrays.copyOf(words, n - 1));
            for (String last : singulars(words[n - 1])) {
                Optional<GlossaryTerms.Term> term = glossary.find(head.isEmpty() ? last : head + " " + last, lang);
                if (term.isPresent()) {
                    return term;
                }
            }
        }
        return Optional.empty();
    }

    private static String define(GlossaryTerms.Term t, Persona persona) {
        return persona == Persona.CHRONICLER
                ? t.loreName() + " (" + t.realName() + ") — " + t.definition()
                : t.realName() + " — " + t.definition();
    }

    static Topic topic(Question q, Facts f) {
        String t = q.text() == null ? "" : q.text().toLowerCase(Locale.ROOT);
        if (t.matches("(?s).*(ожидан|прогноз|консенсус|сюрприз|неожидан|expect|consensus|surprise|forecast).*")) {
            return Topic.EXPECTATIONS;
        }
        if (t.matches("(?s).*(комисс|спред|издерж|налог|fee|spread|cost|tax).*")) {
            return Topic.COSTS;
        }
        if (q.persona() == Persona.CHRONICLER && !f.startingWith("game.").isEmpty()) {
            return Topic.GAME;
        }
        return Topic.SUMMARY;
    }

    private static void expectations(Facts f, boolean en, List<String> out) {
        int start = out.size();
        f.number("rate.last.actualBps").ifPresent(actual -> {
            long consensus = f.number("rate.last.consensusBps").orElse(actual);
            long diff = actual - consensus;
            out.add(en
                    ? "The central bank set the rate at " + pct(actual) + " against a consensus of " + pct(consensus)
                    + (diff == 0 ? ": no surprise." : ": a surprise of " + signedBps(diff) + ".")
                    : "ЦБ установил ставку " + pct(actual) + " при консенсусе " + pct(consensus)
                    + (diff == 0 ? ": без сюрприза." : ": сюрприз " + signedBps(diff) + "."));
        });
        for (Facts.Fact r : f.startingWith("report.")) {
            String instrument = r.key().substring("report.".length(), r.key().lastIndexOf('.'));
            long s = Long.parseLong(r.value());
            out.add(en
                    ? instrument + " reported " + (s >= 0 ? "above" : "below") + " the consensus by " + pct(Math.abs(s)) + "."
                    : instrument + ": отчёт " + (s >= 0 ? "выше" : "ниже") + " консенсуса на " + pct(Math.abs(s)) + ".");
        }
        if (out.size() == start) {
            out.add(en ? "No rate decision or company report with a consensus yet."
                    : "Пока не было решения по ставке или отчёта компании с консенсусом.");
        }
        out.add(en ? "Prices move on the difference between the news and what was expected, not on the news alone."
                : "Цены двигает разница между новостью и ожиданием, а не сама новость.");
    }

    private static void costs(Facts f, boolean en, List<String> out) {
        long fees = f.number("statement.fees").orElse(0L);
        long spread = f.number("statement.spreadPaid").orElse(0L);
        long tax = f.number("statement.tax").orElse(0L);
        out.add(en
                ? "In this period you paid " + money(fees) + " SPARK in fees and about " + money(spread)
                + " SPARK in spread; tax due on the profit is " + money(tax) + " SPARK."
                : "За период вы заплатили " + money(fees) + " SPARK комиссий и около " + money(spread)
                + " SPARK спреда; налог с прибыли — " + money(tax) + " SPARK.");
        out.add(en
                ? "The spread is the gap between the best buy and sell prices; here, how much you gave up against the middle between them."
                : "Спред — разница между лучшей ценой покупки и продажи; здесь — сколько вы отдали против середины между ними.");
    }

    private static void summary(Facts f, boolean en, List<String> out) {
        long orders = f.number("review.orders").orElse(0L);
        if (orders == 0) {
            out.add(en ? "You have no orders in this period yet." : "В этом периоде у вас ещё нет заявок.");
        } else {
            long wins = f.number("review.wins").orElse(0L);
            long result = f.number("review.result").orElse(0L);
            out.add(en
                    ? orders + " orders, " + wins + " in profit; the result if everything were closed at the last price is " + signedMoney(result) + " SPARK."
                    : orders + " " + RuPlural.of(orders, "заявка", "заявки", "заявок") + ", " + wins + " в плюсе; результат, если бы всё закрыть по последней цене, " + signedMoney(result) + " SPARK.");
            f.number("review.expectancyRx100").ifPresent(r -> out.add(en
                    ? "Average result per planned risk: " + rx(r) + " R."
                    : "Средний результат на запланированный риск: " + rx(r) + " R."));
            f.get("review.worstMood").ifPresent(m -> out.add(en
                    ? "Your weakest mood group: " + m.value() + "."
                    : "Слабее всего ваши сделки с настроением " + m.value() + "."));
        }
        costs(f, en, out);
    }

    private static void game(Facts f, boolean en, List<String> out) {
        long voyages = f.number("game.voyages").orElse(0L);
        long wins = f.number("game.wins").orElse(0L);
        long result = f.number("game.result").orElse(0L);
        out.add(en
                ? "The chronicle of the day: " + voyages + " voyages, " + wins + " came home with profit, " + signedMoney(result) + " SPARK in all."
                : "Летопись дня: рейсов " + voyages + ", с прибылью вернулись " + wins + ", итог " + signedMoney(result) + " SPARK.");
        f.number("game.expectancyRx100").ifPresent(r -> out.add(en
                ? "On average a voyage brought " + rx(r) + " R."
                : "В среднем рейс принёс " + rx(r) + " R."));
        long fees = f.number("game.fees").orElse(0L) + f.number("game.spreadPaid").orElse(0L);
        out.add(en ? "The harbour took " + money(fees) + " SPARK in fees and spread."
                : "Гавань взяла " + money(fees) + " SPARK пошлин и спреда.");
        f.number("game.dayReturnBps").ifPresent(d -> f.number("game.basketReturnBps").ifPresent(b -> out.add(en
                ? "Your day: " + signedBps(d) + "; Grandma Vetla's basket: " + signedBps(b) + "."
                : "Ваш день: " + signedBps(d) + "; корзина Бабушки Ветлы: " + signedBps(b) + ".")));
        f.number("game.gapsThroughStop").filter(g -> g > 0).ifPresent(g -> out.add(en
                ? "Gaps through the Anchor: " + g + " — a stop is a price to try, not a promise."
                : "Гэпов сквозь Якорь: " + g + " — стоп обещает попытку, а не цену."));
    }

    static String money(long minor) {
        long abs = Math.abs(minor);
        return (minor < 0 ? "−" : "") + abs / 100 + "." + String.format("%02d", abs % 100);
    }

    static String signedMoney(long minor) {
        return (minor > 0 ? "+" : "") + money(minor);
    }

    static String pct(long bps) {
        return bps / 100 + "." + String.format("%02d", Math.abs(bps % 100)) + "%";
    }

    static String signedBps(long bps) {
        return (bps > 0 ? "+" : bps < 0 ? "−" : "") + pct(Math.abs(bps));
    }

    static String rx(long rx100) {
        return (rx100 < 0 ? "−" : "") + Math.abs(rx100) / 100 + "." + String.format("%02d", Math.abs(rx100) % 100);
    }
}
