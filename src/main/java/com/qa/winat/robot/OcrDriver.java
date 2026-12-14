package com.qa.winat.robot;

import lombok.extern.slf4j.Slf4j;
import net.sourceforge.tess4j.ITesseract;
import net.sourceforge.tess4j.Tesseract;
import net.sourceforge.tess4j.TesseractException;

import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

import javax.imageio.ImageIO;

/**
 * Screenshot-driven OCR navigation (a "visual locator" for the app).
 *
 * <p>The DiasoftClient app is UIA-opaque: its menu, toolbar and grid rows are
 * custom-drawn and are NOT separate HWNDs, so the only reliable way to locate an
 * element by its visible text is to screenshot the window and run OCR on it.
 * This helper captures a window to a PNG, upscales it, runs Tesseract (rus+eng)
 * via Tess4J and returns the recognised words with their bounding boxes, so a
 * test can click the right coordinates.
 *
 * <p>ENGINE: we render the image preprocessed (5x-scale to a TYPE_INT_RGB
 * bitmap, then saved as a temp PNG) and call {@code createDocuments} with the
 * TSV renderer.  We deliberately do NOT use {@code getWords}/{@code getRecognizedWords}
 * (the ResultIterator at WORD level crashes in the bundled Tesseract native on
 * tscrolled-screen snapshots).  The TSV file contains one line per recognised
 * word with left/top/width/height/confidence/text, which we parse ourselves.
 *
 * <p>MATCHING: exact text equality (case-insensitive).  A word is reported as a
 * match only when its recognised text EQUALS the needle, so searching
 * {@code nrb_Pasp1trp} will NOT match the row {@code nrb_Pasp1trpXX}.
 */
@Slf4j
public final class OcrDriver {

    private static final double UPSCALE = 2.0d;          // window crops
    private static final double UPSCALE_SCREEN = 3.0d;   // whole-desktop capture
    private static final int PSM_BLOCK = 6;              // assume a single block of text
    private static final int PSM_SPARSE = 11;            // sparse text scattered on screen
    private static final int MIN_WORD_HEIGHT = 4;        // ignore <4px(h) slivers: dashes/lines, not text

    private final ITesseract tesseract;

    public OcrDriver() {
        tesseract = new Tesseract();
        tesseract.setDatapath(resolveTessdata().toString());
        tesseract.setLanguage("rus+eng");
        tesseract.setPageSegMode(PSM_BLOCK);
    }

    /**
     * Locate the {@code tessdata} directory packaged as a classpath resource and
     * copy it into a temp folder (so Tesseract's native can read it from a plain
     * filesystem path).  This works whether the library is used from a jar or
     * from a {@code target/classes} directory, independent of the working dir.
     */
    private static Path resolveTessdata() {
        // 1. If a filesystem folder is explicitly preferred (dev/IDE), use it.
        // 2. Otherwise copy the classpath resource into a temp dir once.
        URL url = OcrDriver.class.getClassLoader().getResource("tessdata");
        if (url == null) {
            throw new IllegalStateException("tessdata not found on classpath; "
                    + "make sure src/main/resources/tessdata is packaged");
        }
        try {
            // In an expanded classpath (target/classes) url is a directory.
            if ("file".equals(url.getProtocol())) {
                Path dir = Path.of(url.toURI());
                if (Files.isDirectory(dir)) {
                    return dir;
                }
            }
            // Inside a jar: extract the whole tessdata tree into a temp dir.
            Path tmp = Files.createTempDirectory("ocr_tessdata_");
            copyResourceTree(url, tmp);
            tmp.toFile().deleteOnExit();
            return tmp;
        } catch (IOException | URISyntaxException e) {
            throw new IllegalStateException("Cannot resolve tessdata from classpath", e);
        }
    }

