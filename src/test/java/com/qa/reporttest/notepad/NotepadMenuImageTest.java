package com.qa.reporttest.notepad;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import com.qa.winat.robot.OcrDriver;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Верификация, что поиск «Изменить» по предоставленному снимку
 * {@code testdata/notepad_01.png} реально находит кнопку меню (детерминированно,
 * без запуска Блокнота).
 *
 * <p>Это закрывает вопрос «почему поиск по тексту не срабатывает»: на реальном
 * скриншоте OCR читает «Изменить» (эталон {@code hits=1}), значит проблема была
 * не в OCR-матчинге, а в источнике картинки (PrintWindow окна у Win11-Блокнота
 * не отрисовывает меню).
 */
class NotepadMenuImageTest {

    private static final String RES = "/testdata/notepad_01.png";
    /** Пункт меню «Изменить» (русская локаль) или «Edit» (английская). */
    private static final String[] EDIT_MENU_CANDIDATES = {"\u0418\u0437\u043c\u0435\u043d\u0438\u0442\u044c", "Edit"};

    @Test
    @DisplayName("Снимок notepad_01.png: OCR находит кнопку меню 'Изменить'")
    void findsEditMenuOnProvidedPng() throws Exception {
        OcrDriver ocr = new OcrDriver();
        BufferedImage img;
        try (InputStream in = NotepadMenuImageTest.class.getResourceAsStream(RES)) {
            assertTrue(in != null, "ресурс " + RES + " должен существовать");
            img = ImageIO.read(in);
        }

        OcrDriver.OcrWord hit = null;
        String menuText = null;
        for (String cand : EDIT_MENU_CANDIDATES) {
            List<OcrDriver.OcrWord> exact = ocr.findByText(img, cand);
            if (!exact.isEmpty()) {
                hit = exact.get(0);
                menuText = cand;
                break;
            }
        }
        assertTrue(hit != null, "на снимке notepad_01.png должен быть пункт меню 'Изменить' или 'Edit'");
        assertTrue(hit.box.width > 40, "пункт меню '" + menuText + "' не может быть шириной < 40px: " + hit.box);
    }
}