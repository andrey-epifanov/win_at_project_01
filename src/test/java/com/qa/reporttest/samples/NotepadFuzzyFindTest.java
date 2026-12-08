package com.qa.reporttest.samples;

import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import com.qa.winat.driver.WinDriver;
import com.qa.winat.driver.WinProcess;
import com.qa.winat.driver.WinWindow;
import com.qa.winat.robot.OcrDriver;
import com.qa.winat.robot.ScreenNavigator;
import com.qa.winat.robot.WinElement;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Пример улучшенного поиска по тексту (fuzzy + confidence) на Блокноте.
 *
 * <p>Демонстрирует, что поиск теперь устойчивее к мелким ошибкам OCR:
 * <ul>
 *   <li><b>findText(window, text)</b> — точное совпадение;</li>
 *   <li><b>findText(window, text, maxEdit, minConfidence)</b> — допуск на
 *       {@code maxEdit} ошибок OCR на слово + порог уверенности;</li>
 *   <li><b>findTextFuzzy(window, text, maxEdit)</b> — удобный fuzzy-вариант;
 *       если Tesseract прочитал «Изменить» с одной ошибкой, поиск всё равно найдет.</li>
 * </ul>
 *
 * <p>Интерактивный тест: нужен реальный рабочий стол Windows.
 */
@Slf4j
class NotepadFuzzyFindTest {

    private static final String NOTEPAD = System.getenv().getOrDefault(
            "WIN_DIR", "C:\\WINDOWS\\system32") + "\\notepad.exe";

    @Test
    @DisplayName("Notepad: fuzzy поиск пункта меню 'Изменить' на реальном окне")
    void fuzzyFindOnNotepad() throws Exception {
        ScreenNavigator nav = new ScreenNavigator(new OcrDriver());

        WinProcess app = WinDriver.launch(NOTEPAD, "C:\\WINDOWS");
        WinWindow main = null;
        try {
            main = notepadWindow(15000);
            assertNotNull(main, "Блокнот не открылся / окно не найдено");
            main.goToThisWindow();
            WinDriver.sleep(500);
            log.info("[FZ] главное окно: '{}' className={}", main.title(), main.className());

            // === 1. Точный поиск пункта меню (эталон). ===
            WinElement exact = nav.findText(main, "Изменить");
            log.info("[FZ] findText('Изменить') -> {}", exact == null ? null : exact.bounds());
            assertNotNull(exact, "точный поиск 'Изменить' должен найти элемент");

            // === 2. Fuzzy с допуском на 1 ошибку OCR (без порога confidence). ===
            // Если Tesseract прочитал «Изменить» c одной ошибкой (напр. 'Изменить' -> 'Изменить'),
            // поиск всё равно найдёт.  Допуск 1 — надёжно для устойчивости к ошибкам.
            WinElement fuzzy = nav.findTextFuzzy(main, "Изменить", 1);
            log.info("[FZ] findTextFuzzy('Изменить', 1) -> {}", fuzzy == null ? null : fuzzy.bounds());
            assertNotNull(fuzzy, "fuzzy-поиск (допуск 1) должен найти 'Изменить'");

            // === 3. Тот же поиск с порогом уверенности: conf >= 40 (0..100). ===
            WinElement conf = nav.findText(main, "Изменить", 1, 40f);
            log.info("[FZ] findText('Изменить', maxEdit=1, minConf=40) -> {}",
                    conf == null ? null : conf.bounds());
            assertNotNull(conf, "поиск с confidence>=40 должен найти 'Изменить'");

            // === 4. Заведомо несуществующий текст -> null (контракт совместного поведения). ===
            WinElement missing = nav.findText(main, "ТакогоТекстаНетНаЭкранеXYZ");
            log.info("[FZ] findText(несуществующий) -> {}", missing);
            assertTrue(missing == null, "несуществующий текст должен вернуть null (не исключение)");

            log.info("[FZ] RESULT: точный + fuzzy + confidence + null-контракт OK");
        } finally {
            if (main != null) {
                main.close();
            }
            app.terminate();
        }
    }

    private static WinWindow notepadWindow(long timeoutMs) {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            for (WinWindow w : WinProcess.topWindows()) {
                String t = w.title();
                if (!w.isVisible() || t == null || t.isBlank()) {
                    continue;
                }
                if (t.contains("Notepad++") || t.contains("Notepad Plus")) {
                    continue;
                }
                if (t.contains("Блокнот") || t.toLowerCase().equals("notepad")
                        || t.toLowerCase().contains(" - notepad")) {
                    return w;
                }
            }
            WinDriver.sleep(200);
        }
        return null;
    }
}
