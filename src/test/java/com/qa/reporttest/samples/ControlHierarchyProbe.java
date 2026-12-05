package com.qa.reporttest.samples;

import com.qa.winat.driver.WinWindow;
import com.qa.winat.robot.ControlClasses;

import java.util.ArrayList;
import java.util.List;

/**
 * Помощник для просмотра/диагностики дерева реальных контролов: печатает
 * классы, тексты и прямоугольники потомков, чтобы понять, какие контролы
 * реально существуют и как их искать (HWND-first).
 */
final class ControlHierarchyProbe {

    private ControlHierarchyProbe() {
    }

    /** Вернуть строку для печати дерева потомков {@code root}. */
    static String dump(WinWindow root) {
        StringBuilder sb = new StringBuilder();
        dump(root, 0, sb);
        return sb.toString();
    }

    private static void dump(WinWindow w, int depth, StringBuilder sb) {
        String indent = "  ".repeat(depth);
        int[] r = w.rect();
        String cls = w.className();
        String kind = ControlClasses.describe(cls);
        String input = ControlClasses.isInput(w) ? " [input]" : "";
        sb.append(indent)
                .append(kind).append(" (class='").append(cls).append("')").append(input)
                .append(" rect=").append(r[0]).append(",").append(r[1])
                .append(" ").append(r[2] - r[0]).append("x").append(r[3] - r[1])
                .append(" text='").append(escape(w.text())).append("'")
                .append('\n');
        for (WinWindow child : w.children()) {
            dump(child, depth + 1, sb);
        }
    }

    private static String escape(String s) {
        return s == null ? "" : s.replace("\r", "\\r").replace("\n", "\\n");
    }
}
