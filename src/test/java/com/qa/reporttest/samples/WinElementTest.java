package com.qa.reporttest.samples;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import com.qa.winat.robot.ScreenNavigator;
import com.qa.winat.robot.WinElement;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for {@link WinElement} geometry and the {@code STRAIGHT}/{@code EQUAL}
 * point-selection rule.  Pure value logic — no app / OS window is needed.
 *
 * <ul>
 *   <li>{@link WinElement#boundsFromFinish(FinishPoint, int, int)} — прямоугольник
 *       из точки-финиша (правый нижний угол) и размеров;</li>
 *   <li>{@link ScreenNavigator#selectAtPoint(List, int, int)} — выбор элемента,
 *       который содержит точку текста (STRAIGHT/EQUAL), с fallback на ближайший.</li>
 * </ul>
 */
class WinElementTest {

    @Test
    @DisplayName("bounds from a finish point (right-bottom) and size")
    void boundsFromFinishPoint() {
        // Финиш-точка (правый нижний угол) в (100, 60), размеры 40x20
        // => левый верхний угол (100-40, 60-20) = (60, 40).
        WinElement.FinishPoint finish = new WinElement.FinishPoint(100, 60);
        Rectangle r = WinElement.boundsFromFinish(finish, 40, 20);
        assertEquals(60, r.x);
        assertEquals(40, r.y);
        assertEquals(40, r.width);
        assertEquals(20, r.height);
    }

    @Test
    @DisplayName("copy semantics: bounds() returns an independent Rectangle")
    void boundsIsDefensiveCopy() {
        Rectangle original = new Rectangle(10, 10, 40, 20);
        Rectangle r1 = WinElement.boundsFromFinish(new WinElement.FinishPoint(50, 30), 40, 20);
        assertEquals(original, r1);

        // мутируем результат — исходные арифметические данные не должны меняться
        WinElement.FinishPoint f = new WinElement.FinishPoint(100, 100);
        Rectangle r2 = WinElement.boundsFromFinish(f, 50, 30);
        r2.x = 999;
        assertEquals(50, WinElement.boundsFromFinish(f, 50, 30).x);
    }

    @Test
    @DisplayName("STRAIGHT/EQUAL: element whose box contains the anchor point wins")
    void selectAtPointContains() {
        List<Rectangle> boxes = new ArrayList<>();
        Rectangle edit = new Rectangle(200, 80, 60, 22);
        Rectangle combo = new Rectangle(300, 80, 80, 22);
        boxes.add(edit);
        boxes.add(combo);

        // Точка текста строго внутри Edit -> should return index 0.
        int idx = ScreenNavigator.selectAtPoint(boxes, 210, 90);
        assertEquals(0, idx);

        // Точка внутри Combo -> index 1.
        assertEquals(1, ScreenNavigator.selectAtPoint(boxes, 320, 90));
    }

    @Test
    @DisplayName("STRAIGHT/EQUAL: falls back to the nearest box when none contains the point")
    void selectAtPointNearestFallback() {
        List<Rectangle> boxes = new ArrayList<>();
        boxes.add(new Rectangle(200, 80, 60, 22));  // центр (230,91)
        boxes.add(new Rectangle(400, 80, 60, 22));  // центр (430,91)

        // Точка между ними, ближе к первому -> index 0.
        assertEquals(0, ScreenNavigator.selectAtPoint(boxes, 250, 91));

        // Точка значительно правее, ближе ко второму -> index 1.
        assertEquals(1, ScreenNavigator.selectAtPoint(boxes, 390, 91));
    }

    @Test
    @DisplayName("click part picks LEFT(+10)/CENTER/RIGHT(-10) horizontally")
    void clickPartX() {
        Rectangle b = new Rectangle(100, 50, 80, 20);
        assertEquals(110, WinElement.clickPartX(b, WinElement.ClickPart.LEFT), "left = border+10");
        assertEquals(140, WinElement.clickPartX(b, WinElement.ClickPart.CENTER), "center");
        assertEquals(170, WinElement.clickPartX(b, WinElement.ClickPart.RIGHT), "right = border-10");
        // null -> default center
        assertEquals(140, WinElement.clickPartX(b, null), "null defaults to center");
    }

    @Test
    @DisplayName("STRAIGHT/EQUAL: empty list gives -1")
    void selectAtPointEmpty() {
        assertEquals(-1, ScreenNavigator.selectAtPoint(new ArrayList<>(), 0, 0));
    }
}