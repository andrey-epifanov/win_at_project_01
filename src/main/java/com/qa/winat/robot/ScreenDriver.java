package com.qa.winat.robot;

import lombok.extern.slf4j.Slf4j;

import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import javax.imageio.ImageIO;

/**
 * Screen-level navigation that does NOT depend on any {@code WinWindow}.
 *
 * <p>Operations work on a whole-desktop capture (GDI BitBlt) and SCREEN
 * coordinates:
 * <ul>
 *   <li>{@link #findText(String)} / {@link #findText(String, Path, String)} —
 *       find an element by its visible text anywhere on the screen;</li>
 *   <li>{@link #findByImage(Path, float)} — find an element by a reference image
 *       (icon / text-less button);</li>
 *   <li>{@link #clickAt(int, int)} / {@link #doubleClickAt(int, int)} — click at
 *       absolute screen coordinates;</li>
 *   <li>{@link #type(String)} — type text into the currently focused control.</li>
 * </ul>
 *
 * <p>Every locating method returns a {@link WinElement} whose bounds are in
 * SCREEN pixels, so {@link WinElement#click()} works directly.
 */
@Slf4j
public final class ScreenDriver {

    private final OcrDriver ocr;

    public ScreenDriver() {
        this(new OcrDriver());
    }

    public ScreenDriver(OcrDriver ocr) {
        this.ocr = ocr;
    }

    /** OCR, используемый этим драйвером (для построения таблиц/ячеек). */
    public OcrDriver ocr() {
        return ocr;
    }

    // ===== capture =======================================================

    /** Capture the whole desktop and return the screenshot PNG. */
    public File captureScreen(Path dir, String fileName) throws IOException {
        return Screenshot.captureScreen(dir, fileName);
    }

    /** OCR the whole screen and return all recognised words (in screen pixels). */
    public List<OcrDriver.OcrWord> readScreenWords() throws IOException {
        BufferedImage img = ImageIO.read(Screenshot.captureScreen(Path.of("screenshots"), "screen.png"));
        return ocr.readWordsOfImage(img);
    }

    // ===== find text =====================================================

    /**
     * Find the first element whose visible text EQUALS {@code text}, anywhere on
     * the screen.  Uses screen-tuned OCR.  Returns a {@link WinElement} in
     * screen coordinates, or null.
     */
    public WinElement findText(String text) throws IOException {
        return first(findTextAll(text));
    }

    /**
     * Like {@link #findText(String)}, but saves the screen capture to
     * {@code dir}/{@code fileName} first (for debugging).
     */
    public WinElement findText(String text, Path dir, String fileName) throws IOException {
        return first(findTextAll(text, dir, fileName));
    }

    /**
     * Like {@link #findText(String, Path, String)} but allows up to {@code maxEdit}
     * single-character OCR errors per word and requires confidence >= {@code minConfidence}.
     * Returns the first element, or null.  See {@link OcrDriver#findByText(BufferedImage, String, int, float)}.
     */
    public WinElement findText(String text, Path dir, String fileName, int maxEdit, float minConfidence) throws IOException {
        return first(findTextAll(text, dir, fileName, maxEdit, minConfidence));
    }

    /**
     * Fuzzy/convenience variant: allow up to {@code maxEdit} character errors, no
     * confidence gate.  Returns the first element, or null.
     */
    public WinElement findTextFuzzy(String text, int maxEdit) throws IOException {
        return first(findTextAll(text, Path.of("screenshots"), "screen.png", maxEdit, 0f));
    }

    /**
     * Like {@link #findText(String, Path, String)} but keeps re-capturing and
     * searching until the text appears or {@code timeoutMs} elapses.  Returns the
     * element, or null.
     */
    public WinElement findText(String text, Path dir, String fileName, long timeoutMs) throws Exception {
        return Waiting.waitFor(() -> findText(text, dir, fileName), timeoutMs);
    }

    /**
     * Find ALL elements whose visible text EQUALS {@code text} (screen coords).
     * Matches a saved screen capture to {@code dir}/{@code fileName}.
     */
    public List<WinElement> findTextAll(String text) throws IOException {
        return findTextAll(text, Path.of("screenshots"), "screen.png");
    }

    /**
     * Find ALL elements whose visible text EQUALS {@code text} (screen coords),
     * saving the capture to {@code dir}/{@code fileName} for debugging.
     */
    public List<WinElement> findTextAll(String text, Path dir, String fileName) throws IOException {
        return findTextAll(text, dir, fileName, 0, 0f);
    }

    /**
     * Like {@link #findTextAll(String, Path, String)} but allows up to
     * {@code maxEdit} OCR errors per word and requires confidence >=
     * {@code minConfidence}.  Returns elements in screen coordinates.
     */
    public List<WinElement> findTextAll(String text, Path dir, String fileName, int maxEdit, float minConfidence) throws IOException {
        BufferedImage img = ImageIO.read(Screenshot.captureScreen(dir, fileName));
        List<OcrDriver.OcrWord> words = ocr.findScreenText(img, text, maxEdit, minConfidence);
        if (words.isEmpty()) {
            return List.of();
        }
        return words.stream()
                .map(w -> WinElement.elementAt(w.box, ocr))
                .toList();
    }

