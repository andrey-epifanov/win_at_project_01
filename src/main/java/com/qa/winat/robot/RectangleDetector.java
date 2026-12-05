package com.qa.winat.robot;

import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Screenshot-only rectangle detector — the raster half of the “find an input
 * control near a label” idea.
 *
 * <p>It works on ANY visible rectangular outline, including controls that are
 * custom-drawn and therefore have NO real HWND (so {@code findControlNear} can
 * not find them).  The classic use case: a “Caption + Edit” row where the
 * caption is found by OCR and the input box is a drawn rectangle beside it.
 *
 * <p><b>Algorithm</b> (pure Java, no OpenCV / no native dependency — mirroring
 * the project's deliberate choice in {@link TemplateMatcher}):
 * <ol>
 *   <li>edge magnitude (Sobel) on a grayscale luma raster;</li>
 *   <li>extract long horizontal and vertical runs of strong edge pixels;</li>
 *   <li>form candidate rectangles from a top+bottom horizontal pair that are
 *       closed by a left+right vertical pair;</li>
 *   <li>score each candidate: uniform interior, contrasting border, sane
 *       aspect/size (an input box, not the whole window);</li>
 *   <li>return candidates sorted best-first.</li>
 * </ol>
 *
 * <p>Sampling and thresholds are configurable via {@link Config}; defaults are
 * chosen for a typical dialog at ~100% DPI.
 */
public final class RectangleDetector {

    /** Tunable thresholds for the detector. */
    public static final class Config {
        int minRun;        // shortest edge run (px) to be considered a segment
        int minWidth;      // minimum box width (px)
        int minHeight;     // minimum box height (px)
        int maxWidth;      // maximum box width (px)
        int maxHeight;     // maximum box height (px)
        float minScore;    // minimum overall box score
        float minUniform;  // interior uniformity weight
        float minContrast; // border contrast weight

        public Config() {
            // Defaults tuned for a dialog at ~100% DPI.
            this.minRun = 12;
            this.minWidth = 20;
            this.minHeight = 12;
            this.maxWidth = 1600;
            this.maxHeight = 400;
            this.minScore = 0.35f;
            this.minUniform = 0.55f;
            this.minContrast = 0.15f;
        }

        public Config minRun(int v) { this.minRun = v; return this; }
        public Config minWidth(int v) { this.minWidth = v; return this; }
        public Config minHeight(int v) { this.minHeight = v; return this; }
        public Config maxWidth(int v) { this.maxWidth = v; return this; }
        public Config maxHeight(int v) { this.maxHeight = v; return this; }
        public Config minScore(float v) { this.minScore = v; return this; }
        public Config minUniform(float v) { this.minUniform = v; return this; }
        public Config minContrast(float v) { this.minContrast = v; return this; }
    }

    /** One detected rectangular candidate. */
    public static final class Box {
        public final int x;
        public final int y;
        public final int width;
        public final int height;
        public final float score;

        Box(int x, int y, int width, int height, float score) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.score = score;
        }

        public Rectangle toRect() { return new Rectangle(x, y, width, height); }

        public int centerX() { return x + width / 2; }

        public int centerY() { return y + height / 2; }

        @Override
        public String toString() {
            return "Box[" + x + "," + y + " " + width + "x" + height + " score=" + score + "]";
        }
    }

    private final int w;
    private final int h;
    private final int[] lum;       // luma raster
    private final Config cfg;

    public RectangleDetector(BufferedImage image) {
        this(image, new Config());
    }

    public RectangleDetector(BufferedImage image, Config cfg) {
        this.w = image.getWidth();
        this.h = image.getHeight();
        this.lum = luma(image);
        this.cfg = cfg;
    }

    public static RectangleDetector of(BufferedImage image) {
        return new RectangleDetector(image);
    }

    /** Detect boxes over the whole image, best-first. */
    public List<Box> detect() {
        return detect(new Rectangle(0, 0, w, h));
    }

    /**
     * Detect boxes whose CENTER falls inside {@code region} (region in image
     * pixels).  Results are sorted best-first.
     */
    public List<Box> detect(Rectangle region) {
        List<Edge> horSeg = horizontalSegments();
        List<Edge> verSeg = verticalSegments();
        List<Box> raw = new ArrayList<>();

        for (Edge top : horSeg) {
            for (Edge bottom : horSeg) {
                if (bottom.y <= top.y) {
                    continue;
                }
                int boxH = bottom.y - top.y;
                if (boxH < cfg.minHeight || boxH > cfg.maxHeight) {
                    continue;
                }
                int xL = Math.max(top.x1, bottom.x1);
                int xR = Math.min(top.x2, bottom.x2);
                int boxW = xR - xL;
                if (boxW < cfg.minWidth || boxW > cfg.maxWidth) {
                    continue;
                }
                // The left/right boundaries must have vertical edges covering [top.y, bottom.y].
                if (!hasVerticalAt(xL, top.y, bottom.y)
                        || !hasVerticalAt(xR, top.y, bottom.y)) {
                    continue;
                }
                Box box = new Box(xL, top.y, boxW, boxH, score(xL, top.y, boxW, boxH));
                if (box.score >= cfg.minScore && inside(box, region)) {
                    raw.add(box);
                }
            }
        }
        return nms(raw);
    }

    /** The best (highest-scoring) box whose center is in {@code region}, or null. */
    public Box best(int x, int y, int width, int height) {
        List<Box> all = detect(new Rectangle(x, y, width, height));
        return all.isEmpty() ? null : all.get(0);
    }

    // ===== edge extraction ===============================================

    private static final class Edge {
        final int x1, x2;  // for horizontal: [x1,x2); for vertical: [y1,y2)
        final int y;       // for horizontal: y; for vertical: x

        Edge(int y, int x1, int x2) {
            this.y = y;
            this.x1 = x1;
            this.x2 = x2;
        }
    }

    /** Strong edge mask + gradient-derived edge orientation (true = horizontal-ish). */
    private boolean[] edgeMask() {
        boolean[] mask = new boolean[w * h];
        int[] gx = new int[w * h];
        int[] gy = new int[w * h];
        for (int y = 1; y < h - 1; y++) {
            for (int x = 1; x < w - 1; x++) {
                int i = y * w + x;
                gx[i] = -lum[i - w - 1] - 2 * lum[i - 1] - lum[i + w - 1]
                        + lum[i - w + 1] + 2 * lum[i + 1] + lum[i + w + 1];
                gy[i] = -lum[i - w - 1] - 2 * lum[i - w] - lum[i - w + 1]
                        + lum[i + w - 1] + 2 * lum[i + w] + lum[i + w + 1];
            }
        }
        // Adaptive threshold: a fraction of the max magnitude.
        int maxMag = 0;
        for (int i = 0; i < w * h; i++) {
            int mag = Math.abs(gx[i]) + Math.abs(gy[i]);
            if (mag > maxMag) {
                maxMag = mag;
            }
        }
        int thr = Math.max(40, (int) (maxMag * 0.18));
        for (int i = 0; i < w * h; i++) {
            int mag = Math.abs(gx[i]) + Math.abs(gy[i]);
            mask[i] = mag >= thr;
        }
        return mask;
    }

    /** Long horizontal runs of strong-edge pixels (top/bottom borders). */
    private List<Edge> horizontalSegments() {
        boolean[] mask = edgeMask();
        List<Edge> out = new ArrayList<>();
        for (int y = 0; y < h; y++) {
            int run = 0;
            for (int x = 0; x <= w; x++) {
                boolean on = x < w && mask[y * w + x];
                if (on) {
                    run++;
                } else {
                    if (run >= cfg.minRun) {
                        out.add(new Edge(y, x - run, x));
                    }
                    run = 0;
                }
            }
        }
        return out;
    }

    /** Long vertical runs of strong-edge pixels (left/right borders). */
    private List<Edge> verticalSegments() {
        boolean[] mask = edgeMask();
        List<Edge> out = new ArrayList<>();
        for (int x = 0; x < w; x++) {
            int run = 0;
            for (int y = 0; y <= h; y++) {
                boolean on = y < h && mask[y * w + x];
                if (on) {
                    run++;
                } else {
                    if (run >= cfg.minRun) {
                        out.add(new Edge(x, y - run, y));
                    }
                    run = 0;
                }
            }
        }
        return out;
    }

    /** True if a vertical edge run at column x covers most of [y1,y2]. */
    private boolean hasVerticalAt(int x, int y1, int y2) {
        boolean[] mask = edgeMaskCached();
        int len = y2 - y1;
        if (len <= 0) {
            return false;
        }
        // Scan a small horizontal window around x to tolerate 1px jitter.
        for (int col = Math.max(0, x - 2); col <= Math.min(w - 1, x + 2); col++) {
            // Longest contiguous edge run that overlaps [y1,y2].
            int run = 0, best = 0;
            for (int y = Math.max(0, y1 - 2); y <= Math.min(h - 1, y2 + 2); y++) {
                if (mask[y * w + col]) {
                    run++;
                    best = Math.max(best, run);
                } else {
                    run = 0;
                }
            }
            if (best >= (int) (len * 0.6)) {
                return true;
            }
        }
        return false;
    }

    private boolean[] cachedMask;

    private boolean[] edgeMaskCached() {
        if (cachedMask == null) {
            cachedMask = edgeMask();
        }
        return cachedMask;
    }

    // ===== scoring =======================================================

    /** Overall score: border contrast + interior uniformity + size plausibility. */
    private float score(int x, int y, int bw, int bh) {
        float border = borderContrast(x, y, bw, bh);
        float uniform = interiorUniform(x, y, bw, bh);
        if (uniform < cfg.minUniform || border < cfg.minContrast) {
            return 0f;
        }
        float size = sizeScore(bw, bh);
        return border * 0.45f + uniform * 0.35f + size * 0.20f;
    }

    /** Mean absolute luma difference between the border ring and the interior. */
    private float borderContrast(int x, int y, int bw, int bh) {
        int border = 0, count = 0;
        for (int i = 0; i < bw; i++) {
            border += lum[(y) * w + x + i];
            border += lum[(y + bh - 1) * w + x + i];
            count += 2;
        }
        for (int j = 0; j < bh; j++) {
            border += lum[(y + j) * w + x];
            border += lum[(y + j) * w + x + bw - 1];
            count += 2;
        }
        if (count == 0) {
            return 0f;
        }
        float borderMean = border / (float) count;

        // Sample interior center strip.
        int ix1 = x + Math.max(1, bw / 5);
        int iy1 = y + Math.max(1, bh / 5);
        int ix2 = x + bw - Math.max(1, bw / 5);
        int iy2 = y + bh - Math.max(1, bh / 5);
        int interior = 0, icount = 0;
        for (int j = iy1; j < iy2; j++) {
            for (int i = ix1; i < ix2; i++) {
                interior += lum[j * w + i];
                icount++;
            }
        }
        if (icount == 0) {
            return 0f;
        }
        float interiorMean = interior / (float) icount;
        float diff = Math.abs(borderMean - interiorMean) / 255f;
        return Math.min(1f, diff * 2f);
    }

    /** Low interior variance => a flat field (an empty input box), high score. */
    private float interiorUniform(int x, int y, int bw, int bh) {
        int ix1 = x + Math.max(1, bw / 5);
        int iy1 = y + Math.max(1, bh / 5);
        int ix2 = x + bw - Math.max(1, bw / 5);
        int iy2 = y + bh - Math.max(1, bh / 5);
        if (ix2 <= ix1 || iy2 <= iy1) {
            return 0f;
        }
        double mean = 0;
        int n = 0;
        for (int j = iy1; j < iy2; j++) {
            for (int i = ix1; i < ix2; i++) {
                mean += lum[j * w + i];
                n++;
            }
        }
        mean /= n;
        double var = 0;
        for (int j = iy1; j < iy2; j++) {
            for (int i = ix1; i < ix2; i++) {
                double d = lum[j * w + i] - mean;
                var += d * d;
            }
        }
        var /= n;
        // 255*255 = 65025 max variance; uniform (~0) -> 1.0.
        return (float) Math.max(0, 1 - Math.sqrt(var) / 64.0);
    }

    /** Prefer box sizes typical of an input field over the whole window. */
    private float sizeScore(int bw, int bh) {
        float aspect = (float) bw / Math.max(1, bh);
        // Input fields are usually wider than tall (aspect 1.5..12).
        float aspectOk = aspect >= 1.2f && aspect <= 20f ? 1f : 0.4f;
        float notTooWide = bw <= cfg.maxWidth ? 1f : 0f;
        return aspectOk * notTooWide;
    }

    private static boolean inside(Box b, Rectangle r) {
        int cx = b.centerX();
        int cy = b.centerY();
        return cx >= r.x && cx < r.x + r.width && cy >= r.y && cy < r.y + r.height;
    }

    private static List<Box> nms(List<Box> raw) {
        raw.sort((a, b) -> Float.compare(b.score, a.score));
        List<Box> keep = new ArrayList<>();
        for (Box c : raw) {
            boolean overlap = false;
            for (Box k : keep) {
                if (intersect(c, k)) {
                    overlap = true;
                    break;
                }
            }
            if (!overlap) {
                keep.add(c);
            }
        }
        return keep;
    }

    private static boolean intersect(Box a, Box b) {
        int a2x = a.x + a.width, a2y = a.y + a.height;
        int b2x = b.x + b.width, b2y = b.y + b.height;
        return a.x < b2x && b.x < a2x && a.y < b2y && b.y < a2y;
    }

    private static int[] luma(BufferedImage img) {
        int w = img.getWidth(), h = img.getHeight();
        int[] rgb = new int[w * h];
        img.getRGB(0, 0, w, h, rgb, 0, w);
        int[] out = new int[w * h];
        for (int i = 0; i < out.length; i++) {
            out[i] = (int) luma(rgb[i]);
        }
        return out;
    }

    private static int luma(int argb) {
        int r = (argb >> 16) & 0xFF;
        int g = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;
        return (int) (0.299 * r + 0.587 * g + 0.114 * b);
    }
}
