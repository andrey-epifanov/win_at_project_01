package com.qa.reporttest.samples;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import com.qa.winat.robot.RectangleDetector;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Юнит-тесты растрового детектора прямоугольников {@link RectangleDetector}.
 *
 * <p>Не требует Windows/OCR — рисует синтетический «Caption + Edit» и проверяет,
 * что детектор находит прямоугольную рамку поля ввода справа от надписи.
 */
class RectangleDetectorTest {

    /** Нарисовать 500x200 «окно» с тёмной рамкой-полем ввода справа от надписи. */
    private static BufferedImage captionPlusEdit(int captionX, int captionY,
                                                  int editX, int editY,
                                                  int editW, int editH) {
        BufferedImage img = new BufferedImage(500, 200, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(240, 240, 240));   // light background
        g.fillRect(0, 0, 500, 200);

        // «Название» — тёмный текст слева от поля.
        g.setColor(Color.BLACK);
        g.drawString("Сокращение", captionX, captionY);
        g.drawString("Филиал", captionX, captionY + 40);

        // Поле ввода — белый прямоугольник с тёмной рамкой.
        g.setColor(Color.WHITE);
        g.fillRect(editX, editY, editW, editH);
        g.setColor(new Color(60, 60, 60));
        g.drawRect(editX, editY, editW - 1, editH - 1);
        g.dispose();
        return img;
    }

    @Test
    @DisplayName("детектор находит поле ввода (голый прямоугольник) справа от надписи")
    void findsInputBoxRightOfLabel() {
        BufferedImage img = captionPlusEdit(20, 30, 150, 20, 180, 26);
        RectangleDetector det = new RectangleDetector(img);
        List<RectangleDetector.Box> boxes = det.detect();

        assertFalse(boxes.isEmpty(), "должен быть найден хотя бы один прямоугольник");
        Rectangle best = boxes.get(0).toRect();
        // Ожидаем, что лучший бокс перекрывается с нарисованным полем (150,20,180,26).
        Rectangle expected = new Rectangle(150, 20, 180, 26);
        assertTrue(intersects(best, expected),
                "лучший бокс " + best + " должен пересекаться с полем " + expected);
        assertTrue(best.width >= 100 && best.height >= 15,
                "бокс по размеру похож на поле ввода: " + best);
    }

    private static boolean intersects(Rectangle a, Rectangle b) {
        int ax2 = a.x + a.width, ay2 = a.y + a.height;
        int bx2 = b.x + b.width, by2 = b.y + b.height;
        return a.x < bx2 && b.x < ax2 && a.y < by2 && b.y < ay2;
    }
}
