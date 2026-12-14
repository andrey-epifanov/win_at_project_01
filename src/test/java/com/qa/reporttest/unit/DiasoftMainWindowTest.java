package com.qa.reporttest.unit;

import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import com.qa.winat.robot.OcrDriver;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Проверяет, что OCR читает многословный пункт «Образцы отчетов» как одну фразу. */
@Slf4j
class DiasoftMainWindowTest {

    private static final String RES = "/testdata/diasoft_main_window.png";
    private static final String NEEDLE = "\u041e\u0431\u0440\u0430\u0437\u0446\u044b \u043e\u0442\u0447\u0435\u0442\u043e\u0432";

    @Test
    void findsMenuPhrase() throws Exception {
        OcrDriver ocr = new OcrDriver();
        BufferedImage img;
        try (InputStream in = DiasoftMainWindowTest.class.getResourceAsStream(RES)) {
            assertTrue(in != null, RES);
            img = ImageIO.read(in);
        }

        // block-режим (readWordsOfImage -> PSM_BLOCK, UPSCALE=2)
        List<OcrDriver.OcrWord> block = ocr.readWordsOfImage(img);
        log.info("[DM] слов всего: {}", block.size());
        for (OcrDriver.OcrWord w : block) {
            if (w.box.x >= 600 && w.box.x <= 800 && w.box.y >= 40 && w.box.y <= 80) {
                log.info("[DM]   region word='{}' box={} centerY={} conf={}",
                        w.text, w.box, w.centerY(), Math.round(w.confidence));
            }
        }

        // Точным поиском, без допуска на опечатки, фраза должна находиться.
        List<OcrDriver.OcrWord> hits = ocr.findByText(img, NEEDLE);
        log.info("[DM] findByText('{}') -> {}", NEEDLE, hits.size());
        for (OcrDriver.OcrWord w : hits) {
            log.info("[DM]   hit box={} conf={}", w.box, Math.round(w.confidence));
        }
        assertTrue(!hits.isEmpty(), "OCR must recognise the phrase 'Образцы отчетов'");
    }
}