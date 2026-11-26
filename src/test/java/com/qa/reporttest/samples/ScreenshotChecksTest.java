package com.qa.reporttest.samples;

import com.qa.winat.check.ScreenshotChecks;
import com.qa.winat.check.ScreenshotComparison;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for the AShot-based screenshot checks ({@link ScreenshotChecks}).
 *
 * <p>Images are synthesised in memory (no app / OS window needed), matching the
 * style of {@link ScreenNavigatorTest}.
 */
class ScreenshotChecksTest {

    private static BufferedImage image(Color fill) {
        BufferedImage img = new BufferedImage(40, 20, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(fill);
        g.fillRect(0, 0, 40, 20);
        g.dispose();
        return img;
    }

    @Test
    @DisplayName("identical images match with zero diff pixels")
    void identicalImagesMatch() {
        BufferedImage a = image(Color.WHITE);
        BufferedImage b = image(Color.WHITE);
        ScreenshotComparison cmp = ScreenshotChecks.compare(a, b);
        assertTrue(cmp.matches());
        assertEquals(0, cmp.diffPixels());
        assertEquals(0.0, cmp.diffRatio());
        assertNotNull(cmp.diffImage());
    }

    @Test
    @DisplayName("one-pixel change is detected and reported as a diff")
    void smallChangeIsDiff() {
        BufferedImage expected = image(Color.WHITE);
        BufferedImage actual = image(Color.WHITE);
        actual.setRGB(10, 5, Color.RED.getRGB());

        ScreenshotComparison cmp = ScreenshotChecks.compare(expected, actual);
        assertFalse(cmp.matches());
        assertEquals(1, cmp.diffPixels());
        assertTrue(cmp.diffPixels() > 0);
        // one changed pixel out of 40x20=800
        assertTrue(cmp.diffRatio() < 0.01);
        // well within a sloppy tolerance
        assertTrue(cmp.matchesWithin(0.02));
        // but fails a zero tolerance
        assertFalse(cmp.matchesWithin(0.0));
    }

    @Test
    @DisplayName("assertWithin throws when diff exceeds tolerance")
    void assertWithinThrowsOnBigDiff() {
        BufferedImage expected = image(Color.WHITE);
        BufferedImage actual = image(Color.BLACK);
        ScreenshotComparison cmp = ScreenshotChecks.compare(expected, actual);
        // entire image differs -> ratio == 1.0 > 0.5
        assertThrows(AssertionError.class, () -> ScreenshotChecks.assertWithin(cmp, 0.5));
        // smaller tolerance passes
        ScreenshotChecks.assertWithin(cmp, 1.0);
    }

    @Test
    @DisplayName("throws on null or mismatched sizes")
    void rejectsBadInputs() {
        BufferedImage img = image(Color.WHITE);
        assertThrows(IllegalArgumentException.class, () -> ScreenshotChecks.compare(null, img));
        assertThrows(IllegalArgumentException.class, () -> ScreenshotChecks.compare(img, null));
        BufferedImage bigger = new BufferedImage(80, 20, BufferedImage.TYPE_INT_RGB);
        assertThrows(IllegalArgumentException.class, () -> ScreenshotChecks.compare(img, bigger));
    }
}
