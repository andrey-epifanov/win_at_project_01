package com.example.reporttest.samples;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import win.natur.driver.Waiting;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Юнит-тесты {@link Waiting}: ожидание появления элемента, возврат найденного
 * элемента или {@code null}, если не дождались.  Без реального окна / OCR —
 * проверяется сама логика ожидания.
 */
class WaitingTest {

    @Test
    @DisplayName("waitFor возвращает элемент, когда он появился до таймаута")
    void returnsElementWhenAppears() throws Exception {
        // Появление «элемента» через 300 мс после старта.
        AtomicInteger calls = new AtomicInteger();
        String result = Waiting.waitFor(() -> {
            calls.incrementAndGet();
            return calls.get() > 2 ? "found" : null;
        }, 5000, 100);

        assertEquals("found", result);
        assertTrue(calls.get() > 2, "search должен опрашиваться несколько раз");
    }

    @Test
    @DisplayName("waitFor возвращает null, если элемент так и не появился")
    void returnsNullOnTimeout() throws Exception {
        long start = System.currentTimeMillis();
        AtomicBoolean called = new AtomicBoolean(false);
        String result = Waiting.waitFor(() -> {
            called.set(true);
            return null;
        }, 600, 100);

        assertNull(result);
        assertTrue(called.get(), "поиск должен был запускаться хотя бы раз");
        long elapsed = System.currentTimeMillis() - start;
        assertTrue(elapsed >= 500, "ожидание должно было занять ~timeoutMs, прошло " + elapsed);
    }

    @Test
    @DisplayName("waitFor возвращает первый же найденный элемент сразу")
    void returnsImmediatelyWhenFound() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        String result = Waiting.waitFor(() -> {
            calls.incrementAndGet();
            return "immediate";
        }, 5000, 100);

        assertEquals("immediate", result);
        assertEquals(1, calls.get(), "не должно быть лишних опросов, если найдено сразу");
    }

    @Test
    @DisplayName("waitFor переживает исключения поиска и продолжает до таймаута")
    void continuesAfterSearchErrors() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        String result = Waiting.waitFor(() -> {
            int n = calls.incrementAndGet();
            if (n < 3) {
                throw new IllegalStateException("ocr temporary failure");
            }
            return "recovered";
        }, 5000, 100);

        assertEquals("recovered", result);
        assertTrue(calls.get() >= 3);
    }
}