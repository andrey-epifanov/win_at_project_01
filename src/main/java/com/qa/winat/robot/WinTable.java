package com.qa.winat.robot;

import lombok.extern.slf4j.Slf4j;
import com.qa.winat.driver.WinWindow;

import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import javax.imageio.ImageIO;

/**
 * WinTable — адаптер таблицы/грида поверх скриншот-навигации.
 *
 * <p>Структура:
 * <ul>
 *   <li>{@link #address()} — «большой {@link WinElement}», границы и привязка
 *       всей таблицы (в оконных или экранных пикселях);</li>
 *   <li>{@link #columns()} — список имён колонок (слева направо);</li>
 *   <li>{@link #rows()} — список строк; каждая строка = список ячеек
 *       {@link WinElement} (по одной на колонку).</li>
 * </ul>
 *
 * <p>Модель: {@code WinTable} — КОМПОЗИЦИЯ, а не подкласс {@link WinElement},
 * потому что {@code WinElement} замкнут (final) и семантически таблица — это
 * «вид» над списком ячеек. Ячейки строятся в том же координатном пространстве,
 * что и корневой адрес: для оконного — через {@code new WinElement(window, rect, ocr)},
 * для экранного — через {@link WinElement#elementAt}. Это позволяет ячейкам сразу
 * кликать и читать текст, не дублируя маппинг координат.
 *
 * <p><b>Нахождение ячеек (best practice).</b> Native-гриды обычно не являются
 * набором отдельных HWND-ячеек, поэтому их находят геометрически:
 * <ol>
 *   <li><b>По OCR-словам</b> — header-столбцы задают X-границы, а строки
 *       группируются по близости центра по Y (как {@code groupLines}).
 *       Точный вариант — {@link #fromScreenshot} / {@link #fromWords}.</li>
 *   <li><b>По линиям сетки</b> — {@link RectangleDetector} ищет рамки ячеек
 *       по вертикальным/горизонтальным границам. Точный вариант —
 *       {@link #fromGridScreenshot}.</li>
 *   <li><b>По HWND-контролам</b> — если грид состоит из реальных child-окон
 *       (сетка Delphi/Lazarus {@code TDrawGrid} даёт дочерние окна).</li>
 * </ol>
 *
 * <p><b>Именованные ячейки.</b> Для доступа по имени колонки используйте
 * {@link #columnIndex(String)} + {@link #cell(int, int)} или сразу
 * {@link #cellByColumn(int, String)}.
 */
@Slf4j
public final class WinTable {

    private final WinElement address;
    private final List<String> columns;
    private final List<List<WinElement>> rows;

    private WinTable(WinElement address, List<String> columns, List<List<WinElement>> rows) {
        this.address = address;
        this.columns = List.copyOf(columns);
        this.rows = List.copyOf(rows);
    }

    /** Собрать таблицу из готового корневого элемента и ячеек. */
    public static WinTable of(WinElement address, List<String> columns, List<List<WinElement>> rows) {
        return new WinTable(address, columns, rows);
    }

    // ===== адрес/структура ==============================================

    /** Большой элемент, описывающий всю таблицу (её адрес/границы). */
    public WinElement address() {
        return address;
    }

    /** Имена колонок (по порядку слева направо). */
    public List<String> columns() {
        return columns;
    }

    /** Количество колонок. */
    public int columnCount() {
        return columns.size();
    }

    /** Количество строк. */
    public int rowCount() {
        return rows.size();
    }

    /** Строки (каждая — список ячеек {@link WinElement}). */
    public List<List<WinElement>> rows() {
        return rows;
    }

    /** Строка по индексу (список ячеек). */
    public List<WinElement> row(int i) {
        return rows.get(i);
    }

    /** Ячейка (строка, колонка). */
    public WinElement cell(int row, int col) {
        return rows.get(row).get(col);
    }

    /** Индекс колонки по имени (без учёта регистра), или -1. */
    public int columnIndex(String name) {
        for (int c = 0; c < columns.size(); c++) {
            if (columns.get(c).equalsIgnoreCase(name)) {
                return c;
            }
        }
        return -1;
    }

    /** Ячейка (строка, имя колонки). Бросает IllegalStateException, если колонки нет. */
    public WinElement cell(int row, String columnName) {
        int col = columnIndex(columnName);
        if (col < 0) {
            throw new IllegalStateException("Unknown column '" + columnName + "' in " + columns);
        }
        return cell(row, col);
    }

