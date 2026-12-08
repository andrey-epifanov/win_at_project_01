package com.qa.reporttest.samples;

import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import com.qa.winat.driver.WinDriver;
import com.qa.winat.driver.WinProcess;
import com.qa.winat.driver.WinWindow;
import com.qa.winat.robot.Mouse;
import com.qa.winat.robot.OcrDriver;
import com.qa.winat.robot.ScreenNavigator;
import com.qa.winat.robot.Screenshot;
import com.qa.winat.robot.WinElement;

import javax.imageio.ImageIO;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Пример поиска элемента по картинке БЕЗ указания конкретного {@code WinWindow}.
 *
 * <p>Идея: {@code ScreenNavigator} умеет искать шаблон по ВСЕМУ ДЕСКТОПУ —
 * для этого не нужен ни {@code WinWindow}, ни его скриншот.  Работает с
 * экранными координатами, поэтому {@link WinElement#click()} кликает прямо по
 * найденной точке на экране.
 *
 * <p>Шаги:
 * <ol>
 *   <li>запускаем Блокнот и выводим его на передний план;</li>
 *   <li>делаем СНИМОК ВСЕГО ЭКРАНА и вырезаем из него маленький шаблон
 *       (кусок текста/заголовка Блокнота) — шаблон в экранных координатах;</li>
 *   <li>ищем этот же шаблон обратно через {@code findByImage(Path, minScore)}
 *       без {@code WinWindow} — снова по всему экрану;</li>
 *   <li>кликаем по найденному элементу ({@link WinElement#click()}).</li>
 * </ol>
 *
 * <p>Потому что ищется на ВЕСЬ экран, перед запуском на десктопе не должно
 * быть других окон с похожим фрагментом (иначе матч может попасть в них).
 *
 * <p>Интерактивный тест: нужен реальный рабочий стол Windows.
 */
@Slf4j
class NotepadScreenByImageTest {

    private static final String NOTEPAD = System.getenv().getOrDefault(
            "WIN_DIR", "C:\\WINDOWS\\system32") + "\\notepad.exe";

    @Test
    @DisplayName("Notepad: поиск по картинке на весь экран БЕЗ WinWindow + click")
    void notepadFindByImageWithoutWindow() throws Exception {
        ScreenNavigator nav = new ScreenNavigator(new OcrDriver());

        WinProcess app = WinDriver.launch(NOTEPAD, "C:\\WINDOWS");
        WinWindow main = null;
        try {
            // === 1. Открыть Блокнот и поднять на передний план. ===
            main = notepadWindow(15000);
            assertNotNull(main, "Блокнот не открылся / окно не найдено");
            main.goToThisWindow();
            WinDriver.sleep(600);
            log.info("[SI] главное окно: '{}' className={} rect={}",
                    main.title(), main.className(), java.util.Arrays.toString(main.rect()));

            // === 2. Снимок ВСЕГО экрана, вырезаем шаблон (в экранных координатах). ===
            // Берём фрагмент в верхней части экрана, где находится заголовок окна
            // (можно и любой другой узнаваемый прямоугольник Блокнота).
            BufferedImage screen = ImageIO.read(Screenshot.captureScreen(Path.of("screenshots"), "screen_si.png"));
            int x = Math.min(60, screen.getWidth() - 40);
            int y = Math.min(20, screen.getHeight() - 20);
            int w = Math.max(1, Math.min(160, screen.getWidth() - x));
            int h = Math.max(1, Math.min(36, screen.getHeight() - y));
            BufferedImage crop = screen.getSubimage(x, y, w, h);

            Path template = Path.of("src", "test", "resources", "templates");
            File dir = template.toFile();
            if (!dir.exists()) {
                assertTrue(dir.mkdirs(), "не удалось создать каталог шаблонов");
            }
            Path tplFile = template.resolve("notepad_screen_si.png");
            ImageIO.write(crop, "png", tplFile.toFile());
            log.info("[SI] шаблон экрана сохранён: {} ({}) коррекция x={} y={} w={} h={}",
                    tplFile.toAbsolutePath(), crop.getWidth() + "x" + crop.getHeight(), x, y, w, h);

            // === 3. Поиск по картинке по ВСЕМУ экрану, БЕЗ WinWindow. ===
            // minScore чуть ниже дефолта 0.7, т.к. экранный снимок того же куска
            // может не совпасть пиксель-в-пиксель (антиалиасинг, окно в фокусе).
            WinElement el = nav.findByImage(tplFile, 0.6f);
            assertNotNull(el, "findByImage(Path, minScore) должен найти фрагмент на экране");
            log.info("[SI] findByImage без окна -> bounds={} pos={}", el.bounds(), el.position());

            // === 4. Хоть элемент в экранных координатах — клик работает напрямую. ===
            el.click();
            WinDriver.sleep(300);
            log.info("[SI] клик по найденному элементу в {}", el.position());

            // === 5. Тот же поиск с таймаутом (перезахват, пока не появится). ===
            WinElement el2 = nav.findByImage(tplFile, 0.6f, 10_000);
            assertNotNull(el2, "findByImage(Path, minScore, timeoutMs) должен вернуть элемент");
            log.info("[SI] findByImage с timeoutMs -> bounds={}", el2.bounds());

            // === 6. Пример клика произвольными экранными координатами (не через элемент). ===
            Mouse.clickAt(el.centerScreenX(), el.centerScreenY());
            WinDriver.sleep(200);
            log.info("[SI] Mouse.clickAt({},{})", el.centerScreenX(), el.centerScreenY());

            log.info("[SI] RESULT: поиск по картинке на весь экран БЕЗ WinWindow + click OK");
        } finally {
            if (main != null) {
                main.close();
            }
            app.terminate();
        }
    }

    /** Найти видимое главное окно Блокнота по заголовку (не по PID). */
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
