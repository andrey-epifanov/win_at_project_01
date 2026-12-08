package com.qa.winat.robot;

import lombok.extern.slf4j.Slf4j;
import com.qa.winat.driver.WinWindow;

import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import javax.imageio.ImageIO;

/**
 * Screenshot-driven navigation above the generic {@code com.qa.winat.driver} toolkit.
 *
 * <p>It answers the following questions in screenshot terms:
 * <ol>
 *   <li><b>findText</b> — where on screen (OCR) does some text appear?</li>
 *   <li><b>findByTypeNear</b> — from that text, which nearby real HWND control
 *       of a given type (Edit / Button / ComboBox / ...) is in a chosen
 *       direction?  Directions: {@link Direction#LEFT}/{@link Direction#RIGHT}/
 *       {@link Direction#ABOVE}/{@link Direction#BELOW} (search a real control on
 *       that side) and {@link Direction#STRAIGHT}/{@link Direction#EQUAL} (return
 *       the control located exactly at the text point).</li>
 *   <li><b>findByImage</b> — where does a reference image (a text-less button /
 *       icon) appear in the screenshot?</li>
 * </ol>
 *
 * <p>Every locating method returns a {@link WinElement} — the found element
 * with its bounds and the standard set of actions (click / double-click / type /
 * text / screenshot / bounds).
 *
 * <p>Coordinate model: a screenshot PNG is 1:1 with the window's client pixels.
 * {@code WinWindow.rect()} gives the window's top-left on the physical screen,
 * so a screenshot point {@code (x,y)} maps to screen {@code (rect.left+x,
 * rect.top+y)}.  {@link WinElement#position()} and all click actions use that
 * mapping.
 */
@Slf4j
public final class ScreenNavigator {

    /** Directions to look from an anchor text / point. */
    public enum Direction {
        LEFT, RIGHT, ABOVE, BELOW,
        /** The element located exactly AT the anchor text point. */
        STRAIGHT,
        /** Same semantics as STRAIGHT (element at the point of the text). */
        EQUAL
    }

    private final OcrDriver ocr;

    public ScreenNavigator(OcrDriver ocr) {
        this.ocr = ocr;
    }

    // ===== 1. find text on screen =========================================

    /**
     * OCR the window screenshot and return the first word exactly equal to
     * {@code text}, routed to a {@link WinElement} at the found point.
     */
    public WinElement findText(WinWindow window, String text) throws IOException {
        File shot = window.screenshot(Path.of("screenshots"), "nav_find.png");
        List<OcrDriver.OcrWord> words = ocr.findByText(shot, text);
        if (words.isEmpty()) {
            return null;   // align with ScreenDriver: not-found -> null, not an exception
        }
        OcrDriver.OcrWord w = words.get(0);
        return new WinElement(window, w.box, ocr);
    }

    /**
     * Like {@link #findText(WinWindow, String)} but allows up to {@code maxEdit}
     * OCR errors per word and requires confidence >= {@code minConfidence}.
     * Returns the element, or null.
     */
    public WinElement findText(WinWindow window, String text, int maxEdit, float minConfidence) throws IOException {
        File shot = window.screenshot(Path.of("screenshots"), "nav_find.png");
        List<OcrDriver.OcrWord> words = ocr.findByText(shot, text, maxEdit, minConfidence);
        if (words.isEmpty()) {
            return null;
        }
        OcrDriver.OcrWord w = words.get(0);
        return new WinElement(window, w.box, ocr);
    }

    /**
     * Fuzzy convenience on a window: allow up to {@code maxEdit} character errors,
     * no confidence gate.  Returns the element, or null.
     */
    public WinElement findTextFuzzy(WinWindow window, String text, int maxEdit) throws IOException {
        return findText(window, text, maxEdit, 0f);
    }

    /**
     * Like {@link #findText(WinWindow, String, int, float)} but keeps re-capturing
     * and searching until the text appears or {@code timeoutMs} elapses.
     */
    public WinElement findText(WinWindow window, String text, int maxEdit, float minConfidence, long timeoutMs) throws Exception {
        return Waiting.waitFor(() -> findText(window, text, maxEdit, minConfidence), timeoutMs);
    }

