package com.qa.winat.robot;

import lombok.extern.slf4j.Slf4j;

import java.awt.Rectangle;

/**
 * Ожидание появления элемента при поиске.
 *
 * <p>Логика: внутри передаётся «что мы ожидаем» (кусок-предикат-поиск),
 * время ожидания, а на выходе — найденный элемент, либо {@code null}, если за
 * отведённое время элемент так и не появился.
 *
 * <p>Поиск ({@link Search}) — это функция, которая каждый раз заново пробует
 * найти элемент и возвращает его (или {@code null}).  {@link #waitFor} опрашивает
 * её с фиксированным интервалом до истечения таймаута.
 *
 * <p>Примеры:
 * <pre>
 *   // дождаться текста весь экран, до 10 c
 *   WinElement e = Waiting.waitForText(screen, "Сокращение", 10_000);
 *
 *   // произвольный поиск: у нас уже есть Supplier/поиск, до 5 c
 *   WinElement e = Waiting.waitFor(() -&gt; mySearcher.find("X"), 5_000);
 * </pre>
 */
@Slf4j
public final class Waiting {

    /** Default polling interval in ms. */
    public static final long DEFAULT_INTERVAL_MS = 200;

    private Waiting() {
    }

    /**
     * Что мы ожидаем: функция, выполняющая поиск и возвращающая найденный
     * элемент (или {@code null}, если не найден).  Исключения пробрасываются как
     * есть (напр. {@code IOException} от OCR).
     */
    @FunctionalInterface
    public interface Search<T> {
        T run() throws Exception;
    }

    /**
     * Ждать появления элемента до {@code timeoutMs} (с дефолтным интервалом
     * опроса).  Возвращает найденный элемент или {@code null}, если не дождались.
     */
    public static <T> T waitFor(Search<T> search, long timeoutMs) throws Exception {
        return waitFor(search, timeoutMs, DEFAULT_INTERVAL_MS);
    }

    /**
     * Ждать появления элемента до {@code timeoutMs}, опрашивая каждые
     * {@code pollIntervalMs}.  Возвращает найденный элемент или {@code null}.
     */
    public static <T> T waitFor(Search<T> search, long timeoutMs, long pollIntervalMs) throws Exception {
        long deadline = System.currentTimeMillis() + timeoutMs;
        Throwable lastError = null;
        while (true) {
            try {
                T found = search.run();
                if (found != null) {
                    return found;
                }
            } catch (Exception e) {
                // Поиск может падать (напр. OCR на лету) — продолжаем до таймаута.
                lastError = e;
                log.debug("Waiting: search attempt failed: {}", e.toString());
            }
            if (System.currentTimeMillis() >= deadline) {
                break;
            }
            sleep(pollIntervalMs);
        }
        if (lastError != null) {
            log.warn("Waiting: timed out after {} ms; last search error: {}", timeoutMs, lastError.toString());
        }
        return null;
    }

    /**
     * Удобство: ждать появления текста {@code text} где угодно на экране
     * (через {@link ScreenDriver#findText(String)}).  Возвращает элемент или null.
     */
    public static WinElement waitForText(ScreenDriver screen, String text, long timeoutMs) throws Exception {
        return waitFor(() -> screen.findText(text), timeoutMs);
    }

    /**
     * Удобство: ждать появления текста {@code text} внутри экранной области
     * {@code region} (через {@link ScreenDriver#findText(String, Rectangle)}).
     */
    public static WinElement waitForText(ScreenDriver screen, String text, Rectangle region, long timeoutMs) throws Exception {
        return waitFor(() -> screen.findText(text, region), timeoutMs);
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}