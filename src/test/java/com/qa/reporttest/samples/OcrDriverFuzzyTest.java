package com.qa.reporttest.samples;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import com.qa.winat.robot.OcrDriver;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Юнит-тесты нечёткого сопоставления OCR-слов: {@link OcrDriver#levenshtein}
 * и {@link OcrDriver#fuzzyEquals} + отбор по confidence.
 *
 * <p>Чистое ядро — не требует Windows/OCR/Tesseract, проверяет саму логику
 * fuzzy-матчинга, которой теперь пользуются {@code findByText(..., maxEdit, ...)}.
 */
class OcrDriverFuzzyTest {

    @Test
    @DisplayName("levenshtein: базовые расстояния")
    void levenshteinBasics() {
        assertEquals(0, OcrDriver.levenshtein("сокращение", "сокращение"));
        assertEquals(1, OcrDriver.levenshtein("сокращение", "сокращениe")); // е vs e
        assertEquals(0, OcrDriver.levenshtein("filial", "filial"));
        assertEquals(1, OcrDriver.levenshtein("filial", "filialx"));
        assertEquals(1, OcrDriver.levenshtein("кот", "код"));
        assertEquals(3, OcrDriver.levenshtein("", "abc"));
    }

    @Test
    @DisplayName("fuzzyEquals: точное совпадение и допуск на 1 символ")
    void fuzzyEqualsTolerance() {
        // точное совпадение (регистронезависимое) — всегда true
        assertTrue(OcrDriver.fuzzyEquals("Сокращение", "сокращение", 0));
        // одна ошибка OCR (е -> e) при допуске 1 — true
        assertTrue(OcrDriver.fuzzyEquals("сокращение", "сокращениe", 1));
        // одна ошибка при допуске 0 — false
        assertFalse(OcrDriver.fuzzyEquals("сокращение", "сокращениe", 0));
        // две ошибки при допуске 1 — false
        assertFalse(OcrDriver.fuzzyEquals("сокращение", "сокращнiе", 1));
        // две ошибки при допуске 2 — true
        assertTrue(OcrDriver.fuzzyEquals("сокращение", "сокращнiе", 2));
        // null
        assertFalse(OcrDriver.fuzzyEquals(null, "x", 1));
        assertFalse(OcrDriver.fuzzyEquals("x", null, 1));
    }

    @Test
    @DisplayName("fuzzyEquals: кириллица/латиница похожие буквы")
    void fuzzyEqualsCyrillicLatin() {
        // 'a' латиница vs 'а' кириллица — 1 символ разницы
        assertTrue(OcrDriver.fuzzyEquals("данные", "данныe", 1));
        assertTrue(OcrDriver.fuzzyEquals("данные", "данныa", 1));
        assertFalse(OcrDriver.fuzzyEquals("данные", "данныa", 0));
    }
}
