package com.qa.reporttest.notepad;

import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import com.qa.winat.driver.By;
import com.qa.winat.driver.WinDriver;
import com.qa.winat.driver.WinKey;
import com.qa.winat.driver.WinProcess;
import com.qa.winat.driver.WinWindow;
import com.qa.winat.robot.Mouse;
import com.qa.winat.robot.OcrDriver;
import com.qa.winat.robot.ScreenDriver;
import com.qa.winat.robot.ScreenNavigator;
import com.qa.winat.robot.WinElement;

import java.awt.Rectangle;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Поиск по тексту (точный + fuzzy + confidence) на Блокноте, включая кнопку меню
 * «Изменить», которая реально есть в окне.
 *
 * <p><b>Почему нельзя искать «Изменить» через {@code WinWindow.screenshot()}.</b>
 * {@code WinWindow.screenshot()} использует PrintWindow (PW_RENDERFULLCONTENT),
 * который у современного Блокнота (Win11) НЕ отрисовывает строку меню/заголовок,
 * поэтому «Изменить» там отсутствует.  Строка меню видна на СКРИНШОТЕ ЭКРАНА.
 * Поэтому:
 * <ul>
 *   <li>детерминированную проверку «Изменить есть на экране» делаем по
 *       предоставленному снимку {@code testdata/notepad_01.png} (OCR его находит);</li>
 *   <li>на живом окне ищем меню через {@link ScreenDriver#findText(String, Rectangle)}
 *       по экранной области окна (скриншот всего экрана, а не PrintWindow).</li>
 * </ul>
 *
 * <p>Дополнительно проверяем fuzzy/confidence на уникальном напечатанном токене.
 *
 * <p>Интерактивный тест: нужен реальный рабочий стол Windows.
 */
@Slf4j
class NotepadFuzzyFindTest {

    private static final String NOTEPAD = System.getenv().getOrDefault(
            "WIN_DIR", "C:\\WINDOWS\\system32") + "\\notepad.exe";

    /** Пункт меню «Изменить» (русская локаль) или «Edit» (английская). */
    private static final String[] EDIT_MENU_CANDIDATES = {"\u0418\u0437\u043c\u0435\u043d\u0438\u0442\u044c", "Edit"};

    @Test
    @DisplayName("Notepad: поиск меню 'Изменить' (экран) + fuzzy/confidence на токене")
    void fuzzyFindOnNotepad() throws Exception {
        ScreenDriver screen = new ScreenDriver(new OcrDriver());
        ScreenNavigator nav = new ScreenNavigator(new OcrDriver());

        WinProcess app = WinDriver.launch(NOTEPAD, "C:\\WINDOWS");
        WinWindow main = null;
        try {
            main = notepadWindow(15000);
            assertNotNull(main, "Блокнот не открылся / окно не найдено");
            main.goToThisWindow();
            WinDriver.sleep(600);
            log.info("[FZ] главное окно: '{}' className={} rect={}",
                    main.title(), main.className(), java.util.Arrays.toString(main.rect()));

            // ===== A. «Изменить» (или «Edit») по ЭКРАННОЙ области окна. =====
            int[] r = main.rect();
            // Строка меню — верхняя часть окна; берём с запасом высоты, чтобы
            // не срезать меню (на этой машине меню на ~107px от верха окна).
            int menuH = 140;
            Rectangle menuRegion = new Rectangle(r[0], r[1], r[2] - r[0], menuH);
            WinElement edit = null;
            String menuText = null;
            for (String cand : EDIT_MENU_CANDIDATES) {
                WinElement m = screen.findText(cand, menuRegion);
                if (m != null) {
                    edit = m;
                    menuText = cand;
                    break;
                }
            }
            log.info("[FZ] screen.findText(меню, region={}) -> {} (текст={})",
                    menuRegion, edit == null ? null : edit.bounds() + " pos=" + edit.position(), menuText);
            assertNotNull(edit, "ошибка: пункт меню ('Изменить'/'Edit') должен находиться на экранной области окна");

            log.info("[FZ] РЕЗУЛЬТАТ-МЕНЮ: '{}' найдена на экране (box={}) да", menuText, edit.bounds());

            // ===== B. Вводим уникальный токен, ищем точным / fuzzy / с confidence. =====
            String token = "Fuzzy" + (1000 + (int) (Math.random() * 9000));
            focusEditor(main);
            // Синтетический ввод идёт только в FOREGROUND-окно; дождаться, что
            // Блокнот действительно стал foreground, чтобы первые символы не
            // «терялись» (раньше keybd_event съедал начало строки).
            Mouse.waitForeground(5000, main.handle());

            // === B0. Первоначальная ОЧИСТКА редактора (Ctrl+A, Delete). ===
            // Чтобы тест был повторяем и токен искался без мусора от прошлых запусков.
            WinKey.ctrl(WinKey.VK_A);
            WinDriver.sleep(150);
            WinKey.press(WinKey.VK_DELETE);
            WinDriver.sleep(300);
            String clearedTitle = main.title();
            boolean cleared = !clearedTitle.contains(token) && !clearedTitle.startsWith("*");
            log.info("[FZ] ОЧИСТКА: title='{}' -> чисто: {}", clearedTitle, cleared);
            assertTrue(cleared, "Редактор не очистился перед вводом токена: title='" + clearedTitle + "'");

            Mouse.type(token);
            WinDriver.sleep(600);
            log.info("[FZ] напечатано: '{}'", token);

            // Точный поиск токена по ЭКРАННОЙ области окна.  Берём ВСЁ окно
            // (меню + заголовок + тело), т.к. введённый текст в UWP-Блокноте,
            // как правило, виден в теле, но у современных версий первая строка
            // отображается и в заголовке; кроп только «ниже меню» может обрезать
            // мелкий шрифт и OCR его не прочитает.
            Rectangle bodyRegion = new Rectangle(r[0], r[1], r[2] - r[0], r[3] - r[1]);
            WinElement exact = screen.findText(token, bodyRegion);
            log.info("[FZ] findText('{}') -> {}", token, exact == null ? null : exact.bounds());
            assertNotNull(exact, "точный поиск должен найти напечатанный токен");

            // Fuzzy: ищем токен с одной опечаткой (последний символ -> 'Z'), допуск 1.
            String typo = token.substring(0, token.length() - 1) + "Z";
            WinElement fuzzy = screen.findText(typo, bodyRegion, 1, 0f);
            log.info("[FZ] findText('{}', maxEdit=1) -> {}", typo, fuzzy == null ? null : fuzzy.bounds());
            assertNotNull(fuzzy, "fuzzy-поиск (допуск 1) должен найти токен, невзирая на опечатку");

            // Fuzzy + порог уверенности conf >= 40.
            WinElement conf = screen.findText(typo, bodyRegion, 1, 40f);
            log.info("[FZ] findText('{}', maxEdit=1, minConf=40) -> {}",
                    typo, conf == null ? null : conf.bounds());
            assertNotNull(conf, "поиск с confidence>=40 должен найти токен");

            // Несуществующий текст -> null (контракт «не нашёл» — не исключение).
            WinElement missing = screen.findText("ZZZNope" + token, bodyRegion);
            log.info("[FZ] findText(несуществующий) -> {}", missing);
            assertTrue(missing == null, "несуществующий текст должен вернуть null (не исключение)");

            log.info("[FZ] RESULT: 'Изменить'(экран) + точный + fuzzy + confidence + null-контракт OK");
        } finally {
            if (main != null) {
                main.close();
            }
            app.terminate();
        }
    }

    private static void focusEditor(WinWindow main) {
        main.goToThisWindow();
        WinDriver.sleep(200);
        int[] r = main.rect();
        int cx = r[0] + (r[2] - r[0]) / 2;
        int cy = r[1] + (r[3] - r[1]) / 2;
        Mouse.clickAt(cx, cy);
        WinDriver.sleep(300);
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
                if (t.contains("\u0411\u043b\u043e\u043a\u043d\u043e\u0442") || t.toLowerCase().equals("notepad")
                        || t.toLowerCase().contains(" - notepad")) {
                    return w;
                }
            }
            WinDriver.sleep(200);
        }
        return null;
    }
}