    /** Recursively copy the directory at {@code url} (jar or file) into {@code dest}. */
    private static void copyResourceTree(URL url, Path dest) throws IOException {
        // In the common dependency case the library is consumed as a jar, so
        // the resource URL looks like "jar:file:/...!/tessdata".  Open it as a
        // JarURLConnection and stream out every entry under the tessdata prefix.
        if ("jar".equals(url.getProtocol()) || "zip".equals(url.getProtocol())) {
            java.net.JarURLConnection conn = (java.net.JarURLConnection) url.openConnection();
            try (java.util.jar.JarFile jarFile = conn.getJarFile()) {
                String prefix = conn.getEntryName();
                if (prefix == null || prefix.isEmpty()) {
                    throw new IOException("tessdata resource has no jar entry name: " + url);
                }
                if (!prefix.endsWith("/")) {
                    prefix = prefix + "/";
                }
                java.util.Enumeration<java.util.jar.JarEntry> entries = jarFile.entries();
                while (entries.hasMoreElements()) {
                    java.util.jar.JarEntry e = entries.nextElement();
                    String name = e.getName();
                    if (!name.startsWith(prefix)) {
                        continue;
                    }
                    String rel = name.substring(prefix.length());
                    if (rel.isEmpty()) {
                        continue;
                    }
                    Path target = dest.resolve(rel);
                    if (e.isDirectory()) {
                        Files.createDirectories(target);
                    } else {
                        Files.createDirectories(target.getParent());
                        try (InputStream in = jarFile.getInputStream(e)) {
                            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
                        }
                    }
                }
                return;
            }
        }
        // Expanded classpath (target/classes) or a plain filesystem directory.
        Path srcPath;
        try {
            srcPath = Path.of(url.toURI());
        } catch (URISyntaxException e) {
            throw new IOException("Bad tessdata URL: " + url, e);
        }
        if (Files.isDirectory(srcPath)) {
            try (Stream<Path> walk = Files.walk(srcPath)) {
                for (Path p : (Iterable<Path>) walk::iterator) {
                    Path rel = srcPath.relativize(p);
                    Path target = dest.resolve(rel);
                    if (Files.isDirectory(p)) {
                        Files.createDirectories(target);
                    } else {
                        Files.createDirectories(target.getParent());
                        Files.copy(p, target, StandardCopyOption.REPLACE_EXISTING);
                    }
                }
            }
        } else {
            // A single resource URL: treat as a known file.
            // (rare; tessdata is always a directory)
            Files.createDirectories(dest);
            try (InputStream in = url.openStream()) {
                Files.copy(in, dest.resolve(url.getPath().substring(url.getPath().lastIndexOf('/') + 1)),
                        StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }

    /** One recognised word: its text and position in ORIGINAL screenshot pixels. */
    public static final class OcrWord {
        public final String text;
        public final Rectangle box;   // in original (non-upscaled) screenshot pixels
        public final float confidence;

        OcrWord(String text, Rectangle box, float confidence) {
            this.text = text;
            this.box = box;
            this.confidence = confidence;
        }

        public int centerX() {
            return box.x + box.width / 2;
        }

        public int centerY() {
            return box.y + box.height / 2;
        }

        @Override
        public String toString() {
            return "OcrWord['" + text + "' box=" + box + " conf=" + confidence + "]";
        }
    }

    /**
     * OCR a window screenshot PNG and return all recognised words in ORIGINAL
     * screenshot pixel coordinates.
     */
    public List<OcrWord> readWords(File png) {
        BufferedImage src = load(png);
        return ocrWords(src, PSM_BLOCK, UPSCALE);
    }

    /** OCR an in-memory image and return words in ITS pixel coordinates. */
    public List<OcrWord> readWordsOfImage(BufferedImage src) {
        if (src == null) {
            return new ArrayList<>();
        }
        return ocrWords(src, PSM_BLOCK, UPSCALE);
    }

    /**
     * OCR an in-memory image using a mode tuned for a whole-desktop capture:
     * higher upscale (so small UI text becomes legible) and sparse-text page
     * segmentation (text is scattered over many non-text regions).  Words are
     * returned in the image's OWN pixel coordinates.
     */
    public List<OcrWord> readScreenWords(BufferedImage src) {
        if (src == null) {
            return new ArrayList<>();
        }
        return ocrWords(src, PSM_SPARSE, UPSCALE_SCREEN);
    }

    private List<OcrWord> ocrWords(BufferedImage src, int psm, double upscale) {
        // Tesseract's segmentation is set per call (the underlying native
        // engine is reused but the pageSegMode is applied per document).
        tesseract.setPageSegMode(psm);
        BufferedImage big = preprocess(src, upscale);
        Path tmpPng = null;
        try {
            tmpPng = Files.createTempFile("ocr_input_", ".png");
            ImageIO.write(big, "png", tmpPng.toFile());

            Path outBase = Files.createTempFile("ocr_out_", "");
            Files.deleteIfExists(outBase); // outputbase must not already exist
            tesseract.createDocuments(tmpPng.toAbsolutePath().toString(),
                    outBase.toAbsolutePath().toString(), List.of(ITesseract.RenderedFormat.TSV));
            File tsv = Path.of(outBase.toString() + ".tsv").toFile();
            if (!tsv.exists()) {
                return new ArrayList<>();
            }
            double sx = (double) src.getWidth() / big.getWidth();
            double sy = (double) src.getHeight() / big.getHeight();
            return parseTsv(List.of(Files.readString(tsv.toPath()).split("\r?\n")), sx, sy);
        } catch (IOException | TesseractException e) {
            throw new IllegalStateException("OCR failed", e);
        } finally {
            if (tmpPng != null) {
                try {
                    Files.deleteIfExists(tmpPng);
                } catch (IOException ignore) {
                }
            }
        }
    }

    /**
     * Find every word whose text EQUALS {@code needle} (case-insensitive),
     * mapped to the image's OWN pixel coordinates (for screen-space OCR).
     */
    public List<OcrWord> findByText(BufferedImage img, String needle) {
        List<OcrWord> all = readWordsOfImage(img);
        return filterByText(all, needle);
    }

    /**
     * Find every word whose text EQUALS {@code needle} on a whole-desktop capture,
     * using screen-tuned OCR (higher upscale + sparse-text PSM).  Words are
     * returned in the image's OWN (screen) pixel coordinates.
     */
    public List<OcrWord> findScreenText(BufferedImage img, String needle) {
        List<OcrWord> all = readScreenWords(img);
        return filterByText(all, needle);
    }

    /** Text-equality filter shared by the file and image finders (exact match, no confidence gate). */
    private static List<OcrWord> filterByText(List<OcrWord> all, String needle) {
        return filterByText(all, needle, 0, 0f);
    }

    /**
     * Find words whose text EQUALS {@code needle}, or — when {@code maxEditDistance}
     * ({@code maxEdit}) is {@code > 0} — is within that many single-character edits of
     * {@code needle}.  Only words with {@code confidence >= minConfidence} are
     * considered ({@code minConfidence} is Tesseract's 0..100 percent scale; 0 =
     * no gate).  Best matches come first (nearest edit distance, then highest
     * confidence).  Mapped to the image's OWN pixel coordinates.
     */
    public List<OcrWord> findByText(BufferedImage img, String needle, int maxEdit, float minConfidence) {
        List<OcrWord> all = readWordsOfImage(img);
        return filterByText(all, needle, maxEdit, minConfidence);
    }

    /**
     * Fuzzy convenience: single-word match allowing up to {@code maxEdit}
     * character edits, no confidence gate.
     */
    public List<OcrWord> findByTextFuzzy(BufferedImage img, String needle, int maxEdit) {
        return findByText(img, needle, maxEdit, 0f);
    }

    /**
     * Screen-tuned variant of {@link #findByText(BufferedImage, String, int, float)}:
     * higher upscale + sparse-text PSM, words in the image's OWN (screen) pixels.
     */
    public List<OcrWord> findScreenText(BufferedImage img, String needle, int maxEdit, float minConfidence) {
        List<OcrWord> all = readScreenWords(img);
        return filterByText(all, needle, maxEdit, minConfidence);
    }

    /**
     * File-based variant of {@link #findByText(BufferedImage, String, int, float)},
     * mapped to ORIGINAL screenshot coordinates.
     */
    public List<OcrWord> findByText(File png, String needle, int maxEdit, float minConfidence) {
        List<OcrWord> all = readWords(png);
        return filterByText(all, needle, maxEdit, minConfidence);
    }

    /**
     * General matcher: exact equality OR, when {@code maxEdit > 0}, edit distance
     * {@code <= maxEdit}.  {@code minConfidence} gate is Tesseract percent 0..100.
     * Best matches first for the single-word case.
     */
    private static List<OcrWord> filterByText(List<OcrWord> all, String needle, int maxEdit, float minConfidence) {
        List<OcrWord> out = new ArrayList<>();
        String target = needle.trim();
        if (target.isEmpty()) {
            return out;
        }
        if (target.contains(" ")) {
            String[] want = target.split("\\s+");
            List<Line> lines = groupLines(all);
            for (Line line : lines) {
                int n = line.words.size();
                for (int start = 0; start + want.length <= n; start++) {
                    boolean ok = true;
                    for (int k = 0; k < want.length; k++) {
                        MatchScore sc = scoreWord(line.words.get(start + k), want[k], maxEdit, minConfidence);
                        if (!sc.matched) {
                            ok = false;
                            break;
                        }
                    }
                    if (ok) {
                        List<OcrWord> run = line.words.subList(start, start + want.length);
                        out.add(new OcrWord(target, span(run), run.get(0).confidence));
                    }
                }
            }
        } else {
            List<Scored> scored = new ArrayList<>();
            for (OcrWord w : all) {
                MatchScore sc = scoreWord(w, target, maxEdit, minConfidence);
                if (sc.matched) {
                    scored.add(new Scored(w, sc.distance));
                }
            }
            if (maxEdit > 0) { // best first: nearest edit distance, then highest confidence
                scored.sort((a, b) -> {
                    int c = Integer.compare(a.distance, b.distance);
                    return c != 0 ? c : Float.compare(b.w.confidence, a.w.confidence);
                });
            }
            for (Scored s : scored) {
                out.add(s.w);
            }
        }
        return out;
    }

    /** Match one OCR word to one needle token (fuzzy + confidence). */
    private static MatchScore scoreWord(OcrWord w, String target, int maxEdit, float minConfidence) {
        if (w.confidence < minConfidence) {
            return MatchScore.no();
        }
        if (w.text.equalsIgnoreCase(target)) {
            return new MatchScore(true, 0);
        }
        if (maxEdit > 0) {
            int d = levenshtein(w.text.toLowerCase(), target.toLowerCase());
            if (d <= maxEdit) {
                return new MatchScore(true, d);
            }
        }
        return MatchScore.no();
    }

    /** True when two strings are equal or within {@code maxEdit} single-char edits. */
    public static boolean fuzzyEquals(String a, String b, int maxEdit) {
        if (a == null || b == null) {
            return false;
        }
        if (a.equalsIgnoreCase(b)) {
            return true;
        }
        return maxEdit > 0 && levenshtein(a.toLowerCase(), b.toLowerCase()) <= maxEdit;
    }

    /** Classic Levenshtein edit distance (case-sensitive; pass lowercased strings). */
    public static int levenshtein(String a, String b) {
        int m = a.length(), n = b.length();
        int[] prev = new int[n + 1];
        int[] cur = new int[n + 1];
        for (int j = 0; j <= n; j++) {
            prev[j] = j;
        }
        for (int i = 1; i <= m; i++) {
            cur[0] = i;
            for (int j = 1; j <= n; j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
            }
            int[] tmp = prev;
            prev = cur;
            cur = tmp;
        }
        return prev[n];
    }

    private static final class Scored {
        final OcrWord w;
        final int distance;

        Scored(OcrWord w, int distance) {
            this.w = w;
            this.distance = distance;
        }
    }

    private static final class MatchScore {
        final boolean matched;
        final int distance;

        MatchScore(boolean matched, int distance) {
            this.matched = matched;
            this.distance = distance;
        }

        static MatchScore no() {
            return new MatchScore(false, Integer.MAX_VALUE);
        }
    }

    /**
     * Find every word whose text EQUALS {@code needle} (case-insensitive),
     * mapped to ORIGINAL screenshot coordinates.
     */
    public List<OcrWord> findByText(File png, String needle) {
        List<OcrWord> all = readWords(png);
        return filterByText(all, needle);
    }

    /** A horizontal cluster of OCR words that belong to the same visual line. */
    private static final class Line {
        final List<OcrWord> words = new ArrayList<>();
    }

    /** Bounding box spanning the given words (usually a contiguous phrase run). */
    private static Rectangle span(List<OcrWord> ws) {
        int l = Integer.MAX_VALUE, t = Integer.MAX_VALUE, r = Integer.MIN_VALUE, b = Integer.MIN_VALUE;
        for (OcrWord w : ws) {
            l = Math.min(l, w.box.x);
            t = Math.min(t, w.box.y);
            r = Math.max(r, w.box.x + w.box.width);
            b = Math.max(b, w.box.y + w.box.height);
        }
        return new Rectangle(l, t, r - l, b - t);
    }

    /** Group words into visual lines (same top band, ordered left->right). */
    private static List<Line> groupLines(List<OcrWord> words) {
        List<Line> lines = new ArrayList<>();
        for (OcrWord w : words) {
            Line owner = null;
            for (Line line : lines) {
                int midY = line.words.get(0).centerY();
                if (Math.abs(midY - w.centerY()) < 10) {
                    owner = line;
                    break;
                }
            }
            if (owner == null) {
                owner = new Line();
                lines.add(owner);
            }
            owner.words.add(w);
        }
        for (Line line : lines) {
            line.words.sort((a, b) -> Integer.compare(a.box.x, b.box.x));
        }
        return lines;
    }

    /** True if the screenshot contains a word equal to {@code text} (case-insensitive). */
    public boolean containsText(File png, String text) {
        return !findByText(png, text).isEmpty();
    }

    /** Read the screenshot & converts to an upscaled TYPE_INT_RGB bitmap. */
    private static BufferedImage preprocess(BufferedImage src, double upscale) {
        int w = (int) Math.round(src.getWidth() * upscale);
        int h = (int) Math.round(src.getHeight() * upscale);
        BufferedImage big = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = big.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.drawImage(src, 0, 0, w, h, null);
        g.dispose();
        return big;
    }

    private static BufferedImage load(File png) {
        try {
            return ImageIO.read(png);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read screenshot " + png, e);
        }
    }

    /**
     * Parse a Tesseract TSV.  Only the word lines (level==5) are taken.
     * Returns words in the given scale (sx/sy multiply the big coords back).
     */
    private static List<OcrWord> parseTsv(List<String> lines, double sx, double sy) {
        List<OcrWord> out = new ArrayList<>();
        for (int i = 1; i < lines.size(); i++) { // skip header
            String line = lines.get(i).trim();
            if (line.isEmpty()) {
                continue;
            }
            String[] f = line.split("\t");
            if (f.length < 12) {
                continue;
            }
            // level page block par line word left top width height conf text
            int level = parseInt(f[0], -1);
            if (level != 5) {
                continue;
            }
            String text = f[11];
            if (text == null || text.isBlank()) {
                continue;
            }
            int left = parseInt(f[6], 0);
            int top = parseInt(f[7], 0);
            int width = parseInt(f[8], 0);
            int height = parseInt(f[9], 0);
            float conf = parseFloat(f[10], 0f);
            Rectangle box = new Rectangle(
                    (int) Math.round(left * sx),
                    (int) Math.round(top * sy),
                    (int) Math.round(width * sx),
                    (int) Math.round(height * sy));
            // Thin horizontal slivers (height < MIN_WORD_HEIGHT in ORIGINAL pixels)
            // are decorative separator lines / residual edges, not real text.  Dropping
            // them is essential for multi-word phrase matching, because such a sliver
            // can sit between two real words on the same line and break the contiguous
            // run the matcher looks for (e.g. "Образцы отчетов" is recognised with a
            // spurious 2px-high "Обрезцы" between the two real words).
            if (box.height < MIN_WORD_HEIGHT) {
                continue;
            }
            out.add(new OcrWord(text, box, conf));
        }
        return out;
    }

    private static int parseInt(String s, int def) {
        try {
            return Integer.parseInt(s);
        } catch (Exception e) {
            return def;
        }
    }

    private static float parseFloat(String s, float def) {
        try {
            return Float.parseFloat(s);
        } catch (Exception e) {
            return def;
        }
    }
}