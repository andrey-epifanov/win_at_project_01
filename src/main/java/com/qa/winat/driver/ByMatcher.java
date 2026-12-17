package com.qa.winat.driver;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Internal helper to test a By selector against a WinWindow. */
final class ByMatcher {

    private ByMatcher() {
    }

    static boolean matches(WinWindow w, By by) {
        // All criteria must match (AND).
        for (Map.Entry<By.Kind, String> e : by.criteria().entrySet()) {
            switch (e.getKey()) {
                case XPATH:
                    if (!matchesXPath(w, e.getValue())) {
                        return false;
                    }
                    break;
                case CLASS_NAME:
                    if (!w.className().equals(e.getValue())) {
                        return false;
                    }
                    break;
                case TEXT_EXACT:
                case TITLE_EXACT:
                    if (!w.text().equals(e.getValue())) {
                        return false;
                    }
                    break;
                case TEXT_CONTAINS:
                    if (!w.text().contains(e.getValue())) {
                        return false;
                    }
                    break;
                default:
                    return false;
            }
        }
        return true;
    }

    /**
     * Подмножество XPath: {@code //Class}, {@code //Class[@title='...']},
     * {@code //Class[@text='...']}, {@code //Class[@text contains '...']}.
     * Matches the element's className and (optionally) its text / title.
     */
    static boolean matchesXPath(WinWindow w, String xpath) {
        String p = xpath == null ? "" : xpath.trim();
        if (!p.startsWith("//")) {
            return false;
        }

        // //Class[@attr op 'value'] or //Class
        Pattern re = Pattern.compile("^//([\\w:]+)(?:\\[@([\\w]+) ([^']*) '([^']*)'\\])?$");
        Matcher m = re.matcher(p);
        if (!m.matches()) {
            return false;
        }
        String cls = m.group(1);
        if (!w.className().equals(cls)) {
            return false;
        }
        String attr = m.group(2);
        if (attr == null) {
            return true;
        }
        String op = m.group(3).trim();
        String value = m.group(4);
        String text = w.text();
        switch (attr) {
            case "title":
            case "text":
                if ("=".equals(op)) {
                    return text.equals(value);
                }
                if ("contains".equals(op)) {
                    return text.contains(value);
                }
                return false;
            default:
                return false;
        }
    }
}
