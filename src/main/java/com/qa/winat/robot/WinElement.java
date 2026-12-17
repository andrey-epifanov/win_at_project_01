package com.qa.winat.robot;

import lombok.extern.slf4j.Slf4j;
import com.qa.winat.driver.WinWindow;

import javax.imageio.ImageIO;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * WindElement — результат скриншот-навигации: координаты элемента и базовые
 * действия с ним.
 *
 * <p>Есть ДВА режима работы:
 * <ul>
 *   <li><b>оконный</b> — {@code WindElement(WinWindow, Rectangle, OcrDriver)}:
 *       координаты в клиентских пикселях окна, маппинг на экран через
 *       {@code window.rect()};</li>
 *   <li><b>безоконный</b> — {@code WindElement(Rectangle, OcrDriver)} и
 *       {@code elementAt(Rectangle, OcrDriver)}: координаты уже в ЭКРАННЫХ
 *       пикселях (для поиска текста по всему экрану / клика по произвольным
 *       координатам).</li>
 * </ul>
 *
 * <p>Действия:
 * <ul>
 *   <li>{@link #position()} — экранные координаты верхнего левого угла
 *       (по аналогии с Playwright {@code options.position});</li>
 *   <li>{@link #click()} / {@link #click(ClickPart)} / {@link #doubleClick()}
 *       / {@link #doubleClick(ClickPart)} — клик (по умолчанию центр) или в
 *       выбранную часть элемента (LEFT/CENTER/RIGHT), реальным курсором;</li>
 *   <li>{@link #type(String)} — ввод текста в элемент;</li>
 *   <li>{@link #text()} — OCR текста из обрезанного скриншота границ;</li>
 *   <li>{@link #screenshot(Path, String)} — сохранить скриншот элементa;</li>
 *   <li>{@link #bounds()} / {@link #withBounds(FinishPoint, int, int)} /
 *       {@link #detectBounds()} — работа с границами (в т.ч. задание через
 *       Finish + Высоту).</li>
 * </ul>
 *
 * <p><b>Оконный режим:</b> координаты в клиентских пикселях окна; экранные
 * координаты = {@code window.rect().topLeft + bounds}. <b>Безоконный режим:</b>
 * координаты в экранных пикселях; {@link #position()} возвращает их напрямую.
 */
@Slf4j
public final class WinElement {

    private final WinWindow window; // may be null => screen-space bounds
    private final OcrDriver ocr;
    private Rectangle bounds;

    /** Оконный конструктор: bounds в клиентских пикселях окна. */
    public WinElement(WinWindow window, Rectangle bounds, OcrDriver ocr) {
        this.window = window;
        this.ocr = ocr;
        this.bounds = new Rectangle(bounds);
    }

    private WinElement(Rectangle screenBounds, OcrDriver ocr) {
        this.window = null;
        this.ocr = ocr;
        this.bounds = new Rectangle(screenBounds);
    }

    /**
     * Защищённый конструктор для подклассов (например, {@link WinTable}),
     * которые хотят быть «большим элементом» и наследовать геометрию/OCR.
     * Поддерживает оба пространства координат: оконное (с window) и экранное.
     */
    protected WinElement(WinWindow window, Rectangle bounds, OcrDriver ocr, boolean screenSpace) {
        this.window = screenSpace ? null : window;
        this.ocr = ocr;
        this.bounds = new Rectangle(bounds);
    }

    /** Элемент по экранным координатам (без привязки к окну). */
    public static WinElement elementAt(Rectangle screenBounds, OcrDriver ocr) {
        return new WinElement(screenBounds, ocr);
    }

    // ===== координаты / position =========================================

    /**
     * Экранные координаты верхнего левого угла элемента (аналог Playwright
     * {@code options.position}).  В оконном режиме = окно.topLeft + bounds; в
     * безоконном — сами bounds.
     */
    public Position position() {
        if (window != null) {
            int[] r = window.rect();
            return new Position(r[0] + bounds.x, r[1] + bounds.y);
        }
        return new Position(bounds.x, bounds.y);
    }

    /** Экранные координаты центра элемента. */
    public int centerScreenX() {
        if (window != null) {
            int[] r = window.rect();
            return r[0] + bounds.x + bounds.width / 2;
        }
        return bounds.x + bounds.width / 2;
    }

    /** Экранные координаты центра элемента. */
    public int centerScreenY() {
        if (window != null) {
            int[] r = window.rect();
            return r[1] + bounds.y + bounds.height / 2;
        }
        return bounds.y + bounds.height / 2;
    }

    /** Базовый прямоугольник элемента в клиентских пикселях окна. */
    public Rectangle bounds() {
        return new Rectangle(bounds);
    }

    /** Окно-владелец (null для безоконных/экранных элементов). */
    public WinWindow window() {
        return window;
    }

    /** OCR, используемый этим элементом. */
    public OcrDriver ocr() {
        return ocr;
    }

    /**
     * Фабрика элемента в ТОМ ЖЕ координатном пространстве, что и этот
     * (оконном или экранном), переиспользуя {@code window}/{@code ocr}.
     * Удобно для дочерних объектов (ячеек таблицы, подэлементов).
     */
    public WinElement child(Rectangle childBounds) {
        if (window != null) {
            return new WinElement(window, childBounds, ocr);
        }
        return new WinElement(childBounds, ocr);
    }

    /** Переприсвоить границы. */
    public WinElement withBounds(Rectangle newBounds) {
        this.bounds = new Rectangle(newBounds);
        return this;
    }

    /** Задать границы через точку-финиш (правый нижний угол) и размеры. */
    public WinElement withBounds(FinishPoint finish, int width, int height) {
        this.bounds = boundsFromFinish(finish, width, height);
        return this;
    }

    /** Вычислить прямоугольник из точки-финиша (правый нижний угол) и размеров. */
    public static Rectangle boundsFromFinish(FinishPoint finish, int width, int height) {
        if (finish == null) {
            throw new NullPointerException("finish");
        }
        return new Rectangle(finish.x - width, finish.y - height, width, height);
    }

    // ===== действия =====================================================

    /**
     * Куда кликать внутри элемента (по горизонтали; по вертикали всегда в
     * середину).  {@link ClickPart#LEFT} — от левого края +10px,
     * {@link ClickPart#CENTER} — центр, {@link ClickPart#RIGHT} — от правого
     * края −10px.
     */
    public enum ClickPart {
        LEFT, CENTER, RIGHT
    }

    /** Клик по умолчанию — по центру элемента. */
    public WinElement click() {
        return click(ClickPart.CENTER);
    }

    /** Клик в выбранную часть элемента (часть по горизонтали, середина по вертикали). */
    public WinElement click(ClickPart part) {
        int[] c = clickTarget(part);
        if (window != null) {
            window.clickAt(c[0], c[1]);
        } else {
            Mouse.clickAt(c[0], c[1], 1);
        }
        return this;
    }

    /** Двойной клик по умолчанию — по центру элемента. */
    public WinElement doubleClick() {
        return doubleClick(ClickPart.CENTER);
    }

    /** Двойной клик в выбранную часть элемента. */
    public WinElement doubleClick(ClickPart part) {
        int[] c = clickTarget(part);
        if (window != null) {
            window.doubleClickAt(c[0], c[1]);
        } else {
            Mouse.clickAt(c[0], c[1], 2);
        }
        return this;
    }

    /**
     * Экранные координаты выбранной части элемента.  X: LEFT = лево +10px,
     * CENTER = центр, RIGHT = право −10px; Y всегда = середина по вертикали.
     */
    private int[] clickTarget(ClickPart part) {
        int clientX = clickPartX(bounds, part);
        int clientY = bounds.y + bounds.height / 2;
        if (window != null) {
            int[] r = window.rect();
            return new int[]{r[0] + clientX, r[1] + clientY};
        }
        return new int[]{clientX, clientY};
    }

    /**
     * Ввести текст в элемент. Для Edit используем WM_CHAR (надёжно в фоновом
     * JVM); иначе — синтетические нажатия клавиш в foreground.
     */
    public WinElement type(String value) {
        if (window != null && isEdit()) {
            window.fill(value);
        } else {
            if (window != null) {
                window.goToThisWindow();
            }
            Mouse.type(value);
        }
        return this;
    }

    /** Нажатие одной клавиши (например, Enter). */
    public WinElement pressKey(int vk) {
        if (window != null) {
            window.goToThisWindow();
            window.pressKey(vk);
        } else {
            com.qa.winat.driver.WinKey.press(vk);
        }
        return this;
    }

    /** Ввести текст методом нажатия клавиш (без WM_CHAR). */
    public WinElement typeKey(String value) {
        if (window != null) {
            window.goToThisWindow();
        }
        com.qa.winat.driver.WinKey.type(value);
        return this;
    }

    // ===== combo box (селект) ===========================================

    /** InWinWindow-контрол, если элемент привязан к окну (для комбо/кликов). */
    public WinWindow winWindow() {
        return window;
    }

    /** True, если элемент является Win32 ComboBox (класс ComboBox/ComboLBox). */
    public boolean isComboBox() {
        return window != null && window.isComboBox();
    }

    /** Количество вариантов в селекте. */
    public int comboItemCount() {
        requireWindow();
        return window.comboItemCount();
    }

    /** Все варианты селекта (в порядке следования). */
    public java.util.List<String> comboItems() {
        requireWindow();
        return window.comboItems();
    }

    /** Текущий выбранный индекс селекта, или -1. */
    public int comboSelectedIndex() {
        requireWindow();
        return window.comboSelectedIndex();
    }

    /** Текст варианта по индексу. */
    public String comboItem(int index) {
        requireWindow();
        return window.comboItem(index);
    }

    /** Выбрать вариант по индексу. */
    public WinElement comboSelect(int index) {
        requireWindow();
        window.comboSelect(index);
        return this;
    }

    /** Открыть/закрыть выпадающий список селекта. */
    public WinElement comboShowDropDown(boolean show) {
        requireWindow();
        window.comboShowDropDown(show);
        return this;
    }

    /** Найти индекс варианта по префиксу (case-insensitive), или -1. */
    public int comboFindByText(String prefix) {
        requireWindow();
        return window.comboFindByText(prefix);
    }

    /** Выбрать вариант по префиксу. Возвращает индекс или -1. */
    public int selectComboByText(String text) {
        requireWindow();
        return window.selectComboByText(text);
    }

    /** Выбрать вариант по подстроке (case-insensitive). Возвращает индекс или -1. */
    public int selectComboContains(String text) {
        requireWindow();
        return window.selectComboContains(text);
    }

    /**
     * Селект с поиском: открыть dropdown, ввести {@code search}, выбрать
     * подходящий вариант. Возвращает индекс или -1. См.
     * {@link WinWindow#pickInComboWithSearch(String)}.
     */
    public int pickInComboWithSearch(String search) {
        requireWindow();
        return window.pickInComboWithSearch(search);
    }

    /** Бросить исключение, если элемент не привязан к окну (нет HWND). */
    private void requireWindow() {
        if (window == null) {
            throw new IllegalStateException("WinElement не привязан к окну; комбо-операции недоступны");
        }
    }

    // ===== текст из скриншота и границ ==================================

    /** OCR-текст, прочитанный из обрезанного скриншота {@link #bounds()}. */
    public String text() throws IOException {
        BufferedImage crop = crop();
        return ocr.readWordsOfImage(crop).stream()
                .map(w -> w.text)
                .reduce((a, b) -> a + " " + b)
                .orElse("");
    }

    // ===== скриншот по границам =========================================

    /** Обрезанный скриншот элемента ({@link #bounds()}) в виде {@link BufferedImage}. */
    public BufferedImage crop() throws IOException {
        BufferedImage img;
        if (window != null) {
            File full = window.screenshot(Path.of("target", "windelement"), "full.png");
            img = ImageIO.read(full);
        } else {
            img = ImageIO.read(Screenshot.captureScreen(Path.of("target", "windelement"), "full.png"));
        }
        return img.getSubimage(clamp(bounds.x, 0, Math.max(0, img.getWidth() - 1)),
                clamp(bounds.y, 0, Math.max(0, img.getHeight() - 1)),
                Math.min(bounds.width, Math.max(1, img.getWidth() - bounds.x)),
                Math.min(bounds.height, Math.max(1, img.getHeight() - bounds.y)));
    }

    /** Сохранить скриншот элемента в заданном файле. */
    public File screenshot(Path dir, String name) throws IOException {
        BufferedImage full;
        if (window != null) {
            full = ImageIO.read(window.screenshot(dir, "full_" + name));
        } else {
            full = ImageIO.read(Screenshot.captureScreen(dir, "full_" + name));
        }
        int x = clamp(bounds.x, 0, Math.max(0, full.getWidth() - 1));
        int y = clamp(bounds.y, 0, Math.max(0, full.getHeight() - 1));
        int w = Math.min(bounds.width, Math.max(1, full.getWidth() - x));
        int h = Math.min(bounds.height, Math.max(1, full.getHeight() - y));
        BufferedImage crop = full.getSubimage(x, y, w, h);
        File out = dir.resolve(name).toFile();
        Files.createDirectories(dir.toAbsolutePath());
        ImageIO.write(crop, "png", out);
        return out;
    }

    // ===== границы: попытка определения =================================

    /**
     * Попытка уточнить границы элемента: обрезаем окно, берём регион
     * {@link #bounds()} и сжимаем его, отбрасывая однотонные поля по краям,
     * чтобы остался только содержательный фрагмент (текст/иконка).  Возвращает
     * новые границы (не меняет текущие).  Для экранов с большими пустыми
     * полями это даёт более точный прямоугольник содержимого.
     */
    public Rectangle detectBounds() throws IOException {
        BufferedImage crop = crop();
        int l = 0, t = 0, r = crop.getWidth(), b = crop.getHeight();

        // Убираем пустые (однотонные) строки/столбцы по краям.
        int[] colEmpty = new int[crop.getWidth()];
        int[] rowEmpty = new int[crop.getHeight()];
        java.util.Arrays.fill(colEmpty, 1);
        java.util.Arrays.fill(rowEmpty, 1);
        for (int y = 0; y < crop.getHeight(); y++) {
            for (int x = 0; x < crop.getWidth(); x++) {
                int rgb = crop.getRGB(x, y);
                int lum = luma(rgb);
                // считаем столбец/строку "непустыми", если есть заметный пиксель
                if (lum < 200) {
                    colEmpty[x] = 0;
                    rowEmpty[y] = 0;
                }
            }
        }
        while (l < r && colEmpty[l] == 1) {
            l++;
        }
        while (r > l && colEmpty[r - 1] == 1) {
            r--;
        }
        while (t < b && rowEmpty[t] == 1) {
            t++;
        }
        while (b > t && rowEmpty[b - 1] == 1) {
            b--;
        }
        if (l >= r || t >= b) {
            return new Rectangle(bounds);
        }
        return new Rectangle(bounds.x + l, bounds.y + t, r - l, b - t);
    }

    // ===== helpers ======================================================

    /** Отступ от края для клика в LEFT/RIGHT части элемента (px). */
    private static final int CLICK_EDGE_OFFSET = 10;

    /**
     * X-координата (в системе координат элемента, offset от левого края b)
     * для выбранной части: LEFT = +10px, CENTER = середина, RIGHT = ширина−10px.
     */
    public static int clickPartX(Rectangle b, ClickPart part) {
        switch (part == null ? ClickPart.CENTER : part) {
            case LEFT:
                return b.x + CLICK_EDGE_OFFSET;
            case RIGHT:
                return b.x + b.width - CLICK_EDGE_OFFSET;
            default:
                return b.x + b.width / 2;
        }
    }

    private boolean isEdit() {
        return window != null && "Edit".equalsIgnoreCase(window.className());
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    private static int luma(int argb) {
        int r = (argb >> 16) & 0xFF;
        int g = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;
        return (int) (0.299 * r + 0.587 * g + 0.114 * b);
    }

    // ===== value types ==================================================

    /** Экранная точка (аналог Playwright {@code options.position}). */
    public static final class Position {
        public final int x;
        public final int y;

        Position(int x, int y) {
            this.x = x;
            this.y = y;
        }

        @Override
        public String toString() {
            return "Position[" + x + "," + y + "]";
        }
    }

    /** Точка-финиш границы (правый нижний угол элемента). */
    public static final class FinishPoint {
        public final int x;
        public final int y;

        public FinishPoint(int x, int y) {
            this.x = x;
            this.y = y;
        }
    }
}