    /** Синоним {@link #cell(int, String)} — ячейка по имени колонки. */
    public WinElement cellByColumn(int row, String columnName) {
        return cell(row, columnName);
    }

    /** Текст ячейки через OCR {@link WinElement#text()}. */
    public String cellText(int row, int col) throws IOException {
        return cell(row, col).text();
    }

    /** Найти индекс строки по точному тексту любой ячейки. */
    public int findRowByText(String text) throws IOException {
        for (int r = 0; r < rows.size(); r++) {
            for (WinElement c : rows.get(r)) {
                if (c.text().equalsIgnoreCase(text)) {
                    return r;
                }
            }
        }
        return -1;
    }

    // ===== построение из скриншота (OCR-слова) ==========================

    /**
     * Построить таблицу, сняв скриншот окна и распознав слова через OCR.
     * {@code region} — область таблицы в клиентских пикселях окна,
     * {@code headerHeight} — высота заголовка (px), задающая границу header/тело.
     */
    public static WinTable fromScreenshot(WinWindow window, OcrDriver ocr,
                                          Rectangle region, int headerHeight) throws IOException {
        File shot = window.screenshot(java.nio.file.Path.of("screenshots"), "win_table.png");
        BufferedImage img = ImageIO.read(shot);
        List<OcrDriver.OcrWord> words = ocr.readWordsOfImage(img);
        return fromWords(window, ocr, new Rectangle(region.x, region.y, region.width, region.height),
                words, headerHeight);
    }

    /**
     * Построить таблицу из готовых OCR-слов (в координатах окна).
     *
     * <p>Алгоритм: header-слова (центр выше {@code region.y + headerHeight})
     * сортируются по X и задают X-границы колонок; остальные слова группируются
     * в строки по близости центра Y; для каждой колонки строится ячейка
     * {@link WinElement} по пересечению Y-полосы строки и X-интервала колонки.
     */
    public static WinTable fromWords(WinWindow window, OcrDriver ocr,
                                     Rectangle region, List<OcrDriver.OcrWord> words,
                                     int headerHeight) {
        WinElement root = new WinElement(window, region, ocr);

        List<OcrDriver.OcrWord> inside = new ArrayList<>();
        for (OcrDriver.OcrWord w : words) {
            if (region.contains(w.box.x, w.box.y)) {
                inside.add(w);
            }
        }
        if (inside.isEmpty()) {
            return new WinTable(root, List.of(), List.of());
        }

        int headerBottom = region.y + headerHeight;

        // Колонки из header-слов: имена и X-границы от соседних header-столбцов.
        List<OcrDriver.OcrWord> header = new ArrayList<>();
        for (OcrDriver.OcrWord w : inside) {
            if (w.centerY() < headerBottom) {
                header.add(w);
            }
        }
        header.sort((a, b) -> Integer.compare(a.box.x, b.box.x));
        List<String> colNames = new ArrayList<>();
        List<int[]> colRanges = new ArrayList<>();
        for (int i = 0; i < header.size(); i++) {
            OcrDriver.OcrWord h = header.get(i);
            colNames.add(h.text);
            int left = h.box.x;
            int right = (i + 1 < header.size()) ? header.get(i + 1).box.x : region.x + region.width;
            colRanges.add(new int[]{left, right});
        }

        // Строки из не-header слов по близости центра Y.
        List<OcrDriver.OcrWord> body = new ArrayList<>();
        for (OcrDriver.OcrWord w : inside) {
            if (w.centerY() >= headerBottom) {
                body.add(w);
            }
        }
        List<List<OcrDriver.OcrWord>> rowBuckets = groupByRow(body);

        List<List<WinElement>> rows = new ArrayList<>();
        for (List<OcrDriver.OcrWord> bucket : rowBuckets) {
            int minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
            for (OcrDriver.OcrWord w : bucket) {
                minY = Math.min(minY, w.box.y);
                maxY = Math.max(maxY, w.box.y + w.box.height);
            }
            int rowTop = minY;
            int rowBottom = maxY;
            List<WinElement> rowCells = new ArrayList<>();
            for (int[] range : colRanges) {
                Rectangle cellBox = new Rectangle(range[0], rowTop, range[1] - range[0], rowBottom - rowTop);
                rowCells.add(new WinElement(window, cellBox, ocr));
            }
            rows.add(rowCells);
        }

        return new WinTable(root, colNames, rows);
    }

