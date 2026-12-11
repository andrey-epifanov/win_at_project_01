package com.qa.reporttest.notepad;

import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import com.qa.winat.robot.OcrDriver;
import com.qa.winat.robot.WinElement;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.qa.winat.robot.OcrDriver.OcrWord;

/**
 * Детерминированный unit-тест технологии поиска элемента по тексту на готовом
 * скриншоте {@code testdata/notepad_01.png} (Блокнот, кнопка меню «Изменить»).
 *
 * <p><b>Зачем отдельный тест на картинке.</b> Живой тест использует
 * {@code WinWindow.screenshot()} (PrintWindow), который у Win11-Блокнота не
 * отрисовывает строку меню — поэтому «Изменить» там не находилась.  На реальном
 * снимке экрана меню видно, и этот тест проверяет саму технологию поиска по
 * тексту на растровой картинке, без зависимости от окна/окружения.
 *
 * <p>Отрабатываем технологию на одном снимке:
 * <ul>
 *   <li><b>точный поиск</b> {@link OcrDriver#findByText(BufferedImage, String)};</li>
 *   <li><b>fuzzy</b> {@link OcrDriver#findByTextFuzzy(BufferedImage, String, int)} —
 *       ищем «Изменить» с одной опечаткой, а находим реальную;</li>
 *   <li><b>порог confidence</b> {@link OcrDriver#findByText(BufferedImage, String, int, float)};</li>
 *   <li><b>координаты</b> — из {@link OcrWord#box} достаём центр, который можно
 *       использовать для клика по экрану (аналог {@link WinElement#centerScreenX()}
 *       в безоконном режиме).</li>
 * </ul>
 */
@Slf4j
class NotepadMenuByTextTest {

    private static final String RES = "/testdata/notepad_01.png";
    /** Пункт меню «Изменить» (русская локаль) или «Edit» (английская). */
    private static final String[] EDIT_MENU_CANDIDATES = {"\u0418\u0437\u043c\u0435\u043d\u0438\u0442\u044c", "Edit"};

    @Test
    @DisplayName("Снимок notepad_01.png: точный + fuzzy + confidence поиск меню 'Изменить'")
    void findEditMenuByTextOnImage() throws Exception {
        OcrDriver ocr = new OcrDriver();
        BufferedImage img;
        try (InputStream in = NotepadMenuByTextTest.class.getResourceAsStream(RES)) {
            assertTrue(in != null, "ресурс " + RES + " не найден");
            img = ImageIO.read(in);
        }
        log.info("[BT] снимок: {}x{}", img.getWidth(), img.getHeight());

        // === 1. ТОЧНЫЙ поиск: «Изменить» (или «Edit») — ровно один пункт меню. ===
        OcrWord hit = null;
        String menuText = null;
        for (String cand : EDIT_MENU_CANDIDATES) {
            List<OcrWord> exact = ocr.findByText(img, cand);
            if (!exact.isEmpty()) {
                hit = exact.get(0);
                menuText = cand;
                break;
            }
        }
        assertTrue(hit != null, "на снимке должен быть пункт меню 'Изменить' или 'Edit'");
        log.info("[BT] точный: '{}' box={} conf={}", menuText, hit.box, Math.round(hit.confidence));

        // Кнопка меню в верхней строке (меню Блокнота), поэтому Y должен быть в
        // верхней трети, а ширина — как у слова/пункта (не у всего окна).
        assertTrue(hit.box.y < img.getHeight() / 3, "меню 'Изменить' должно быть в верхней трети: " + hit.box);
        assertTrue(hit.box.width > 30, "пункт меню не может быть уже 30px: " + hit.box);

        // === 2. FUZZY: ищем пункт меню с одной опечаткой — находим настоящий. ===
        String typo = menuText.substring(0, menuText.length() - 1) + "z"; // одна замена
        List<OcrWord> fuzzy = ocr.findByTextFuzzy(img, typo, 1);
        assertTrue(!fuzzy.isEmpty(), "fuzzy (допуск 1) должен найти пункт меню при опечатке");
        log.info("[BT] fuzzy:'{}' -> {} совпад.(первое box={} conf={})",
                typo, fuzzy.size(), fuzzy.get(0).box, Math.round(fuzzy.get(0).confidence));
        assertTrue(fuzzy.get(0).box.contains(hit.box.getLocation()),
                "fuzzy-совпадение должно указывать на тот же пункт (" + hit.box + ")");

        // === 3. CONFIDENCE: с достаточно низким порогом — тоже находим. ===
        List<OcrWord> conf = ocr.findByText(img, menuText, 1, 40f);
        assertTrue(!conf.isEmpty(), "поиск с confidence>=40 должен найти пункт меню");
        log.info("[BT] conf>=40: {} совпад.(первое box={} conf={})",
                conf.size(), conf.get(0).box, Math.round(conf.get(0).confidence));

        // === 4. КООРДИНАТЫ ДЛЯ КЛИКА (без окна): центр пункта меню. ===
        int cx = hit.box.x + hit.box.width / 2;
        int cy = hit.box.y + hit.box.height / 2;
        log.info("[BT] центр '{}' -> ({},{}) (можно кликать по этим экранным координатам)",
                menuText, cx, cy);
        assertTrue(cx > 0 && cy > 0, "центр должен быть положительным");

        log.info("[BT] RESULT: точный + fuzzy + confidence + координаты OK (box={}, меню='{}') на notepad_01.png",
                hit.box, menuText);
    }
}