    /**
     * Like {@link #findText(WinWindow, String)} but keeps re-capturing and searching
     * until the text appears or {@code timeoutMs} elapses.  Returns the element, or
     * null if it never appears.
     */
    public WinElement findText(WinWindow window, String text, long timeoutMs) throws Exception {
        return Waiting.waitFor(() -> findText(window, text), timeoutMs);
    }

    /** All matches for text, as screenshot-coordinate boxes. */
    public List<OcrDriver.OcrWord> findTextAll(WinWindow window, String text) throws IOException {
        File shot = window.screenshot(Path.of("screenshots"), "nav_find_all.png");
        return ocr.findByText(shot, text);
    }

    // ===== 2. find control of a type near text ============================

    /**
     * Find the real HWND control of the given Win32 class relative to the
     * OCR-anchored text.  For {@code LEFT/RIGHT/ABOVE/BELOW} it returns the
     * nearest such control on that side; for {@code STRAIGHT/EQUAL} it returns
     * the control whose bounding box contains the anchor text point.
     * Returns a {@link WinElement}, or null.
     */
    public WinElement findByTypeNear(WinWindow window, String text,
                                     String winClass, Direction direction) throws IOException {
        File shot = window.screenshot(Path.of("screenshots"), "nav_type_near.png");
        OcrDriver.OcrWord anchor = first(ocr.findByText(shot, text));
        if (anchor == null) {
            throw new IllegalStateException("OCR anchor text '" + text + "' not found on " + window);
        }
        WinWindow ctrl = findControlNear(window, anchor.box, winClass, direction);
        return ctrl == null ? null : new WinElement(window, clientBox(ctrl, window.rect()), ocr);
    }

    // ===== 2b. find control near a label WITHOUT naming a class ============

    /**
     * Find the nearest real HWND control near the OCR-anchored label {@code text}.
     * No {@code winClass} is required: every visible child except a plain static
     * label ({@code Static}) is a candidate.  Returns a {@link WinElement}, or
     * null if nothing is on that side of the label.
     *
     * <p>This is the “label + neighbour” locator idea: the label is the anchor
     * (found by OCR text), and we return the closest real control in the chosen
     * {@code direction} (typically {@code RIGHT} for a “Caption + Edit” row).
     */
    public WinElement controlNearLabel(WinWindow window, String text, Direction direction) throws IOException {
        Rectangle anchor = anchorBox(window, text);
        WinWindow ctrl = findControlNearAnchored(window, anchor, ControlClasses::isNotStatic, direction);
        return wrap(window, ctrl);
    }

    /**
     * Like {@link #controlNearLabel(WinWindow, String, Direction)} but keeps
     * re-capturing until a control appears or {@code timeoutMs} elapses.
     */
    public WinElement controlNearLabel(WinWindow window, String text, Direction direction, long timeoutMs) throws Exception {
        return Waiting.waitFor(() -> controlNearLabel(window, text, direction), timeoutMs);
    }

    /**
     * Find the nearest EDITABLE/INPUT HWND control near the label {@code text}:
     * text field, combo box, list, spin, date-time picker, etc.  Class is chosen
     * automatically from {@link ControlClasses} (no {@code winClass} needed).
     * Returns a {@link WinElement}, or null.
     */
    public WinElement inputNearLabel(WinWindow window, String text, Direction direction) throws IOException {
        Rectangle anchor = anchorBox(window, text);
        WinWindow ctrl = findControlNearAnchored(window, anchor, ControlClasses::isInput, direction);
        return wrap(window, ctrl);
    }

    /**
     * Like {@link #inputNearLabel(WinWindow, String, Direction)} but keeps
     * re-capturing until an input control appears or {@code timeoutMs} elapses.
     */
    public WinElement inputNearLabel(WinWindow window, String text, Direction direction, long timeoutMs) throws Exception {
        return Waiting.waitFor(() -> inputNearLabel(window, text, direction), timeoutMs);
    }

    // ===== 2c. raster-only: control near a label by image ==================

