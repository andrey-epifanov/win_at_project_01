package com.qa.winat.driver;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Selector describing HOW to address a window or a child control, in the
 * spirit of Playwright's selector.  A By is declarative and lazy: it is not
 * resolved until a query is run against a scope window.
 *
 * <p><b>Составной селектор.</b> By поддерживает НЕСКОЛЬКО критериев, которые
 * объединяются по И (AND): например {@code By.className("ComboBox")
 * .title("Тип текста")} найдёт только элемент, у которого И класс
 * {@code ComboBox}, И текст (title) равен {@code "Тип текста"}.  Индекс
 * ({@link #nth(int)}) применяется ПОВЕРХ отобранных по всем критериям
 * совпадений.
 *
 * <p><b>XPath.</b> {@link #xpath(String)} поддерживает подмножество XPath для
 * Win32-дерева: {@code //WindowClass}, {@code //Class[@title='...']},
 * {@code //Class[@text='...']}, {@code //Class[@text contains '...']} — адресует
 * по дочерним окнам {@code WinWindow}.  Например
 * {@code By.xpath("//ComboBox[@title='Тип текста']")}.
 *
 * <p>Supported strategies (single):
 *   By.className("Edit")        - Win32 window class (GetClassNameW)
 *   By.title("Поиск ...")       - exact window text / control text
 *   By.text("Поиск")            - alias of title (exact)
 *   By.textContains("XML")      - substring match on text
 *   By.index(n)                 - the n-th match (default 0) among matching siblings
 *   By.xpath("//Class[...]")    - address a descendant by class + optional text predicate
 */
public final class By {

    public enum Kind { CLASS_NAME, TEXT_EXACT, TEXT_CONTAINS, TITLE_EXACT, XPATH }

    private final Map<Kind, String> criteria; // left-to-right insertion; single-key for the legacy case
    private final int index;

    private By(Map<Kind, String> criteria, int index) {
        // Сохраняем порядок вставки (LinkedHashMap), т.к. kind()/value() для
        // составного селектора возвращают ПЕРВЫЙ добавленный критерий.
        this.criteria = Collections.unmodifiableMap(new LinkedHashMap<>(criteria));
        this.index = index;
    }

    private static By single(Kind kind, String value) {
        Map<Kind, String> m = new LinkedHashMap<>();
        m.put(kind, value);
        return new By(m, 0);
    }

    public static By className(String className) {
        return single(Kind.CLASS_NAME, className);
    }

    public static By title(String text) {
        return single(Kind.TITLE_EXACT, text);
    }

    public static By text(String text) {
        return single(Kind.TEXT_EXACT, text);
    }

    public static By textContains(String text) {
        return single(Kind.TEXT_CONTAINS, text);
    }

    /**
     * XPath-локатор по дочернему дереву.  Поддерживает подмножество:
     * {@code //Class}, {@code //Class[@title='...']}, {@code //Class[@text='...']},
     * {@code //Class[@text contains '...']}.  Резолвится через
     * {@code WinWindow.children()} (см. {@code ByMatcher.matchesXPath}).
     */
    public static By xpath(String xpath) {
        return single(Kind.XPATH, xpath);
    }

    /**
     * Добавить критерий className (AND) к текущему селектору.
     * Пример: {@code By.text("Тип текста").andClassName("ComboBox")}.
     */
    public By andClassName(String className) {
        return with(Kind.CLASS_NAME, className);
    }

    /** Добавить критерий title (AND). */
    public By andTitle(String text) {
        return with(Kind.TITLE_EXACT, text);
    }

    /** Добавить критерий text (AND). */
    public By andText(String text) {
        return with(Kind.TEXT_EXACT, text);
    }

    /** Добавить критерий textContains (AND). */
    public By andTextContains(String text) {
        return with(Kind.TEXT_CONTAINS, text);
    }

    private By with(Kind kind, String value) {
        Map<Kind, String> m = new LinkedHashMap<>(criteria);
        m.put(kind, value);
        return new By(m, index);
    }

    /** Pick the n-th matching sibling instead of the first. */
    public By nth(int n) {
        return new By(criteria, n);
    }

    /** Все критерии селектора (class/title/text/...). */
    public Map<Kind, String> criteria() {
        return criteria;
    }

    /** Первый (и для legacy-селекторов единственный) критерий. */
    public Kind kind() {
        // For legacy single-strategy By, return the only criterion kind.
        if (criteria.size() == 1) {
            return criteria.keySet().iterator().next();
        }
        // Composite selector: report the first criterion as the primary kind
        // (kept for backwards compatibility with callers that do switch(kind)).
        return criteria.keySet().iterator().next();
    }

    /** Значение единственного критерия (legacy), или первого по порядку. */
    public String value() {
        if (criteria.size() == 1) {
            return criteria.values().iterator().next();
        }
        return criteria.values().iterator().next();
    }

    public int index() {
        return index;
    }

    /** True, если селектор состоит из одного критерия (legacy-EF). */
    public boolean isSingleKind() {
        return criteria.size() == 1;
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        criteria.forEach((k, v) -> {
            if (sb.length() > 0) {
                sb.append(" AND ");
            }
            sb.append(k).append("(").append(v).append(")");
        });
        sb.append("[#").append(index).append("]");
        return sb.toString();
    }
}
