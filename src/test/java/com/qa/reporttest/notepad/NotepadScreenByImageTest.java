package com.qa.reporttest.notepad;

import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import com.qa.winat.driver.WinDriver;
import com.qa.winat.driver.WinProcess;
import com.qa.winat.driver.WinWindow;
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
 * Пример поиска пункта меню «Просмотр» по картинке БЕЗ указания конкретного
 * {@code WinWindow}.
 *
 * <p>Ключевое отличие от прежней версии: шаблон-картинка берётся из РЕАЛЬНОГО
 * окна Блокнота (скриншот окна + OCR надписи «Просмотр»), а не из произвольной
 * области всего десктопа.  Поэтому {@code screen_si.png} больше не используется:
 * он мог вырезать кусок другого окна/фона и не совпадал с Блокнотом.
 *
 * <p>Шаги:
 * <ol>
 *   <li>запускаем Блокнот, выводим окно на передний план;</li>
 *   <li>делаем скриншот ОКНА (PrintWindow) и находим OCR-бокс надписи
 *       «Просмотр» (пункт меню);</li>
 *   <li>обрезаем этот бокс из скриншота окна — и есть шаблон меню «Просмотр»;</li>
 *   <li>ищем этот шаблон обратно по ВСЕМУ десктопу через
 *       {@code findByImage(Path, minScore)} без {@code WinWindow};</li>
 *   <li>кликаем по найденному элементу ({@link WinElement#click()}).</li>
 * </ol>
 *
 * <p>Поиск идёт на весь экран, поэтому перед запуском на десктопе не должно быть
 * других окон с таким же пунктом меню (иначе матч может попасть в них).
 *
 * <p>Интерактивный тест: нужен реальный рабочий стол Windows.
 */
@Slf4j
class NotepadScreenByImageTest {

    private static final String NOTEPAD = System.getenv().getOrDefault(
            "WIN_DIR", "C:\\WINDOWS\\system32") + "\\notepad.exe";

    // Пункт меню, скриншот которого ищем по всему экрану.
    private static final String MENU_LABEL = "Просмотр";

    @Test
    @DisplayName("Notepad: поиск меню 'Просмотр' по картинке на весь экран БЕЗ WinWindow")
    void notepadFindMenuByImageWithoutWindow() throws Exception {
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

            // === 2. Скриншот ОКНА + OCR надписи «Просмотр» =====
            File winShotFile = main.screenshot(Path.of("screenshots"), "notepad_view.png");
            BufferedImage winShot = ImageIO.read(winShotFile);

            // findText(main, ...) возвращает WinElement с боксом в КЛИЕНТСКИХ
            // пикселях скриншота окна — в той же системе координат, что и winShot.
            WinElement menu = nav.findText(main, MENU_LABEL);
            assertNotNull(menu, "OCR должен найти пункт меню '" + MENU_LABEL + "' в окне Блокнота");
            Rectangle box = menu.bounds();
            log.info("[SI] OCR '" + MENU_LABEL + "' -> box={} (по окну)", box);

            // === 3. Обрезать бокс из скриншота ОКНА -> шаблон меню «Просмотр». ===
            Rectangle crop = clampTo(box, winShot.getWidth(), winShot.getHeight());
            BufferedImage tpl = winShot.getSubimage(crop.x, crop.y, crop.width, crop.height);

            Path template = Path.of("src", "test", "resources", "templates");
            File dir = template.toFile();
            if (!dir.exists()) {
                assertTrue(dir.mkdirs(), "не удалось создать каталог шаблонов");
            }
            Path tplFile = template.resolve("notepad_menu_view.png");
            ImageIO.write(tpl, "png", tplFile.toFile());
            log.info("[SI] шаблон меню сохранён: {} ({}) crop={}",
                    tplFile.toAbsolutePath(), tpl.getWidth() + "x" + tpl.getHeight(), crop);

            // === 4. Поиск этого шаблона по ВСЕМУ экрану, без WinWindow. ===
            // minScore ниже дефолта 0.7, т.к. окно на экране может слегка
            // отличаться от PrintWindow-снимка (фокус/перерисовка).
            WinElement el = nav.findByImage(tplFile, 0.6f);
            assertNotNull(el, "findByImage(Path, minScore) должен найти меню '" + MENU_LABEL + "' на экране");
            log.info("[SI] findByImage без окна -> bounds={} pos={}", el.bounds(), el.position());

            // === 5. Элемент в экранных координатах — клик работает напрямую. ===
            el.click();
            WinDriver.sleep(300);
            log.info("[SI] клик по меню '" + MENU_LABEL + "' в {}", el.position());

            // === 6. Тот же поиск с таймаутом (перезахват, пока не появится). ===
            WinElement el2 = nav.findByImage(tplFile, 0.6f, 10_000);
            assertNotNull(el2, "findByImage(Path, minScore, timeoutMs) должен вернуть элемент");
            log.info("[SI] findByImage с timeoutMs -> bounds={}", el2.bounds());

            log.info("[SI] RESULT: поиск меню '" + MENU_LABEL + "' по картинке на весь экран БЕЗ WinWindow OK");
        } finally {
            if (main != null) {
                main.close();
            }
            app.terminate();
        }
    }

    /** Скорректировать бокс, чтобы он целиком лежал внутри изображения. */
    private static Rectangle clampTo(Rectangle b, int wImg, int hImg) {
        int x = Math.max(0, Math.min(b.x, wImg - 1));
        int y = Math.max(0, Math.min(b.y, hImg - 1));
        int w = Math.max(1, Math.min(b.width, wImg - x));
        int h = Math.max(1, Math.min(b.height, hImg - y));
        return new Rectangle(x, y, w, h);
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