    /**
     * Find a rectangular input near the OCR label {@code text} using ONLY the
     * screenshot (no HWND lookup).  This handles custom-drawn controls that have
     * no real window.  The anchor is the label's OCR box; the detector scans the
     * region on the chosen {@code direction} side of it.  Returns a
     * {@link WinElement}, or null.
     */
    public WinElement visualControlNearLabel(WinWindow window, String text, Direction direction) throws IOException {
        Rectangle anchor = anchorBox(window, text);
        return visualNear(window, anchor, direction, new RectangleDetector.Config());
    }

    /**
     * Like {@link #visualControlNearLabel(WinWindow, String, Direction)} but with
     * a custom {@link RectangleDetector.Config}.
     */
    public WinElement visualControlNearLabel(WinWindow window, String text, Direction direction,
                                             RectangleDetector.Config cfg) throws IOException {
        Rectangle anchor = anchorBox(window, text);
        return visualNear(window, anchor, direction, cfg);
    }

    /**
     * Like {@link #visualControlNearLabel(WinWindow, String, Direction)} with a
     * custom detector config, and keeps re-capturing until the box appears or
     * {@code timeoutMs} elapses.
     */
    public WinElement visualControlNearLabel(WinWindow window, String text, Direction direction,
                                             RectangleDetector.Config cfg, long timeoutMs) throws Exception {
        return Waiting.waitFor(() -> visualControlNearLabel(window, text, direction, cfg), timeoutMs);
    }

    /**
     * Like {@link #visualControlNearLabel(WinWindow, String, Direction)} but the
     * label anchor is a reference image (template) instead of OCR text.
     */
    public WinElement visualControlNearLabelByImage(WinWindow window, Path labelPng,
                                                    Direction direction, float minScore) throws IOException {
        TemplateMatcher matcher = TemplateMatcher.load(labelPng);
        File shot = window.screenshot(Path.of("screenshots"), "nav_label_image.png");
        List<TemplateMatcher.Match> found = matcher.matchIn(ImageIO.read(shot), null, minScore);
        if (found.isEmpty()) {
            return null;
        }
        TemplateMatcher.Match m = found.get(0);
        return visualNear(window, new Rectangle(m.x, m.y, m.width, m.height), direction,
                new RectangleDetector.Config());
    }

    /**
     * Like {@link #visualControlNearLabelByImage(WinWindow, Path, Direction, float)}
     * but keeps re-capturing until the box appears or {@code timeoutMs} elapses.
     */
    public WinElement visualControlNearLabelByImage(WinWindow window, Path labelPng,
                                                    Direction direction, float minScore,
                                                    long timeoutMs) throws Exception {
        return Waiting.waitFor(() -> visualControlNearLabelByImage(window, labelPng, direction, minScore),
                timeoutMs);
    }

    /** Run {@link RectangleDetector} on the direction-side region of the anchor box. */
    private WinElement visualNear(WinWindow window, Rectangle anchor, Direction direction,
                                  RectangleDetector.Config cfg) throws IOException {
        File shot = window.screenshot(Path.of("screenshots"), "nav_visual.png");
        BufferedImage img = ImageIO.read(shot);

        // Restrict the search to the area on the chosen side of the label.
        Rectangle region = sideRegion(img.getWidth(), img.getHeight(), anchor, direction);
        List<RectangleDetector.Box> boxes = new RectangleDetector(img, cfg).detect(region);
        if (boxes.isEmpty()) {
            return null;
        }
        // Pick the candidate closest to the anchor on that side (the detector
        // already returns best-scoring; prefer the nearest to the label edge).
        RectangleDetector.Box best = nearestBox(anchor, boxes, direction);
        return best == null ? null : new WinElement(window, best.toRect(), ocr);
    }

    private static Rectangle sideRegion(int imgW, int imgH, Rectangle anchor, Direction dir) {
        int x = 0, y = 0, rw = imgW, rh = imgH;
        switch (dir) {
            case RIGHT:
                x = anchor.x + anchor.width;
                rw = imgW - x;
                break;
            case LEFT:
                rw = anchor.x;
                break;
            case BELOW:
                y = anchor.y + anchor.height;
                rh = imgH - y;
                break;
            case ABOVE:
                rh = anchor.y;
                break;
            default:
                // STRAIGHT/EQUAL: search the band overlapping the label row.
                x = Math.max(0, anchor.x - 80);
                rw = Math.min(imgW - x, anchor.width + 160);
                y = Math.max(0, anchor.y - 6);
                rh = Math.min(imgH - y, anchor.height + 12);
                break;
        }
        if (x < 0) x = 0;
        if (y < 0) y = 0;
        if (rw < 1) rw = 1;
        if (rh < 1) rh = 1;
        if (x + rw > imgW) rw = imgW - x;
        if (y + rh > imgH) rh = imgH - y;
        return new Rectangle(x, y, rw, rh);
    }

