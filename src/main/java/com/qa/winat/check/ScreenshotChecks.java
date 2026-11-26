package com.qa.winat.check;

import ru.yandex.qatools.ashot.comparison.ImageDiff;
import ru.yandex.qatools.ashot.comparison.ImageDiffer;

import javax.imageio.ImageIO;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Screenshot comparison helpers built on Yandex AShot ({@link ImageDiffer}).
 *
 * <p>Use these to write visual checks ("check screenshots") for a Win32 window:
 * capture a baseline once, re-capture later, and assert the diff is within a
 * tolerance.  The helpers work on any {@link BufferedImage}, so they integrate
 * with {@code com.qa.winat.robot.Screenshot} (screen / window capture) and
 * with plain image files.
 */
public final class ScreenshotChecks {

    private ScreenshotChecks() {
    }

    /**
     * Compare two same-size images with AShot.
     *
     * @param expected baseline image
     * @param actual   image under test
     * @return the comparison result
     * @throws IllegalArgumentException if either image is null or the sizes differ
     */
    public static ScreenshotComparison compare(BufferedImage expected, BufferedImage actual) {
        if (expected == null || actual == null) {
            throw new IllegalArgumentException("expected and actual must both be non-null");
        }
        if (expected.getWidth() != actual.getWidth() || expected.getHeight() != actual.getHeight()) {
            throw new IllegalArgumentException(
                    "images differ in size: expected " + expected.getWidth() + "x" + expected.getHeight()
                            + ", actual " + actual.getWidth() + "x" + actual.getHeight());
        }

        // AShot exposes the diff as a highlighted image plus a pixel count
        // (in 1.5.4 getDiffSize() returns int).  We also drive the metrics
        // from the highlighted image so we can compute a bounding box and a
        // robust pixel count without depending on the exact AShot version.
        ImageDiff diff = new ImageDiffer().makeDiff(expected, actual);
        BufferedImage diffImage = diff.getDiffImage();

        // Count differing pixels ourselves so the metric is reliable and
        // version-independent (AShot does not expose a direct pixel count).
        long diffPixels = countDiffPixels(expected, actual);
        // Bounding box that covers all differing pixels (null if identical).
        Rectangle area = diffAreaOf(diffPixels, expected, actual);

        return new ScreenshotComparison(expected, actual, diffPixels, diffImage, area);
    }

    /**
     * Compare a baseline file against a freshly captured screenshot file.
     *
     * @param expected baseline PNG
     * @param actual   current PNG
     */
    public static ScreenshotComparison compareFiles(Path expected, Path actual) throws IOException {
        return compare(ImageIO.read(expected.toFile()), ImageIO.read(actual.toFile()));
    }

    /**
     * Compare a baseline image against the capture of the whole screen / window.
     *
     * <p>A convenient entry point for the "check screenshot" workflow: capture
     * the desktop (or a window) via {@code com.qa.winat.robot.Screenshot}, then
     * compare it to a stored baseline.
     */
    public static ScreenshotComparison compareScreen(BufferedImage actual, Path baselinePng) throws IOException {
        BufferedImage baseline = ImageIO.read(baselinePng.toFile());
        return compare(baseline, actual);
    }

    /** Save a comparison (expected / actual / diff) into a report folder. */
    public static void saveDiff(ScreenshotComparison cmp, Path outDir, String name) throws IOException {
        Files.createDirectories(outDir);
        if (cmp.expected() != null) {
            ImageIO.write(cmp.expected(), "png", outDir.resolve(name + "_expected.png").toFile());
        }
        if (cmp.actual() != null) {
            ImageIO.write(cmp.actual(), "png", outDir.resolve(name + "_actual.png").toFile());
        }
        if (cmp.diffImage() != null) {
            ImageIO.write(cmp.diffImage(), "png", outDir.resolve(name + "_diff.png").toFile());
        }
    }

    /**
     * Assert helper for checks: throws {@link AssertionError} when the diff
     * exceeds the tolerated ratio.
     */
    public static void assertWithin(ScreenshotComparison cmp, double tolerance) {
        if (!cmp.matchesWithin(tolerance)) {
            throw new AssertionError("Screenshots differ beyond tolerance " + tolerance + ": " + cmp);
        }
    }

    private static long countDiffPixels(BufferedImage expected, BufferedImage actual) {
        int w = expected.getWidth();
        int h = expected.getHeight();
        // Scan in rows for speed; bail on large buffers after a big mismatch is
        // not needed here (full-screen is ~2M px, acceptable for a check).
        long count = 0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (expected.getRGB(x, y) != actual.getRGB(x, y)) {
                    count++;
                }
            }
        }
        return count;
    }

    /**
     * Compute the bounding box that covers all differing pixels between two
     * same-size images, or {@code null} when the images are identical.
     */
    private static Rectangle diffAreaOf(long diffPixels, BufferedImage expected, BufferedImage actual) {
        if (diffPixels == 0) {
            return null;
        }
        int w = expected.getWidth();
        int h = expected.getHeight();
        int minX = w, minY = h, maxX = -1, maxY = -1;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (expected.getRGB(x, y) != actual.getRGB(x, y)) {
                    if (x < minX) {
                        minX = x;
                    }
                    if (x > maxX) {
                        maxX = x;
                    }
                    if (y < minY) {
                        minY = y;
                    }
                    if (y > maxY) {
                        maxY = y;
                    }
                }
            }
        }
        if (maxX < minX) {
            return null;
        }
        return new Rectangle(minX, minY, maxX - minX + 1, maxY - minY + 1);
    }
}
