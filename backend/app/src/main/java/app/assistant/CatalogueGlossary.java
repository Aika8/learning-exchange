package app.assistant;

import app.bff.Catalogue;
import application.assistant.GlossaryTerms;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The assistant's glossary (LE-097) over the terms the {@link Catalogue} already loaded from
 * {@code docs/lore/glossary.yaml}: no second read of the file. Every real and lore name, in ru and en, is a key, written
 * the way {@code TemplateAssistant} writes the asked word (lower case, no punctuation, no leading article); a name with
 * a bracket («Налог на доход (ИПН 10%)») is also found without it, and by what the bracket holds («FOMO», «ИПН»): those
 * bracket keys are added after every name, with {@code putIfAbsent}, so they never take a key a name already has.
 *
 * <p>Pattern: Port & Adapter — adapts the BFF catalogue to the application's {@link GlossaryTerms} port.
 * See docs/adr/0013-assistant-llm-with-fallback.md.
 */
public final class CatalogueGlossary implements GlossaryTerms {

    private final Map<String, Catalogue.Term> byName = new LinkedHashMap<>();

    private static final Pattern BRACKET = Pattern.compile("\\(([^()]*)\\)");
    /** A number, maybe with a fraction and a percent sign: «10%», «1,5 %», «2». */
    private static final Pattern NUMBER = Pattern.compile("\\d+(?:[.,]\\d+)?\\s*%?");

    public CatalogueGlossary(Catalogue catalogue) {
        for (Catalogue.Term t : catalogue.terms()) {
            for (String name : names(t)) {
                byName.putIfAbsent(key(name), t);
                byName.putIfAbsent(key(name.replaceAll("\\(.*?\\)", " ")), t);
            }
        }
        for (Catalogue.Term t : catalogue.terms()) {
            for (String name : names(t)) {
                Matcher m = BRACKET.matcher(name);
                while (m.find()) {
                    for (String k : bracketKeys(m.group(1))) {
                        byName.putIfAbsent(k, t);
                    }
                }
            }
        }
        byName.remove("");
    }

    /**
     * The keys of one bracket's text: the text itself unless it is only numbers and percentages («10%»), and an
     * abbreviation in capitals with its numbers dropped («ИПН 10%» → «ипн»). A plain word left after dropping a number
     * («правило 1%» → «правило») is not a key: it is too general to mean this term.
     */
    static List<String> bracketKeys(String inside) {
        String withoutNumbers = NUMBER.matcher(inside).replaceAll(" ");
        if (key(withoutNumbers).isEmpty()) {
            return List.of();
        }
        String abbreviation = withoutNumbers.trim();
        boolean capitals = abbreviation.matches("\\p{Lu}{2,}");
        return capitals ? List.of(key(inside), key(abbreviation)).stream().distinct().toList() : List.of(key(inside));
    }

    private static List<String> names(Catalogue.Term t) {
        List<String> out = new ArrayList<>();
        for (Catalogue.Name n : new Catalogue.Name[] {t.real(), t.lore()}) {
            if (n == null) {
                continue;
            }
            for (String name : new String[] {n.ru(), n.en()}) {
                if (name != null) {
                    out.add(name);
                }
            }
        }
        return out;
    }

    @Override
    public Optional<Term> find(String word, String lang) {
        if (word == null) {
            return Optional.empty();
        }
        boolean en = "en".equals(lang);
        return Optional.ofNullable(byName.get(key(word))).map(t -> new Term(t.id(),
                pick(t.real(), en), pick(t.lore(), en), pick(t.definition(), en)));
    }

    /** Lower case, letters and digits only, hyphens as spaces («stop-loss» = «stop loss»), no leading article. */
    static String key(String s) {
        String k = s.toLowerCase(Locale.ROOT).replace('ё', 'е')
                .replaceAll("[^\\p{L}\\p{N}]", " ").trim().replaceAll("\\s+", " ");
        return k.replaceFirst("^(a|an|the) ", "");
    }

    private static String pick(Catalogue.Name n, boolean en) {
        return n == null ? null : en ? n.en() : n.ru();
    }
}