    /** Choose the detector box nearest to the anchor edge in the given direction. */
    private static RectangleDetector.Box nearestBox(Rectangle anchor, List<RectangleDetector.Box> boxes, Direction dir) {
        RectangleDetector.Box best = null;
        int bestD = Integer.MAX_VALUE;
        for (RectangleDetector.Box b : boxes) {
            int d = gap(anchor, b.toRect(), dir);
            if (d < 0) {
                continue; // not on that side (defensive)
            }
            if (d < bestD) {
                bestD = d;
                best = b;
            }
        }
        return best;
    }

    private static int gap(Rectangle anchor, Rectangle b, Direction dir) {
        switch (dir) {
            case RIGHT:
                return b.x - (anchor.x + anchor.width);
            case LEFT:
                return anchor.x - (b.x + b.width);
            case BELOW:
                return b.y - (anchor.y + anchor.height);
            case ABOVE:
                return anchor.y - (b.y + b.height);
            default:
                int cx = Math.abs((b.x + b.width / 2) - (anchor.x + anchor.width / 2));
                int cy = Math.abs((b.y + b.height / 2) - (anchor.y + anchor.height / 2));
                return cx + cy;
        }
    }

    /**
     * Return a {@link WinElement} directly from an anchor box (in window-client
     * pixels).  Useful to wrap an already-known region.
     */
    public WinElement element(WinWindow window, Rectangle box) {
        return new WinElement(window, box, ocr);
    }

    /**
     * Pick the real control of class {@code winClass} from {@code anchor}
     * (window-client px).  For LEFT/RIGHT/ABOVE/BELOW choose the nearest by edge
     * gap; for STRAIGHT/EQUAL choose the control containing the anchor point.
     */
    public WinWindow findControlNear(WinWindow window, Rectangle anchor,
                                     String winClass, Direction direction) {
        int[] top = window.rect();
        WinWindow bestWin = null;
        int bestDistance = Integer.MAX_VALUE;

        // STRAIGHT/EQUAL: return the element whose box contains the anchor point.
        if (direction == Direction.STRAIGHT || direction == Direction.EQUAL) {
            int cx = anchor.x + anchor.width / 2;
            int cy = anchor.y + anchor.height / 2;
            List<WinWindow> cands = childrenOfClass(window, winClass);
            List<Rectangle> boxes = new ArrayList<>();
            for (WinWindow c : cands) {
                boxes.add(clientBox(c, top));
            }
            int idx = selectAtPoint(boxes, cx, cy);
            return idx < 0 ? null : cands.get(idx);
        }

        for (WinWindow child : window.children()) {
            if (!child.className().equalsIgnoreCase(winClass)) {
                continue;
            }
            Rectangle b = clientBox(child, top);
            int dist = distance(anchor, b, direction);
            if (dist < 0) {
                continue; // not on that side
            }
            if (dist < bestDistance) {
                bestDistance = dist;
                bestWin = child;
            }
        }
        return bestWin;
    }

    private static List<WinWindow> childrenOfClass(WinWindow window, String winClass) {
        List<WinWindow> out = new ArrayList<>();
        for (WinWindow child : window.children()) {
            if (child.className().equalsIgnoreCase(winClass)) {
                out.add(child);
            }
        }
        return out;
    }

    /**
     * Pick the box that contains the point {@code (cx,cy)}; if none contains it,
     * fall back to the nearest box centre; {@code -1} if {@code boxes} is empty.
     * This is the pure decision rule behind {@code STRAIGHT}/{@code EQUAL}.
     */
    public static int selectAtPoint(List<Rectangle> boxes, int cx, int cy) {
        int bestIdx = -1;
        double bestD = Double.MAX_VALUE;
        for (int i = 0; i < boxes.size(); i++) {
            Rectangle b = boxes.get(i);
            if (b.contains(cx, cy)) {
                return i;
            }
            double dx = b.getCenterX() - cx;
            double dy = b.getCenterY() - cy;
            double d = Math.sqrt(dx * dx + dy * dy);
            if (d < bestD) {
                bestD = d;
                bestIdx = i;
            }
        }
        return bestIdx;
    }

