package com.qa.reporttest.unit;

import com.qa.winat.driver.By;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Детерминированные тесты нового By (составной селектор + xpath). */
class LocatorByTest {

    @Test
    @DisplayName("By: составной селектор (class + text + index) через критерии")
    void compositeBy() {
        By by = By.text("Тип текста").andClassName("ComboBox").nth(2);

        assertTrue(by.criteria().containsKey(By.Kind.TEXT_EXACT));
        assertTrue(by.criteria().containsKey(By.Kind.CLASS_NAME));
        assertEquals(2, by.index());
        assertFalse(by.isSingleKind());
        assertEquals(By.Kind.TEXT_EXACT, by.kind());
        assertEquals("Тип текста", by.value());
    }

    @Test
    @DisplayName("By: одиночный селектор остаётся legacy (kind/value/index)")
    void singleBy() {
        By by = By.className("ComboBox").nth(1);
        assertTrue(by.isSingleKind());
        assertEquals(By.Kind.CLASS_NAME, by.kind());
        assertEquals("ComboBox", by.value());
        assertEquals(1, by.index());
    }

    @Test
    @DisplayName("By.xpath: строковый XPath-критерий")
    void xpathBy() {
        By by = By.xpath("//ComboBox[@title='Тип текста']");
        assertEquals(By.Kind.XPATH, by.kind());
        assertTrue(by.criteria().containsKey(By.Kind.XPATH));
        assertEquals("//ComboBox[@title='Тип текста']", by.value());

        // Составной: xpath + index.
        By by2 = By.xpath("//ComboBox").nth(0);
        assertEquals(By.Kind.XPATH, by2.kind());
        assertEquals(0, by2.index());
    }

    @Test
    @DisplayName("By.toString: собирает все критерии через AND")
    void byToString() {
        By by = By.className("ComboBox").andTitle("Тип текста").nth(3);
        String s = by.toString();
        assertTrue(s.contains("CLASS_NAME"));
        assertTrue(s.contains("TITLE_EXACT"));
        assertTrue(s.contains("#3"));
    }
}