    /**
     * Find the first element whose visible text EQUALS {@code text} inside a
     * screen {@code region}.  The whole screen is captured, then cropped to the
     * region and OCR'd (this removes desktop noise and keeps the text legible,
     * unlike a full-screen OCR pass).  No {@code WinWindow} is needed — the
     * caller supplies a screen rectangle.  Returns a {@link WinElement} in
     * screen coordinates, or null.
     */
    public WinElement findText(String text, Rectangle region) throws IOException {
        return first(findTextAll(text, region));
    }

    /**
     * Like {@link #findText(String)} but keeps re-capturing and searching until the
     * text appears or {@code timeoutMs} elapses.  Returns the element, or null.
     */
    public WinElement findText(String text, long timeoutMs) throws Exception {
        return Waiting.waitFor(() -> findText(text), timeoutMs);
    }

    /**
     * Like {@link #findText(String, Rectangle)} but keeps re-capturing and searching
     * until the text appears in the region or {@code timeoutMs} elapses.  Returns the
     * element, or null.
     */
    public WinElement findText(String text, Rectangle region, long timeoutMs) throws Exception {
        return Waiting.waitFor(() -> findText(text, region), timeoutMs);
    }

    /**
     * Find ALL elements whose visible text EQUALS {@code text} inside a screen
     * {@code region}.  Bounds are returned in SCREEN coordinates.
     */
    public List<WinElement> findTextAll(String text, Rectangle region) throws IOException {
        return findTextAll(text, region, 0, 0f);
    }

    /**
     * Like {@link #findTextAll(String, Rectangle)} but allows up to {@code maxEdit}
     * OCR errors per word and requires confidence >= {@code minConfidence}.  Bounds
     * are in SCREEN coordinates.
     */
    public List<WinElement> findTextAll(String text, Rectangle region, int maxEdit, float minConfidence) throws IOException {
        BufferedImage full = ImageIO.read(Screenshot.captureScreen(Path.of("screenshots"), "screen.png"));
        Rectangle clipped = clip(region, full.getWidth(), full.getHeight());
        if (clipped == null) {
            return List.of();
        }
        BufferedImage crop = full.getSubimage(clipped.x, clipped.y, clipped.width, clipped.height);
        // Регион-кроп — это «окно» (блок формы), поэтому используем обычный
        // OCR-режим (PSM_BLOCK) с возможностью fuzzy + порога confidence.
        List<OcrDriver.OcrWord> words = ocr.findScreenText(crop, text, maxEdit, minConfidence);
        if (words.isEmpty()) {
            return List.of();
        }
        return words.stream()
                .map(w -> WinElement.elementAt(new Rectangle(
                        clipped.x + w.box.x, clipped.y + w.box.y, w.box.width, w.box.height), ocr))
                .toList();
    }

    /**
     * Like {@link #findText(String, Rectangle)} but allows up to {@code maxEdit}
     * OCR errors per word and requires confidence >= {@code minConfidence}.
     * Returns the first element, or null.
     */
    public WinElement findText(String text, Rectangle region, int maxEdit, float minConfidence) throws IOException {
        return first(findTextAll(text, region, maxEdit, minConfidence));
    }

    private static Rectangle clip(Rectangle r, int w, int h) {
        if (r == null) {
            return new Rectangle(0, 0, w, h);
        }
        int x1 = Math.max(0, r.x);
        int y1 = Math.max(0, r.y);
        int x2 = Math.min(w, r.x + r.width);
        int y2 = Math.min(h, r.y + r.height);
        if (x2 <= x1 || y2 <= y1) {
            return null;
        }
        return new Rectangle(x1, y1, x2 - x1, y2 - y1);
    }

    private static WinElement first(List<WinElement> list) {
        return list.isEmpty() ? null : list.get(0);
    }

    // ===== find by image =================================================

    /**
     * Find an element by a reference image (icon / text-less button).  Searches
     * the whole screen and returns the best match at or above {@code minScore},
     * or null.
     */
    public WinElement findByImage(Path templatePath, float minScore) throws IOException {
        TemplateMatcher matcher = TemplateMatcher.load(templatePath);
        BufferedImage img = ImageIO.read(Screenshot.captureScreen(Path.of("screenshots"), "screen_img.png"));
        List<TemplateMatcher.Match> found = matcher.matchIn(img, null, minScore);
        if (found.isEmpty()) {
            return null;
        }
        TemplateMatcher.Match m = found.get(0);
        return WinElement.elementAt(new Rectangle(m.x, m.y, m.width, m.height), ocr);
    }

    /**
     * Like {@link #findByImage(Path, float)} but keeps re-capturing and searching
     * until the element appears or {@code timeoutMs} elapses.  Returns the found
     * element, or {@code null} if it never appears.
     */
    public WinElement findByImage(Path templatePath, float minScore, long timeoutMs) throws Exception {
        return Waiting.waitFor(() -> findByImage(templatePath, minScore), timeoutMs);
    }

    // ===== mouse / keyboard =============================================

    /** Click once at absolute screen coordinates. */
    public void clickAt(int x, int y) {
        Mouse.clickAt(x, y);
    }

    /** Double-click at absolute screen coordinates. */
    public void doubleClickAt(int x, int y) {
        Mouse.doubleClickAt(x, y);
    }

    /** Type text into the currently focused control. */
    public void type(String value) {
        Mouse.type(value);
    }

    /** Bring a matched element to screen-space and click its center. */
    public void click(WinElement element) {
        element.click();
    }
}