    // ===== near-label internals ===========================================

    /** OCR the window and return the bounding box of the FIRST word equal to text. */
    private Rectangle anchorBox(WinWindow window, String text) throws IOException {
        File shot = window.screenshot(Path.of("screenshots"), "nav_label.png");
        OcrDriver.OcrWord anchor = first(ocr.findByText(shot, text));
        if (anchor == null) {
            throw new IllegalStateException("OCR anchor text '" + text + "' not found on " + window);
        }
        return anchor.box;
    }

    /**
     * Pick the nearest child control matching {@code matcher} relative to the
     * {@code anchor} box (window-client px).  Same rules as
     * {@link #findControlNear(WinWindow, Rectangle, String, Direction)} but the
     * class filter is a predicate, so the caller can omit it (all controls) or
     * restrict to input-like controls.
     */
    private WinWindow findControlNearAnchored(WinWindow window, Rectangle anchor,
                                              Predicate<WinWindow> matcher, Direction direction) {
        int[] top = window.rect();
        // STRAIGHT/EQUAL: return the control whose box contains the anchor point.
        if (direction == Direction.STRAIGHT || direction == Direction.EQUAL) {
            int cx = anchor.x + anchor.width / 2;
            int cy = anchor.y + anchor.height / 2;
            List<WinWindow> cands = new ArrayList<>();
            List<Rectangle> boxes = new ArrayList<>();
            for (WinWindow child : window.children()) {
                if (matcher.test(child)) {
                    cands.add(child);
                    boxes.add(clientBox(child, top));
                }
            }
            int idx = selectAtPoint(boxes, cx, cy);
            return idx < 0 ? null : cands.get(idx);
        }

        WinWindow bestWin = null;
        int bestDistance = Integer.MAX_VALUE;
        for (WinWindow child : window.children()) {
            if (!matcher.test(child)) {
                continue;
            }
            Rectangle b = clientBox(child, top);
            int dist = distance(anchor, b, direction);
            if (dist < 0) {
                continue; // not on that side
            }
            if (dist < bestDistance) {
                bestDistance = dist;
                bestWin = child;
            }
        }
        return bestWin;
    }

    /** Wrap a real control into a {@link WinElement} in window-client coordinates. */
    private WinElement wrap(WinWindow window, WinWindow ctrl) {
        return ctrl == null ? null : new WinElement(window, clientBox(ctrl, window.rect()), ocr);
    }

    // ===== 3. find by image ===============================================

    /**
     * Find a reference image (a text-less control) in the screenshot.  The
     * template is loaded from a path; you can pass a search {@code region}
     * (relative to the window) to scope the scan, and a {@code minScore}
     * (default 0.7).  Returns a {@link WinElement} at the best match, or null.
     */
    public WinElement findByImage(WinWindow window, Path templatePath,
                                  Rectangle region, float minScore) throws IOException {
        TemplateMatcher matcher = TemplateMatcher.load(templatePath);
        File shot = window.screenshot(Path.of("screenshots"), "nav_image.png");
        BufferedImage img = ImageIO.read(shot);
        List<TemplateMatcher.Match> found = matcher.matchIn(img, region, minScore);
        if (found.isEmpty()) {
            return null;
        }
        TemplateMatcher.Match m = found.get(0);
        return new WinElement(window, new Rectangle(m.x, m.y, m.width, m.height), ocr);
    }

    /**
     * Like {@link #findByImage(WinWindow, Path, Rectangle, float)} but searches the
     * WHOLE window screenshot (no region given) — the entire available screen area
     * of the window.
     */
    public WinElement findByImage(WinWindow window, Path templatePath, float minScore) throws IOException {
        return findByImage(window, templatePath, null, minScore);
    }