    /**
     * Построить таблицу из готовых OCR-слов в ЭКРАННЫХ координатах (без окна).
     * Ячейки строятся в экранном пространстве через {@link WinElement#elementAt}.
     */
    public static WinTable fromScreenWords(OcrDriver ocr,
                                           Rectangle region, List<OcrDriver.OcrWord> words,
                                           int headerHeight) {
        WinElement root = WinElement.elementAt(region, ocr);

        List<OcrDriver.OcrWord> inside = new ArrayList<>();
        for (OcrDriver.OcrWord w : words) {
            if (region.contains(w.box.x, w.box.y)) {
                inside.add(w);
            }
        }
        if (inside.isEmpty()) {
            return new WinTable(root, List.of(), List.of());
        }

        int headerBottom = region.y + headerHeight;
        List<OcrDriver.OcrWord> header = new ArrayList<>();
        for (OcrDriver.OcrWord w : inside) {
            if (w.centerY() < headerBottom) {
                header.add(w);
            }
        }
        header.sort((a, b) -> Integer.compare(a.box.x, b.box.x));
        List<String> colNames = new ArrayList<>();
        List<int[]> colRanges = new ArrayList<>();
        for (int i = 0; i < header.size(); i++) {
            OcrDriver.OcrWord h = header.get(i);
            colNames.add(h.text);
            int left = h.box.x;
            int right = (i + 1 < header.size()) ? header.get(i + 1).box.x : region.x + region.width;
            colRanges.add(new int[]{left, right});
        }

        List<OcrDriver.OcrWord> body = new ArrayList<>();
        for (OcrDriver.OcrWord w : inside) {
            if (w.centerY() >= headerBottom) {
                body.add(w);
            }
        }
        List<List<OcrDriver.OcrWord>> rowBuckets = groupByRow(body);

        List<List<WinElement>> rows = new ArrayList<>();
        for (List<OcrDriver.OcrWord> bucket : rowBuckets) {
            int minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
            for (OcrDriver.OcrWord w : bucket) {
                minY = Math.min(minY, w.box.y);
                maxY = Math.max(maxY, w.box.y + w.box.height);
            }
            int rowTop = minY;
            int rowBottom = maxY;
            List<WinElement> rowCells = new ArrayList<>();
            for (int[] range : colRanges) {
                Rectangle cellBox = new Rectangle(range[0], rowTop, range[1] - range[0], rowBottom - rowTop);
                rowCells.add(WinElement.elementAt(cellBox, ocr));
            }
            rows.add(rowCells);
        }

        return new WinTable(root, colNames, rows);
    }

    /**
     * Построить таблицу из целого экрана через {@link ScreenDriver}.
     * Возвращает таблицу в экранных координатах. Снимок снимается в
     * {@code dir}/{@code fileName} (если {@code dir} не null).
     */
    public static WinTable fromScreen(ScreenDriver screen, Rectangle region, int headerHeight) throws IOException {
        BufferedImage img = ImageIO.read(Screenshot.captureScreen(
                java.nio.file.Path.of("screenshots"), "win_table_screen.png"));
        List<OcrDriver.OcrWord> words = screen.ocr().readWordsOfImage(img);
        return fromScreenWords(screen.ocr(), region, words, headerHeight);
    }

    // ===== построение по линиям сетки (RectangleDetector) ================

    /**
     * Построить таблицу по РАМКАМ ячеек, найденным {@link RectangleDetector}.
     * Подходит для гридов с нарисованными границами ячеек. Использует
     * дефолтный {@link RectangleDetector.Config}.
     */
    public static WinTable fromGridScreenshot(WinWindow window, OcrDriver ocr,
                                              Rectangle region) throws IOException {
        return fromGridScreenshot(window, ocr, region, new RectangleDetector.Config());
    }

