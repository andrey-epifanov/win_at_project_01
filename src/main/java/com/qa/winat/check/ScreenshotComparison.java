package com.qa.winat.check;

import java.awt.Rectangle;
import java.awt.image.BufferedImage;

/**
 * Result of comparing two screenshots with Yandex AShot.
 *
 * <p>Carries the pixel-diff metrics AShot computed for the pair
 * ({@code expected}, {@code actual}), plus the diff-highlight image so a caller
 * can visualise exactly where the screens differ.
 */
public final class ScreenshotComparison {

    private final BufferedImage expected;
    private final BufferedImage actual;
    private final long diffPixels;
    private final BufferedImage diffImage;
    private final Rectangle diffArea;

    ScreenshotComparison(BufferedImage expected, BufferedImage actual,
                         long diffPixels, BufferedImage diffImage, Rectangle diffArea) {
        this.expected = expected;
        this.actual = actual;
        this.diffPixels = diffPixels;
        this.diffImage = diffImage;
        this.diffArea = diffArea;
    }

    /** The "expected" (baseline) image. */
    public BufferedImage expected() {
        return expected;
    }

    /** The "actual" (current) image. */
    public BufferedImage actual() {
        return actual;
    }

    /** Number of pixels that differ between the two images (0 == identical). */
    public long diffPixels() {
        return diffPixels;
    }

    /** The diff-highlight image (mismatching pixels are coloured). May be null if unavailable. */
    public BufferedImage diffImage() {
        return diffImage;
    }

    /** Bounding box that covers all differing pixels, or null if identical. */
    public Rectangle diffArea() {
        return diffArea;
    }

    /** Total number of pixels in the expected image (0 if null/empty). */
    public long totalPixels() {
        if (expected == null) {
            return 0;
        }
        return (long) expected.getWidth() * expected.getHeight();
    }

    /** Fraction of differed pixels in [0..1]; 0 == identical. */
    public double diffRatio() {
        long total = totalPixels();
        return total == 0 ? 0.0 : (double) diffPixels / total;
    }

    /** True when the two screenshots are pixel-identical. */
    public boolean matches() {
        return diffPixels == 0;
    }

    /**
     * True when the differences stay within the given tolerated ratio.
     *
     * @param toleranceRatio allowed diff ratio in [0..1] (e.g. 0.02 == 2%)
     */
    public boolean matchesWithin(double toleranceRatio) {
        return diffRatio() <= toleranceRatio;
    }

    @Override
    public String toString() {
        return String.format("ScreenshotComparison[diffPixels=%d total=%d ratio=%.4f%s]",
                diffPixels, totalPixels(), diffRatio(), matches() ? " (match)" : " (DIFF)");
    }
}