    /**
     * Like {@link #findByImage(WinWindow, Path, float)} but keeps re-capturing and
     * searching until the image appears or {@code timeoutMs} elapses.  Returns the
     * element, or null if it never appears.
     */
    public WinElement findByImage(WinWindow window, Path templatePath, float minScore, long timeoutMs) throws Exception {
        return Waiting.waitFor(() -> findByImage(window, templatePath, minScore), timeoutMs);
    }

    // ===== 3b. find by image on the WHOLE SCREEN (no WinWindow needed) =====

    /**
     * Find a reference image on the WHOLE desktop screenshot, WITHOUT any
     * {@code WinWindow}.  The returned {@link WinElement} is in SCREEN coordinates
     * ({@link WinElement#elementAt}), so {@link WinElement#click()} works directly.
     * Returns the best match at or above {@code minScore}, or null.
     */
    public WinElement findByImage(Path templatePath, float minScore) throws IOException {
        TemplateMatcher matcher = TemplateMatcher.load(templatePath);
        BufferedImage img = ImageIO.read(Screenshot.captureScreen(Path.of("screenshots"), "nav_image_screen.png"));
        List<TemplateMatcher.Match> found = matcher.matchIn(img, null, minScore);
        if (found.isEmpty()) {
            return null;
        }
        TemplateMatcher.Match m = found.get(0);
        return WinElement.elementAt(new Rectangle(m.x, m.y, m.width, m.height), ocr);
    }

    /**
     * Like {@link #findByImage(Path, float)} but keeps re-capturing and searching
     * until the image appears on the whole screen or {@code timeoutMs} elapses.
     * Returns the element, or null if it never appears.
     */
    public WinElement findByImage(Path templatePath, float minScore, long timeoutMs) throws Exception {
        return Waiting.waitFor(() -> findByImage(templatePath, minScore), timeoutMs);
    }

    /**
     * Like {@link #findByImage(Path, float)} but only scans a screen {@code region}
     * (in screen pixels).  Returns the best match, or null.
     */
    public WinElement findByImage(Path templatePath, Rectangle region, float minScore) throws IOException {
        TemplateMatcher matcher = TemplateMatcher.load(templatePath);
        BufferedImage img = ImageIO.read(Screenshot.captureScreen(Path.of("screenshots"), "nav_image_screen.png"));
        List<TemplateMatcher.Match> found = matcher.matchIn(img, region, minScore);
        if (found.isEmpty()) {
            return null;
        }
        TemplateMatcher.Match m = found.get(0);
        return WinElement.elementAt(new Rectangle(m.x, m.y, m.width, m.height), ocr);
    }

    /**
     * Like {@link #findByImage(Path, Rectangle, float)} but keeps re-capturing and
     * searching until the image appears in the region or {@code timeoutMs} elapses.
     */
    public WinElement findByImage(Path templatePath, Rectangle region, float minScore, long timeoutMs) throws Exception {
        return Waiting.waitFor(() -> findByImage(templatePath, region, minScore), timeoutMs);
    }

    // ===== internals ======================================================

    private static OcrDriver.OcrWord first(List<OcrDriver.OcrWord> list) {
        return list.isEmpty() ? null : list.get(0);
    }

    private static Rectangle clientBox(WinWindow child, int[] topOrigin) {
        int[] r = child.rect(); // screen coords
        return new Rectangle(r[0] - topOrigin[0], r[1] - topOrigin[1],
                r[2] - r[0], r[3] - r[1]);
    }

    /**
     * Signed gap from {@code anchor} to {@code b} along {@code direction}.
     * Negative means the candidate is not in that direction (skip it).
     */
    public static int distance(Rectangle anchor, Rectangle b, Direction dir) {
        switch (dir) {
            case LEFT:
                if (b.x + b.width <= anchor.x) {
                    return anchor.x - (b.x + b.width);
                }
                return -1;
            case RIGHT:
                if (b.x >= anchor.x + anchor.width) {
                    return b.x - (anchor.x + anchor.width);
                }
                return -1;
            case ABOVE:
                if (b.y + b.height <= anchor.y) {
                    return anchor.y - (b.y + b.height);
                }
                return -1;
            case BELOW:
                if (b.y >= anchor.y + anchor.height) {
                    return b.y - (anchor.y + anchor.height);
                }
                return -1;
            default:
                return -1;
        }
    }
}