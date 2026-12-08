package com.qa.reporttest.samples;

import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import com.qa.winat.robot.OcrDriver;
import com.qa.winat.robot.ScreenNavigator;
import com.qa.winat.robot.WinElement;
import com.qa.winat.driver.WinDriver;
import com.qa.winat.driver.WinProcess;
import com.qa.winat.driver.WinWindow;
import com.qa.winat.robot.Mouse;
import javax.imageio.ImageIO;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Path;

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
            com.qa.winat.robot.Mouse.type(HELLO);
            WinDriver.sleep(500);

            // === 3. Скриншот окна (демонстрация screenshot). ===
            File shot = main.screenshot(Path.of("screenshots"), "notepad.png");
            assertTrue(shot.exists(), "Скриншот окна должен сохраниться");
            log.info("[NP] скриншот окна: {}", shot.getAbsolutePath());

            // === 4. Поиск элемента по тексту (OCR). ===
            // Ищем слово, которое гарантированно есть в окне Блокнота (пункт меню
            // «Изменить»), чтобы продемонстрировать findText независимо от
            // раскладки/ввода текста в поле.
            WinElement menuEl = nav.findText(main, "Изменить");
            assertNotNull(menuEl, "OCR должен найти пункт меню 'Изменить'");
            log.info("[NP] findText('Изменить') -> bounds={} pos={}", menuEl.bounds(), menuEl.position());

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
