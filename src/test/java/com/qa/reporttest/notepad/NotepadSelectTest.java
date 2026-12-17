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
import com.qa.winat.robot.WinElement;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * Проверка выбора пункта в селекте (ComboBox) диалога «Сохранить как» Блокнота
 * и новых возможностей локатора (By.xpath, составной By, Locator.toWinElement).
 *
 * <p><b>Реальный Блокнот (Win11, русская локаль).</b> Диалог «Сохранить как» —
 * это стандартный диалог {@code #32770}, который открывается через
 * {@code Ctrl+Shift+S}.  Селект «тип файла» в нём содержит только
 * {@code Текстовые документы (*.txt)} и {@code Все файлы (*.*)} — опции «H1»
 * в системном Блокноте НЕТ (это не rich-редактор). Поэтому тест:
 * <ul>
 *   <li>проверяет резолв {@link By#xpath} и составного {@link By} по дереву;
 *   <li>проверяет {@code Locator.toWinElement()} переход к {@link WinElement};
 *   <li>реально ОТКРЫВАЕТ диалог сохранения и ВЫБИРАЕТ имеющийся пункт селекта
 *       «Все файлы» через комбо-методы {@link WinElement}.</li>
 * </ul>
 */
@Slf4j
class NotepadSelectTest {

    private static final String NOTEPAD = System.getenv().getOrDefault(
            "WIN_DIR", "C:\\WINDOWS\\system32") + "\\notepad.exe";

    @Test
    @DisplayName("Notepad: By.xpath + составной By + Locator.toWinElement + выбор в селекте «тип файла»")
    void selectTypeViaCombo() throws Exception {
        WinProcess app = WinDriver.launch(NOTEPAD, "C:\\WINDOWS");
        WinWindow main = null;
        try {
            main = NotepadDemoTest.notepadWindow(15000);
            assertNotNull(main, "Блокнот не открылся / окно не найдено");
            log.info("[H1] главное окно: '{}' className={} pid={}", main.title(), main.className(), app.pid());

            // ===== 1. By.xpath: резолв реального дочернего контрола (NotepadTextBox). =====
            List<WinWindow> xpathEdits = main.children(By.xpath("//NotepadTextBox"));
            log.info("[H1] By.xpath(//NotepadTextBox) -> {} controls", xpathEdits.size());
            assertFalse(xpathEdits.isEmpty(),
                    "Блокнот должен иметь дочерний NotepadTextBox, найденный через By.xpath(//NotepadTextBox)");

            // ===== 2. Составной By: className + title (AND) на дочернем узле. =====
            List<WinWindow> composite = main.children(By.className("NotepadTextBox").andTitle(""));
            log.info("[H1] By.className('NotepadTextBox').andTitle('') -> {} controls", composite.size());
            assertFalse(composite.isEmpty(),
                    "Составной By (NotepadTextBox + title='') должен найти дочерний узел");

            // ===== 3. Locator -> WinElement (переход к элементу). =====
            WinElement editorEl = main.locator(By.xpath("//NotepadTextBox")).toWinElement();
            assertNotNull(editorEl, "toWinElement() должен вернуть WinElement дочернего узла");
            log.info("[H1] Locator.toWinElement() -> bounds={} isCombo={}",
                    editorEl.bounds(), editorEl.isComboBox());

            // ===== 4. Открыть диалог «Сохранить как» и выбрать пункт селекта. =====
            main.goToThisWindow();
            WinDriver.sleep(300);
            int[] r = main.rect();
            Mouse.clickAt(r[0] + (r[2] - r[0]) / 2, r[1] + (r[3] - r[1]) / 2);
            WinDriver.sleep(200);
            Mouse.type("Тип H1 селект");
            WinDriver.sleep(300);

            main.goToThisWindow();
            Mouse.waitForeground(5000, main.handle());
            WinKey.ctrlShift(WinKey.VK_S);
            WinDriver.sleep(2500);

            WinWindow dlg = waitForSaveAs(5000);
            assertNotNull(dlg, "Диалог «Сохранить как» не открылся после Ctrl+Shift+S");
            log.info("[H1] открыт диалог: '{}' class={}", dlg.title(), dlg.className());

            // Выбираем ComboBox «Тип файла» (содержит пункт с расширением '*.').
            List<WinWindow> combos = dlg.children(By.className("ComboBox"));
            assertFalse(combos.isEmpty(), "В диалоге «Сохранить как» должен быть ComboBox");
            int typeIdx = -1;
            for (int i = 0; i < combos.size(); i++) {
                if (combos.get(i).comboItems().stream().anyMatch(it -> it.contains("*."))) {
                    typeIdx = i;
                    log.info("[H1] селект «тип файла» → индекс {} items={}",
                            i, combos.get(i).comboItems());
                    break;
                }
            }
            assertTrue(typeIdx >= 0, "Среди ComboBox не найден селект «тип файла» (нет пункта со '*.') ");

            // Составной By + nth() + Locator.toWinElement() → WinElement комбо.
            WinElement typeCombo = dlg.locator(By.className("ComboBox").andTitle("").nth(typeIdx)).toWinElement();
            assertTrue(typeCombo.isComboBox(), "Локатор (ComboBox + nth) должен указывать на ComboBox");

            // Реальный выбор варианта: «Все файлы (*.*)».
            log.info("[H1] выбираю пункт селекта «Все файлы» ...");
            int picked = typeCombo.selectComboContains("Все файлы");
            assertTrue(picked >= 0, "Не удалось выбрать «Все файлы» в селекте «тип файла»");
            log.info("[H1] выбран индекс={} текст='{}'", picked, typeCombo.comboItem(picked));

            log.info("[H1] RESULT: By.xpath + составной By + toWinElement + выбор в селекте OK");

            dlg.close();
        } finally {
            if (main != null) {
                main.close();
            }
            app.terminate();
        }
    }

    /** Найдите видимый диалог «Сохранить как» ({@code #32770}) среди всех окон. */
    private static WinWindow waitForSaveAs(long timeoutMs) throws Exception {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            for (WinWindow w : WinProcess.topWindows()) {
                if (!w.isVisible()) {
                    continue;
                }
                if ("#32770".equals(w.className())
                        && (w.title().contains("Сохранить как") || w.title().toLowerCase().contains("save as"))) {
                    return w;
                }
            }
            WinDriver.sleep(200);
        }
        return null;
    }
}
