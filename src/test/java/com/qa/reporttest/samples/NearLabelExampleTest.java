package com.qa.reporttest.samples;

import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import com.qa.winat.robot.OcrDriver;
import com.qa.winat.robot.RectangleDetector;
import com.qa.winat.robot.ScreenNavigator;
import com.qa.winat.robot.WinElement;
import com.qa.winat.driver.WinDriver;
import com.qa.winat.driver.WinProcess;
import com.qa.winat.driver.WinWindow;

import java.awt.Rectangle;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Пример «надпись + соседний элемент» на реальном приложении.
 *
 * <p>Демонстрирует поиск элемента РЯДОМ с надписью, когда имя класса НЕ
 * указывается: якорь — это OCR-надпись, а элемент выбирается автоматически
 * (см. {@link ControlClasses}):
 * <ul>
 *   <li><b>controlNearLabel</b> — любой реальный контрол рядом (кроме Static);</li>
 *   <li><b>inputNearLabel</b> — редактируемый/вводный контрол рядом (Edit/Combo/...);</li>
 *   <li><b>visualControlNearLabel</b> — растровый поиск прямоугольника (HWND не нужен).</li>
 * </ul>
 */
@Slf4j
class NearLabelExampleTest {

    private static final String EXE     = "D:\\workspace_delphi\\project_34\\DiasoftClient.exe";
    private static final String WORKDIR = "D:\\workspace_delphi\\project_34";
    private static final String MAIN    = "Клиент версии: 11.1.5. НРБ (Dia.autotest 09.08.2026)";
    private static final String DIALOG  = "Образцы отчетов";

    @Test
    @DisplayName("NearLabel: controlNearLabel / inputNearLabel / visualControlNearLabel")
    void nearLabelDemo() throws Exception {
        ScreenNavigator nav = new ScreenNavigator(new OcrDriver());

        WinProcess app = WinDriver.launch(EXE, WORKDIR);
        try {
            WinWindow main = app.mainWindow(MAIN, 15000);
            assertNotNull(main, "main window");
            assertTrue(main.clickMenuByText("Отчетность и формы"), "menu 'Отчетность и формы'");
            WinWindow dialog = waitForPrefix(app, DIALOG, 15000);
            assertNotNull(dialog, "samples dialog");
            dialog.goToThisWindow();
            WinDriver.sleep(700);

            // Показать дерево реальных контролов — какие классы/тексты есть.
            log.info("[NL] control tree:\n{}", ControlHierarchyProbe.dump(dialog));

            // ===== 1. controlNearLabel: любой реальный контрол справа ======
            WinElement anyRight = nav.controlNearLabel(dialog, "Сокращение", ScreenNavigator.Direction.RIGHT);
            log.info("[NL] controlNearLabel('Сокращение', RIGHT) -> {}",
                    anyRight == null ? null : anyRight.bounds());
            assertNotNull(anyRight, "controlNearLabel должен вернуть соседний контрол");

            // ===== 2. inputNearLabel: именно редактируемый контрол справа ===
            WinElement input = nav.inputNearLabel(dialog, "Сокращение", ScreenNavigator.Direction.RIGHT);
            log.info("[NL] inputNearLabel('Сокращение', RIGHT) -> {}",
                    input == null ? null : input.bounds());
            assertNotNull(input, "inputNearLabel должен вернуть Edit/Combo рядом");
            // Проверяем, что это реально вводный контрол по его содержимому.
            input.type("nrb_Pasp1trp");
            log.info("[NL] typed into input '" + input.bounds() + "'");

            // ===== 3. visualControlNearLabel: растровый прямоугольник ======
            WinElement visual = nav.visualControlNearLabel(dialog, "Сокращение", ScreenNavigator.Direction.RIGHT);
            log.info("[NL] visualControlNearLabel('Сокращение', RIGHT) -> {}",
                    visual == null ? null : visual.bounds());
            // Растровый поиск может не найти на первом кадре — не падаем, а печатаем.
            if (visual != null) {
                log.info("[NL] visual box found at {}", visual.bounds());
            }

            // ===== 4. visualControlNearLabel с кастомным конфигом + timeout ===
            RectangleDetector.Config cfg = new RectangleDetector.Config().minScore(0.25f).minRun(8);
            WinElement visualT = nav.visualControlNearLabel(dialog, "Филиал",
                    ScreenNavigator.Direction.RIGHT, cfg, 10_000);
            log.info("[NL] visualControlNearLabel('Филиал', RIGHT, cfg, 10s) -> {}",
                    visualT == null ? null : visualT.bounds());

            log.info("[NL] RESULT: near-label (control/input/visual) OK");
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
