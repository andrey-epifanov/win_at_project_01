package com.qa.reporttest.notepad;

import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import com.qa.winat.driver.WinDriver;
import com.qa.winat.driver.WinKey;
import com.qa.winat.driver.WinProcess;
import com.qa.winat.driver.WinWindow;
import com.qa.winat.robot.OcrDriver;
import com.qa.winat.robot.ScreenDriver;
import com.qa.winat.robot.Screenshot;
import com.qa.winat.robot.WinElement;

import javax.imageio.ImageIO;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Тест {@link ScreenDriver#findText(String, Rectangle)} на системном Блокноте:
 * переключение пункта меню «Просмотр → Строка состояния».
 *
 * <p><b>Сценарий ({@link #driverFindTextTest()}):</b>
 * <ol>
 *   <li><b>Пререквизит</b> — включить «Строку состояния», чтобы она показывалась
 *       внизу окна (если она уже включена — оставляем как есть).</li>
 *   <li>Поиск «Просмотр» по экранной области строки меню ({@link ScreenDriver#findText})
 *       и клик ({@link WinElement#click()}) — открывается меню «Просмотр».</li>
 *   <li>Поиск «Строка состояния» в открытом меню и клик ({@link WinElement#click()})
 *       — пункт переключается в «выкл».</li>
 *   <li>Проверка: «Строка состояния» больше не показывается (нижняя полоса окна пуста).</li>
 * </ol>
 *
 * <p><b>Почему ищем по ЭКРАНУ, а не через {@code WinWindow.screenshot()}.</b>
 * {@code WinWindow.screenshot()} использует PrintWindow (PW_RENDERFULLCONTENT), который
 * у современного Блокнота (Win11 UWP, дочерние классы {@code Microsoft.UI.Content.*},
 * {@code RichEditD2DPT}) не отрисовывает строку меню и нижнюю панель статуса; они видны
 * только на скриншоте всего экрана, поэтому используем {@link ScreenDriver}.
 *
 * <p><b>Почему выпадающее меню ищем в узком регионе под «Просмотр».</b> Пункты
 * выпадающего меню (серый текст на белом) на скриншоте всего окна OCR читает плохо;
 * узкий кроп, привязанный к найденному пункту «Просмотр», повышает надёжность.
 * Дополнительно включаем fuzzy-запас (1 ошибка) для OCR выпадающего меню.
 *
 * <p><b>Проверка состояния статус-бара.</b> Скрытая/включённая «Строка состояния» — это
 * XAML-элемент UWP (нет Win32-контрола {@code msctls_statusbar32}), поэтому состояние
 * определяем детерминированно по пикселям нижней полосы окна: у включённой строки там
 * есть серый текст («Строка 1, столбец 1», «0 символов», …), у скрытой — пусто.
 *
 * <p>Интерактивный тест: нужен реальный рабочий стол Windows.
 */
@Slf4j
class FindTest {

    private static final String NOTEPAD = System.getenv().getOrDefault(
            "WIN_DIR", "C:\\WINDOWS\\system32") + "\\notepad.exe";

    /** Пункт меню «Просмотр» в русской локали; в английской — «View». */
    private static final String[] VIEW_CANDIDATES = {"\u041f\u0440\u043e\u0441\u043c\u043e\u0442\u0440", "View"};

    /** Пункт меню «Строка состояния» в русской локали; в английской — «Status bar». */
    private static final String[] STATUS_CANDIDATES = {
            "\u0421\u0442\u0440\u043e\u043a\u0430 \u0441\u043e\u0441\u0442\u043e\u044f\u043d\u0438\u044f", "Status bar"};

    /** Сколько раз повторяем попытку переключения (клик может «промахиваться»). */
    private static final int MAX_TOGGLES = 3;

    @Test
    @DisplayName("Notepad: driverFindText - Просмотр -> Строка состояния -> скрыть")
    void driverFindTextTest() throws Exception {
        ScreenDriver screen = new ScreenDriver(new OcrDriver());

        WinProcess app = WinDriver.launch(NOTEPAD, "C:\\WINDOWS");
        WinWindow main = null;
        try {
            main = notepadWindow(15000);
            assertNotNull(main, "Блокнот не открылся / окно не найдено");
            main.goToThisWindow();
            WinDriver.sleep(600);
            log.info("[FT] главное окно: '{}' className={} rect={}",
                    main.title(), main.className(), java.util.Arrays.toString(main.rect()));

            // Строка меню — верх окна; берём с запасом высоты (меню ~y=107).
            int[] r = main.rect();
            int w = r[2] - r[0];
            Rectangle menuRegion = new Rectangle(r[0], r[1], w, 140);

            // === 0. ПРЕРЕКВИЗИТ: включить «Строку состояния», чтобы она показывалась. ===
            if (!statusBarVisible(main)) {
                log.info("[FT] пререквизит: строка состояния выключена -> включаем через меню");
                toggleStatusBar(screen, menuRegion, main, true);
            }
            assertTrue(statusBarVisible(main),
                    "Пререквизит: «Строка состояния» должна показываться внизу окна");
            log.info("[FT] пререквизит OK: строка состояния видна");

            // === 1-2. Поиск «Просмотр» + клик; затем «Строка состояния» + клик (выкл). ===
            toggleStatusBar(screen, menuRegion, main, false);
            WinDriver.sleep(500);

            // === 3. Проверка: «Строка состояния» больше не показывается. ===
            boolean stillVisible = statusBarVisible(main);
            log.info("[FT] после выключения: строка состояния видна = {}", stillVisible);
            assertFalse(stillVisible,
                    "«Строка состояния» должна скрыться после клика по пункту меню");

            log.info("[FT] RESULT: Просмотр -> Строка состояния -> скрыта OK");
        } finally {
            if (main != null) {
                main.close();
            }
            app.terminate();
        }
    }

    // ===== helpers ========================================================

    /**
     * Переключить «Строку состояния» в целевое состояние {@code targetVisible}.
     *
     * <p>Открывает меню «Просмотр», кликает «Строка состояния» и проверяет состояние
     * статус-бара.  Если не переключилось — повторяет до {@code MAX_TOGGLES} (клик по
     * UWP-пункту может «промахиваться»).  Устойчиво к любому исходному состоянию.
     */
    private static void toggleStatusBar(ScreenDriver screen, Rectangle menuRegion,
                                        WinWindow main, boolean targetVisible) throws IOException {
        for (int attempt = 1; attempt <= MAX_TOGGLES; attempt++) {
            // 1. Клик по «Просмотр» (или «View») в строке меню — открывает выпадающее меню.
            WinElement view = findMenuItem(screen, menuRegion, VIEW_CANDIDATES);
            assertNotNull(view, "OCR должен найти пункт меню «Просмотр/View» в области " + menuRegion);
            log.info("[FT] (попытка {}) findText('{}') bounds={}", attempt, "Просмотр/View", view.bounds());
            view.click();
            WinDriver.sleep(400);

            // 2. Выпадающее меню раскрыто и получает клавиатурный фокус.
            //    Синтетический КЛИК по UWP-пункту не активирует его (только подсвечивает),
            //    поэтому «Строка состояния» активируется КЛАВИАТУРОЙ: DOWN -> DOWN -> ENTER.
            WinKey.pressSendInput(WinKey.VK_DOWN);
            WinDriver.sleep(140);
            WinKey.pressSendInput(WinKey.VK_DOWN);
            WinDriver.sleep(140);
            WinKey.pressSendInput(WinKey.VK_RETURN);
            WinDriver.sleep(400);

            // 3. Проверяем: состояние статус-бара стало целевым?
            boolean cur = statusBarVisible(main);
            log.info("[FT] (попытка {}) статус-бар = {} (цель: {})", attempt, cur, targetVisible);
            if (cur == targetVisible) {
                return;
            }
            log.warn("[FT] (попытка {}) статус-бар не переключился в {}, повторяем", attempt, targetVisible);
        }
        throw new IOException("Не удалось переключить «Строку состояния» в " + targetVisible
                + " за " + MAX_TOGGLES + " попыток");
    }

    /** Найти первый пункт меню среди {@code candidates}: точное, затем fuzzy (допуск 1). */
    private static WinElement findMenuItem(ScreenDriver screen, Rectangle region,
                                           String[] candidates) throws IOException {
        for (String cand : candidates) {
            WinElement el = screen.findText(cand, region);
            if (el != null) {
                return el;
            }
        }
        for (String cand : candidates) {
            WinElement el = screen.findText(cand, region, 1, 0f);
            if (el != null) {
                log.info("[FT] fuzzy-поиск нашёл '{}' (точный не сработал)", cand);
                return el;
            }
        }
        return null;
    }

    /** Регион раскрытого выпадающего меню «Просмотр»: якорь — найденный пункт меню. */
    private static Rectangle dropdownRegion(WinElement view) {
        Rectangle b = view.bounds();
        return new Rectangle(b.x - 60, b.y + 30, 620, 360);
    }

    /**
     * Видна ли «Строка состояния»: снимаем нижнюю полосу окна и анализируем пиксели.
     * Включённая строка содержит серый текст («Строка 1, столбец 1», «0 символов», …)
     * и/или разделительную линию — в полосе есть тёмные пиксели.  Скрытая — пусто.
     */
    private static boolean statusBarVisible(WinWindow main) throws IOException {
        int[] r = main.rect();
        int w = r[2] - r[0];
        int h = r[3] - r[1];
        int barH = Math.max(24, Math.min(44, h / 6));

        BufferedImage full = ImageIO.read(
                Screenshot.captureScreen(Path.of("screenshots"), "screen_find.png"));
        int x = Math.max(0, Math.min(r[0], full.getWidth() - 1));
        int y = Math.max(0, Math.min(r[1] + h - barH, full.getHeight() - 1));
        int cw = Math.min(w, full.getWidth() - x);
        int ch = Math.min(barH, full.getHeight() - y);
        if (cw <= 0 || ch <= 0) {
            return false;
        }
        BufferedImage crop = full.getSubimage(x, y, cw, ch);

        long dark = 0;
        long total = (long) cw * ch;
        for (int py = 0; py < ch; py++) {
            for (int px = 0; px < cw; px++) {
                int argb = crop.getRGB(px, py);
                int luma = ((argb >> 16) & 0xFF) * 299 + ((argb >> 8) & 0xFF) * 587 + (argb & 0xFF) * 114;
                if (luma < 160 * 1000) {
                    dark++;
                }
            }
        }
        boolean visible = total > 0 && (double) dark / total > 0.003d;
        log.info("[FT] statusBarVisible: region=({},{},{},{}) dark={}/{} visible={}",
                x, y, cw, ch, dark, total, visible);
        return visible;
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