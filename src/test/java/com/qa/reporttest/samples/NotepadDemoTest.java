package com.qa.reporttest.samples;

import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import com.qa.winat.robot.OcrDriver;
import com.qa.winat.robot.ScreenNavigator;
import com.qa.winat.robot.WinElement;
import com.qa.winat.driver.By;
import com.qa.winat.driver.Clipboard;
import com.qa.winat.driver.WinDriver;
import com.qa.winat.driver.WinKey;
import com.qa.winat.driver.WinProcess;
import com.qa.winat.driver.WinWindow;
import com.qa.winat.robot.Mouse;
import javax.imageio.ImageIO;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Демонстрация основных возможностей win-at-robot на системном Блокноте
 * ({@code notepad.exe}), доступном на любой Windows-машине.
 *
 * <p>Демонстрирует:
 * <ul>
 *   <li><b>WinDriver.launch</b> + {@code mainWindow} — запуск и ожидание окна;
 *   <li><b>locator(By.className("Edit"))</b> — адресация реального контрола;
 *   <li><b>fill / editText</b> — ввод и чтение текста в поле;
 *   <li><b>screenshot</b> — снимок окна;
 *   <li><b>findText (OCR)</b> — поиск элемента по тексту (win-at-robot.robot);
 *   <li><b>findByImage</b> — поиск элемента по картинке (TemplateMatcher).
 * </ul>
 *
 * <p>Блокнот: системное приложение, поэтому тест самодостаточен и не зависит
 * от конкретного проекта-цели.  Edit-контрол Блокнота имеет классы {@code Edit}
 * (классический) или {@code RichEditD2DPT}/{@code RICHEDIT50W} (Win11) — тест
 * ищет любой из них.
 *
 * <p>Перед этим тестом на мастере должно быть установлено приложение
 * {@code ~/.m2} для tessdata (см. README).  Он интерактивный: требуется рабочий
 * стол Windows.
 */
@Slf4j
class NotepadDemoTest {

    private static final String NOTEPAD = System.getenv().getOrDefault(
            "WIN_DIR", "C:\\WINDOWS\\system32") + "\\notepad.exe";

    // Текст, который печатаем и потом ищем по OCR / по картинке.
    private static final String HELLO = "Hello from win-at-robot!";

    /** Пункт меню «Изменить» в русской локали; в английской — «Edit». */
    private static final String[] EDIT_MENU_CANDIDATES = {"\u0418\u0437\u043c\u0435\u043d\u0438\u0442\u044c", "Edit"};

