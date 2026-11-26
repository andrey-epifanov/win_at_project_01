package com.qa.reporttest.samples;

import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import com.qa.winat.robot.OcrDriver;
import com.qa.winat.robot.ScreenDriver;
import com.qa.winat.robot.Waiting;
import com.qa.winat.robot.WinElement;
import com.qa.winat.driver.WinDriver;
import com.qa.winat.driver.WinProcess;
import com.qa.winat.driver.WinWindow;

import java.awt.Rectangle;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Проверка «безоконной» навигации {@link ScreenDriver} на реальном приложении
 * {@code D:\workspace_delphi\project_34\DiasoftClient.exe}:
 *
 * <ul>
 *   <li><b>поиск текста по всему экрану</b> — {@link ScreenDriver#findText(String)},
 *       БЕЗ привязки к {@link WinWindow};</li>
 *   <li><b>клик по найденному элементу</b> — {@link WinElement#click()}
 *       (экранные координаты);</li>
 *   <li><b>клик по произвольным координатам</b> — {@link ScreenDriver#clickAt(int, int)};</li>
 *   <li><b>печать текста</b> — {@link ScreenDriver#type(String)} в сфокусированный
 *       контрол.</li>
 * </ul>
 *
 * <p>Поиск по экрану захватывает ВЕСЬ десктоп, поэтому приложение должно быть в
 * foreground (окно диалога «Образцы отчетов»).
 */
@Slf4j
class ScreenDriverTest {

    private static final String EXE     = "D:\\workspace_delphi\\project_34\\DiasoftClient.exe";
    private static final String WORKDIR = "D:\\workspace_delphi\\project_34";
    private static final String MAIN    = "Клиент версии: 11.1.5. НРБ (Dia.autotest 09.08.2026)";
    private static final String DIALOG  = "Образцы отчетов";
    private static final Path SHOTS    = Path.of("screenshots");

    @Test
    @DisplayName("ScreenDriver: findText по всему экрану + клик + type (без WinWindow)")
    void screenSearchAndClick() throws Exception {
        // ScreenDriver работает полностью без WinWindow.
        ScreenDriver screen = new ScreenDriver(new OcrDriver());

        WinProcess app = WinDriver.launch(EXE, WORKDIR);
        try {
            WinWindow main = app.mainWindow(MAIN, 15000);
            assertNotNull(main, "main window");
            assertTrue(main.clickMenuByText("Отчетность и формы"), "menu 'Отчетность и формы'");
            WinWindow dialog = waitForPrefix(app, DIALOG, 15000);
            assertNotNull(dialog, "samples dialog");
            WinDriver.sleep(700);

            // Приводим диалог в foreground, чтобы его текст попал в скан экрана.
            dialog.goToThisWindow();
            WinDriver.sleep(500);

            // Область диалога в экранных координатах (из rect окна).  Сами
            // операции навигации (поиск/клик/ввод) — через ScreenDriver, без WinWindow.
            int[] dr = dialog.rect();
            Rectangle dialogRegion = new Rectangle(dr[0], dr[1], dr[2] - dr[0], dr[3] - dr[1]);
            log.info("[SD] dialog screen region = {}", dialogRegion);

            // ===== 1. поиск текста по ЭКРАННОЙ ОБЛАСТИ (без WinWindow) =====
            WinElement label = screen.findText("Сокращение", dialogRegion);
            assertNotNull(label, "screen findText('Сокращение', region)");
            log.info("[SD] findText('Сокращение', region) -> bounds={} pos={}",
                    label.bounds(), label.position());
            assertTrue(label.position().x > 0 && label.position().y > 0, "element in screen coords");

            // ===== 2. другие экранные тексты ============================
            WinElement branch = screen.findText("Филиал", dialogRegion);
            assertNotNull(branch, "screen findText('Филиал', region)");
            log.info("[SD] findText('Филиал', region) -> bounds={}", branch.bounds());

            // ===== 3. клик по элементу (WindElement.click, экранные коорд.) ===
            screen.click(label); // клик по тексту «Сокращение» (на сам текст)
            WinDriver.sleep(300);
            log.info("[SD] clicked screen label at {}", label.position());

            // ===== 4. клик по произвольным координатам ===================
            screen.clickAt(label.centerScreenX(), label.centerScreenY());
            WinDriver.sleep(300);
            log.info("[SD] clickAt({},{})", label.centerScreenX(), label.centerScreenY());

            // ===== 5. печать текста в сфокусированный контрол ============
            screen.type("nrb_Pasp1trp");
            WinDriver.sleep(300);
            log.info("[SD] typed 'nrb_Pasp1trp' via screen.type()");

            log.info("[SD] RESULT: screen findText + click + clickAt + type OK (без WinWindow)");
        } finally {
            app.terminate();
        }
    }

    @Test
    @DisplayName("Waiting.waitForText: дождаться текста на экране, вернуть элемент")
    void waitForTextAppears() throws Exception {
        ScreenDriver screen = new ScreenDriver(new OcrDriver());

        WinProcess app = WinDriver.launch(EXE, WORKDIR);
        try {
            WinWindow main = app.mainWindow(MAIN, 15000);
            assertNotNull(main, "main window");
            assertTrue(main.clickMenuByText("Отчетность и формы"), "menu 'Отчетность и формы'");
            WinWindow dialog = waitForPrefix(app, DIALOG, 15000);
            assertNotNull(dialog, "samples dialog");
            dialog.goToThisWindow();
            WinDriver.sleep(700);

            int[] dr = dialog.rect();
            Rectangle region = new Rectangle(dr[0], dr[1], dr[2] - dr[0], dr[3] - dr[1]);

            // ==== 1. текст присутствует -> элемент возвращается ==========
            WinElement label = Waiting.waitForText(screen, "Сокращение", region, 15_000);
            assertNotNull(label, "waitForText('Сокращение') должен вернуть элемент");
            log.info("[SD] waitForText('Сокращение') -> bounds={}", label.bounds());

            // ==== 2. текст отсутствует -> null, и это быстро (таймаут короткий) ===
            long start = System.currentTimeMillis();
            WinElement never = Waiting.waitForText(screen, "ТакогоТекстаНетНаЭкране123", region, 3_000);
            long elapsed = System.currentTimeMillis() - start;
            assertNull(never, "waitForText несуществующего текста должен вернуть null");
            log.info("[SD] waitForText(nonexistent) -> null за {} мс", elapsed);
            assertTrue(elapsed < 10_000, "несуществующий текст не должен ждать слишком долго");

            log.info("[SD] RESULT: Waiting.waitForText (found + null-on-timeout) OK");
        } finally {
            app.terminate();
        }
    }

    private static WinWindow waitForPrefix(WinProcess app, String prefix, long timeoutMs) {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            WinWindow w = app.windowByPidAndTitlePrefix(prefix);
            if (w != null && w.isVisible()) {
                return w;
            }
            WinDriver.sleep(200);
        }
        return null;
    }
}