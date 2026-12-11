package com.qa.reporttest.notepad;

import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import com.qa.winat.robot.OcrDriver;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.List;

/**
 * Фокус-диагностика: находит ли OCR слово «Изменить» в предоставленном снимке
 * {@code testdata/notepad_01.png}.  Выводим ТОЛЬКО числа (кол-во совпадений и
 * длину слов), чтобы не путать с проблемой кодировки консоли для кириллицы.
 */
@Slf4j
class NotepadOcrDebugTest {

    private static final String RES = "/testdata/notepad_01.png";
    private static final String NEEDLE = "\u0418\u0437\u043c\u0435\u043d\u0438\u0442\u044c"; // Изменить

    @Test
    @DisplayName("OCR-диагностика снимка notepad_01.png (только числа)")
    void ocrDebug() throws Exception {
        OcrDriver ocr = new OcrDriver();

        BufferedImage img;
        try (InputStream in = NotepadOcrDebugTest.class.getResourceAsStream(RES)) {
            if (in == null) {
                log.warn("[DBG] ресурс {} не найден", RES);
                return;
            }
            img = ImageIO.read(in);
        }
        log.info("[DBG] размер: {}x{}", img.getWidth(), img.getHeight());

        List<OcrDriver.OcrWord> block = ocr.readWordsOfImage(img);
        List<OcrDriver.OcrWord> sparse = ocr.readScreenWords(img);

        // Слова с высотой ~13..20 в верхней трети — это строка меню (Файл/Изменить/Просмотр).
        int menuRowWords = 0;
        for (OcrDriver.OcrWord w : block) {
            if (w.box.y < 200 && w.box.height >= 8 && w.box.height <= 22) {
                menuRowWords++;
            }
        }
        log.info("[DBG] block слов={} sparse={} меню-ряд(block)={}", block.size(), sparse.size(), menuRowWords);

        report(ocr, img, "block", ocr.findByText(img, NEEDLE));
        report(ocr, img, "sparse", ocr.findScreenText(img, NEEDLE));
        report(ocr, img, "sparse+fuzzy1", ocr.findScreenText(img, NEEDLE, 1, 0f));
        report(ocr, img, "block+fuzzy1", ocr.findByText(img, NEEDLE, 1, 0f));
    }

    private static void report(OcrDriver ocr, BufferedImage img, String label, List<OcrDriver.OcrWord> hits) {
        StringBuilder sb = new StringBuilder();
        sb.append("find '").append(label).append("' -> hits=").append(hits.size());
        for (OcrDriver.OcrWord w : hits) {
            sb.append(" | box=").append(w.box).append(" conf=").append(Math.round(w.confidence))
                    .append(" textLen=").append(w.text.length());
        }
        log.info("[DBG] {}", sb.toString());
    }
}