    @Test
    @DisplayName("Notepad: launch / find window / type / OCR text / find by image")
    void notepadDemo() throws Exception {
        OcrDriver ocr = new OcrDriver();
        ScreenNavigator nav = new ScreenNavigator(ocr);

        WinProcess app = WinDriver.launch(NOTEPAD, "C:\\WINDOWS");
        WinWindow main = null;
        try {
            // === 1. Найти главное окно Блокнота. ===
            // На Win11 notepad.exe — это пакетное приложение Microsoft.WindowsNotepad:
            // окно GUI принадлежит другому процессу, нежели запущенный через
            // ProcessBuilder, поэтому ищем по заголовку, а не по PID.
            main = notepadWindow(15000);
            assertNotNull(main, "Блокнот не открылся / окно не найдено");
            log.info("[NP] главное окно: '{}' className={} rect={}", main.title(), main.className(), java.util.Arrays.toString(main.rect()));
            main.goToThisWindow();

            // === 2. Вводим текст (современный Блокнот — UWP-поверхность без
            //         классического Edit-ребёнка; фокусируем редактор кликом и
            //         печатаем глобальными клавишами). ===
            main.goToThisWindow();
            WinDriver.sleep(300);
            // Клик в центр окна, чтобы фокус попал на поле ввода редактора.
            int[] r = main.rect();
            int clickX = r[0] + (r[2] - r[0]) / 2;
            int clickY = r[1] + (r[3] - r[1]) / 2;
            com.qa.winat.robot.Mouse.clickAt(clickX, clickY);
            WinDriver.sleep(400);
            // Синтетический ввод идёт только в FOREGROUND-окно; дождаться, что
            // Блокнот стал foreground, чтобы первые символы не «терялись».
            Mouse.waitForeground(5000, main.handle());

            // === 2a. Первоначальная ОЧИСТКА редактора (Ctrl+A, Delete). ===
            // Чтобы тест был повторяем, удаляем всё, что могло остаться от
            // предыдущих запусков (в т.ч. заголовок без '*' до ввода).
            WinKey.ctrl(WinKey.VK_A);
            WinDriver.sleep(150);
            WinKey.press(WinKey.VK_DELETE);
            WinDriver.sleep(300);
            String clearedTitle = main.title();
            boolean cleared = !clearedTitle.contains("Hello from win-at-robot") && !clearedTitle.startsWith("*");
            log.info("[NP] ОЧИСТКА: title='{}' -> пусто: {}", clearedTitle, cleared);
            assertTrue(cleared, "Редактор не очистился перед вводом: title='" + clearedTitle + "'");

            com.qa.winat.robot.Mouse.type(HELLO);
            WinDriver.sleep(500);

            // === 2b. ПРОВЕРКА, что текст действительно напечатан в Блокноте. ===
            // A) Заголовок окна: современный Блокнот (Win11 UWP) показывает в
            //    title «*Hello from win-at-robot! - Блокнот», а '*' означает
            //    несохранённые изменения — прямое подтверждение ввода.
            String title = main.title();
            boolean titleContains = title.contains("Hello from win-at-robot");
            log.info("[NP] title='{}' -> содержит HELLO: {}", title, titleContains);

            // B) Если есть классический EDIT-контрол — читаем его текст.
            String typed = "";
            WinWindow edit = null;
            try {
                edit = main.child(By.className("Edit"));
            } catch (com.qa.winat.driver.WinException e) {
                // Win11-Блокнот — UWP-поверхность без классического Edit-ребёнка.
                log.info("[NP] классический Edit-контрол не найден (Win11 UWP): {}", e.getMessage());
            }
            if (edit != null) {
                typed = edit.editText();
                log.info("[NP] Edit-контрол: '{}'", typed);
            }

            // Успех, если текст подтверждён хотя бы одним способом.
            boolean confirmed = titleContains || (!typed.isBlank() && typed.contains("Hello"));
            assertTrue(confirmed,
                    "Не удалось подтвердить, что текст «" + HELLO + "» напечатан: title='" + title
                            + "', editText='" + typed + "'");
            log.info("[NP] ПОДТВЕРЖДЕНО: текст напечатан (title='{}', editText='{}')", title, typed);

            // === 2c. ВСТАВКА ТЕКСТА ИЗ БУФЕРА ОБМЕНА (Clipboard.setText + Ctrl+V). ===
            // Кладём уникальный текст в буфер, фокусируем редактор и вставляем.
            String clip = "ClipText" + (1000 + (int) (Math.random() * 9000));
            boolean setOk = Clipboard.setText(clip);
            assertTrue(setOk, "Не удалось положить текст в буфер обмена");
            String back = Clipboard.getText();
            log.info("[NP] буфер обмена: setText('{}') -> getText('{}') соответствует: {}", clip, back, clip.equals(back));
            assertTrue(clip.equals(back), "Буфер обмена должен вернуть тот же текст («" + clip + "» vs «" + back + "»)");

            // Очищаем редактор, чтобы вставка была единственным содержимым.
            WinKey.ctrl(WinKey.VK_A);
            WinDriver.sleep(150);
            WinKey.press(WinKey.VK_DELETE);
            WinDriver.sleep(300);
            Mouse.waitForeground(5000, main.handle());
            Clipboard.paste();
            WinDriver.sleep(600);
            String pastedTitle = main.title();
            boolean pasted = pastedTitle.contains(clip);
            log.info("[NP] ВСТАВКА: title='{}' -> содержит '{}': {}", pastedTitle, clip, pasted);
            assertTrue(pasted, "Вставка из буфера обмена не применилась: title='" + pastedTitle + "'");

            // === 3. Скриншот окна (демонстрация screenshot). ===
            File shot = main.screenshot(Path.of("screenshots"), "notepad.png");
            assertTrue(shot.exists(), "Скриншот окна должен сохраниться");
            log.info("[NP] скриншот окна: {}", shot.getAbsolutePath());

            // === 4. Поиск элемента по тексту (OCR). ===
            // Ищем пункт меню «Изменить» (русская локаль) или «Edit» (английская).
            WinElement menuEl = null;
            String menuText = null;
            for (String cand : EDIT_MENU_CANDIDATES) {
                WinElement m = nav.findText(main, cand);
                if (m != null) {
                    menuEl = m;
                    menuText = cand;
                    break;
                }
            }
            assertNotNull(menuEl, "OCR не нашёл пункт меню (ни 'Изменить', ни 'Edit')");
            log.info("[NP] findText('{}') -> bounds={} pos={}", menuText, menuEl.bounds(), menuEl.position());

            // === 5. Поиск элемента по картинке (TemplateMatcher). ===
            // Сначала сохраняем маленький шаблон прямо из окна, затем ищем его же.
            Path templateDir = Path.of("src", "test", "resources", "templates");
            Path template = saveRegionTemplate(shot, templateDir, "notepad_header.png");
            WinElement byImage = nav.findByImage(main, template, new Rectangle(0, 0, 400, 80), 0.6f);
            assertNotNull(byImage, "Элемент должен находиться по картинке (TemplateMatcher)");
            log.info("[NP] findByImage({}) -> bounds={} score-ok", template.getFileName(), byImage.bounds());

            log.info("[NP] RESULT: launch/findWindow/type/screenshot/findText/findByImage OK");
        } finally {
            if (main != null) {
                main.close();
            }
            app.terminate();
        }
    }

