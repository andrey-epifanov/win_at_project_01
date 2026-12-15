package com.qa.winat.robot;

import com.qa.winat.robot.OcrDriver.OcrWord;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.awt.Rectangle;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/** Детерминированные тесты структуры WinTable (без скриншота и OCR-чтения). */
class WinTableTest {

    @Test
    @DisplayName("WinTable: колонки, строки, ячейки, адрес, доступ по имени")
    void buildsColumnRowCellModel() {
        OcrDriver ocr = new OcrDriver();
        Rectangle tableRect = new Rectangle(100, 100, 400, 200);
        WinElement root = WinElement.elementAt(tableRect, ocr);

        List<String> columns = List.of("Наименование", "Сумма");

        WinElement c00 = WinElement.elementAt(new Rectangle(110, 130, 150, 20), ocr);
        WinElement c01 = WinElement.elementAt(new Rectangle(270, 130, 120, 20), ocr);
        WinElement c10 = WinElement.elementAt(new Rectangle(110, 170, 150, 20), ocr);
        WinElement c11 = WinElement.elementAt(new Rectangle(270, 170, 120, 20), ocr);

        WinTable table = WinTable.of(root, columns,
                List.of(List.of(c00, c01), List.of(c10, c11)));

        assertEquals(2, table.columnCount());
        assertEquals(2, table.rowCount());
        assertEquals(columns, table.columns());
        assertEquals(2, table.row(0).size());
        assertSame(c00, table.cell(0, 0));
        assertSame(c11, table.cell(1, 1));
        assertSame(root, table.address());

        // Доступ по имени колонки.
        assertEquals(1, table.columnIndex("сумма"));
        assertSame(c01, table.cell(0, "Сумма"));
        assertSame(c01, table.cellByColumn(0, "Сумма"));
        assertEquals(-1, table.columnIndex("нет"));
    }

    @Test
    @DisplayName("WinTable.fromScreenWords: OCR-слова -> имена колонок + строки")
    void buildsFromScreenWords() {
        OcrDriver ocr = new OcrDriver();
        Rectangle region = new Rectangle(0, 0, 400, 200);

        // Header: «Наименование» (x=10) и «Сумма» (x=220) в верхней зоне.
        List<OcrWord> words = List.of(
                word("Наименование", 10, 20, 100, 12),
                word("Сумма", 220, 20, 60, 12),
                word("Товар", 10, 60, 60, 12),
                word("100", 220, 60, 40, 12),
                word("Услуга", 10, 100, 60, 12),
                word("250", 220, 100, 40, 12));

        WinTable table = WinTable.fromScreenWords(ocr, region, words, 40);

        assertEquals(List.of("Наименование", "Сумма"), table.columns());
        assertEquals(2, table.rowCount());
        assertEquals(2, table.row(0).size());
        assertEquals(2, table.row(1).size());
    }

    private static OcrWord word(String text, int x, int y, int w, int h) {
        return new OcrWord(text, new Rectangle(x, y, w, h), 0.9f);
    }
}