    /**
     * Построить таблицу по рамкам ячеек с настраиваемым детектором.
     * Прямоугольники-ячейки группируются в строки по близости Y и сортируются
     * по X; колонки именуются по найденному в ячейке OCR-тексту (или
     * генерируются как {@code colN}).
     */
    public static WinTable fromGridScreenshot(WinWindow window, OcrDriver ocr,
                                              Rectangle region,
                                              RectangleDetector.Config cfg) throws IOException {
        File shot = window.screenshot(java.nio.file.Path.of("screenshots"), "win_table_grid.png");
        BufferedImage img = ImageIO.read(shot);
        WinElement root = new WinElement(window, region, ocr);

        // Все слова в области таблицы — для имён колонок/строк.
        List<OcrDriver.OcrWord> words = ocr.readWordsOfImage(img);
        List<OcrDriver.OcrWord> inside = new ArrayList<>();
        for (OcrDriver.OcrWord w : words) {
            if (region.contains(w.box.x, w.box.y)) {
                inside.add(w);
            }
        }

        RectangleDetector detector = new RectangleDetector(img, cfg);
        List<RectangleDetector.Box> boxes = detector.detect(region);
        if (boxes.isEmpty()) {
            return new WinTable(root, List.of(), List.of());
        }

        // Сортируем ячейки: сначала по Y-строке, потом по X.
        boxes.sort((a, b) -> {
            int byY = Integer.compare(a.y, b.y);
            return byY != 0 ? byY : Integer.compare(a.x, b.x);
        });

        // Группируем в строки по близости Y.
        List<List<RectangleDetector.Box>> rowBuckets = new ArrayList<>();
        for (RectangleDetector.Box box : boxes) {
            List<RectangleDetector.Box> owner = null;
            for (List<RectangleDetector.Box> b : rowBuckets) {
                if (!b.isEmpty() && Math.abs(b.get(0).centerY() - box.centerY()) < 12) {
                    owner = b;
                    break;
                }
            }
            if (owner == null) {
                owner = new ArrayList<>();
                rowBuckets.add(owner);
            }
            owner.add(box);
        }
        // Внутри строки — по X.
        for (List<RectangleDetector.Box> b : rowBuckets) {
            b.sort((a, bb) -> Integer.compare(a.x, bb.x));
        }

        List<String> colNames = buildColumnNames(rowBuckets, inside);
        List<List<WinElement>> rows = new ArrayList<>();
        for (List<RectangleDetector.Box> bucket : rowBuckets) {
            List<WinElement> rowCells = new ArrayList<>();
            for (RectangleDetector.Box box : bucket) {
                rowCells.add(new WinElement(window, box.toRect(), ocr));
            }
            rows.add(rowCells);
        }

        return new WinTable(root, colNames, rows);
    }

    /**
     * Построить имена колонок из детектированных ячеек: берём верхнюю строку
     * и парсим её ячейки через OCR; если текст пуст/не найден — используем
     * автоматическое имя {@code colN}.
     */
    private static List<String> buildColumnNames(List<List<RectangleDetector.Box>> rowBuckets,
                                                 List<OcrDriver.OcrWord> regionWords) {
        // Собираем карту « центр ячейки -> слово, попавшее внутрь ». Это проще,
        // чем вызывать OCR на каждый crop (и ускоряет сборку на большом гриде).
        List<RectangleDetector.Box> firstRow = rowBuckets.isEmpty() ? List.of() : rowBuckets.get(0);
        List<String> names = new ArrayList<>();
        for (int i = 0; i < firstRow.size(); i++) {
            RectangleDetector.Box box = firstRow.get(i);
            String text = regionWords.stream()
                    .filter(w -> box.toRect().contains(w.box.x + w.box.width / 2,
                            w.box.y + w.box.height / 2))
                    .map(w -> w.text)
                    .reduce((a, b) -> a + " " + b)
                    .orElse("");
            names.add(text.isBlank() ? ("col" + (i + 1)) : text);
        }
        return names;
    }

    /** Сгруппировать слова в строки (близость центра Y). */
    private static List<List<OcrDriver.OcrWord>> groupByRow(List<OcrDriver.OcrWord> words) {
        List<List<OcrDriver.OcrWord>> buckets = new ArrayList<>();
        for (OcrDriver.OcrWord w : words) {
            List<OcrDriver.OcrWord> owner = null;
            for (List<OcrDriver.OcrWord> b : buckets) {
                if (!b.isEmpty() && Math.abs(b.get(0).centerY() - w.centerY()) < 10) {
                    owner = b;
                    break;
                }
            }
            if (owner == null) {
                owner = new ArrayList<>();
                buckets.add(owner);
            }
            owner.add(w);
        }
        for (List<OcrDriver.OcrWord> b : buckets) {
            b.sort((a, bb) -> Integer.compare(a.box.x, bb.box.x));
        }
        return buckets;
    }
}