    /**
     * Отдельный тест ВСТАВКИ текста из буфера обмена (Ctrl+V).
     *
     * <p>Сценарий:
     * <ol>
     *   <li>запускаем Блокнот и фокусируем редактор;</li>
     *   <li><b>в начале теста очищаем редактор</b> (Ctrl+A, Delete) и проверяем,
     *       что заголовок без '*';</li>
     *   <li>кладём уникальный текст в буфер ({@link Clipboard#setText}) и
     *       проверяем прочтение ({@link Clipboard#getText});</li>
     *   <li>вставляем его {@link Clipboard#paste()} (Ctrl+V);</li>
     *   <li>проверяем, что вставленный текст появился в заголовке Блокнота.</li>
     * </ol>
     */
    @Test
    @DisplayName("Notepad: вставка текста из буфера обмена (Ctrl+V) после очистки")
    void pasteFromClipboard() throws Exception {
        WinProcess app = WinDriver.launch(NOTEPAD, "C:\\WINDOWS");
        WinWindow main = null;
        try {
            main = notepadWindow(15000);
            assertNotNull(main, "Блокнот не открылся / окно не найдено");
            log.info("[CL] главное окно: '{}' rect={}", main.title(), java.util.Arrays.toString(main.rect()));

            // === 1. Фокус на редактор (клик в центр окна). ===
            focusEditor(main);
            Mouse.waitForeground(5000, main.handle());

            // === 2. В НАЧАЛЕ ТЕСТА очищаем Блокнот (Ctrl+A, Delete). ===
            WinKey.ctrl(WinKey.VK_A);
            WinDriver.sleep(150);
            WinKey.press(WinKey.VK_DELETE);
            WinDriver.sleep(300);
            String clearedTitle = main.title();
            boolean cleared = !clearedTitle.startsWith("*");
            log.info("[CL] ОЧИСТКА в начале: title='{}' -> пусто: {}", clearedTitle, cleared);
            assertTrue(cleared, "Блокнот не очистился в начале теста: title='" + clearedTitle + "'");

            // === 3. Кладём уникальный текст в буфер обмена и проверяем чтение. ===
            String clip = "ClipboardPaste" + (1000 + (int) (Math.random() * 9000));
            assertTrue(Clipboard.setText(clip), "Не удалось положить текст в буфер обмена");
            String back = Clipboard.getText();
            log.info("[CL] буфер: setText('{}') -> getText('{}') равно: {}", clip, back, clip.equals(back));
            assertTrue(clip.equals(back), "Буфер обмена должен вернуть тот же текст (\"" + clip + "\" vs \"" + back + "\")");

            // === 4. Вставляем из буфера (Ctrl+V). ===
            Mouse.waitForeground(5000, main.handle());
            Clipboard.paste();
            WinDriver.sleep(600);

            // === 5. Проверяем, что вставленный текст появился в Блокноте. ===
            String pastedTitle = main.title();
            boolean pasted = pastedTitle.contains(clip);
            log.info("[CL] ВСТАВКА: title='{}' -> содержит '{}': {}", pastedTitle, clip, pasted);
            assertTrue(pasted, "Вставка из буфера не применилась: title='" + pastedTitle + "'");

            log.info("[CL] RESULT: очистка + буфер(Ctrl+V) + проверка вставки OK");
        } finally {
            if (main != null) {
                main.close();
            }
            app.terminate();
        }
    }

    /** Сфокусироваться на редакторе: bring-to-front + клик в центр окна. */
    private static void focusEditor(WinWindow main) {
        main.goToThisWindow();
        WinDriver.sleep(300);
        int[] r = main.rect();
        int cx = r[0] + (r[2] - r[0]) / 2;
        int cy = r[1] + (r[3] - r[1]) / 2;
        Mouse.clickAt(cx, cy);
        WinDriver.sleep(400);
    }

    // ===== helpers ========================================================

    /** Найти видимое главное окно Блокнота по заголовку (не по PID). */
    private static WinWindow notepadWindow(long timeoutMs) {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            for (WinWindow w : WinProcess.topWindows()) {
                String t = w.title();
                if (!w.isVisible() || t == null || t.isBlank()) {
                    continue;
                }
                // Исключаем Notepad++ и редакторы, чтобы брать именно Блокнот.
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

    /** Сохранить прямоугольную область (заголовок окна) как шаблон-картинку. */
    private static Path saveRegionTemplate(File shot, Path dir, String name) throws Exception {
        BufferedImage full = ImageIO.read(shot);
        int x = Math.min(20, Math.max(0, full.getWidth() - 10));
        int y = Math.min(6, Math.max(0, full.getHeight() - 10));
        int w = Math.max(1, Math.min(120, full.getWidth() - x));
        int h = Math.max(1, Math.min(40, full.getHeight() - y));
        BufferedImage crop = full.getSubimage(x, y, w, h);
        File dirF = dir.toFile();
        if (!dirF.exists()) {
            dirF.mkdirs();
        }
        Path out = dir.resolve(name);
        ImageIO.write(crop, "png", out.toFile());
        return out;
    }
}
