package com.qa.winat.driver;

import com.qa.winat.robot.Waiting;
import com.qa.winat.robot.WinElement;

import java.awt.Rectangle;
import java.util.List;

/**
 * A lazy, Playwright-style handle to one or more descendant controls matching a
 * By selector.  The query is resolved against a scope WinWindow each time a
 * method is called, so the element can appear/disappear between calls.
 *
 * Example:
 *   WinProcess app = WinDriver.launch(exe, workDir);
 *   WinWindow main = app.mainWindow(By.title("My App"), 10000);
 *   Locator folder = main.locator(By.className("Edit")).matchingTextStartingWith("D:");
 *   folder.fill("D:\\...\\reports");
 *   System.out.println(folder.value());
 */
public final class Locator {

    private final WinWindow scope;
    private final By by;

    Locator(WinWindow scope, By by) {
        this.scope = scope;
        this.by = by;
    }

    /** Number of controls matching the selector right now. */
    public int count() {
        return scope.children(by).size();
    }

    /** The resolved control (throws if none / out of range). */
    public WinWindow resolve() {
        List<WinWindow> all = scope.children(by);
        int idx = by.index();
        if (idx < all.size()) {
            return all.get(idx);
        }
        throw new WinException("No control matched " + by + " under " + scope
                + " (found " + all.size() + ")");
    }

    /**
     * Like {@link #resolve()} but keeps re-querying until the control appears or
     * {@code timeoutMs} elapses.  Returns the control, or throws if it never
     * appears.
     */
    public WinWindow resolve(long timeoutMs) throws Exception {
        return Waiting.waitFor(() -> {
            try {
                return resolve();
            } catch (WinException e) {
                return null;
            }
        }, timeoutMs);
    }

    /** The resolved control (same as resolve(), but returns null instead of throwing). */
    public WinWindow firstOrNull() {
        List<WinWindow> all = scope.children(by);
        return all.isEmpty() ? null : all.get(Math.min(by.index(), all.size() - 1));
    }

    /**
     * Like {@link #firstOrNull()} but keeps re-querying until the control appears
     * or {@code timeoutMs} elapses.  Returns the control, or null.
     */
    public WinWindow firstOrNull(long timeoutMs) throws Exception {
        return Waiting.waitFor(() -> firstOrNull(), timeoutMs);
    }

    /** Narrow the selector to the n-th matching sibling. */
    public Locator nth(int n) {
        return new Locator(scope, by.nth(n));
    }

    // ----- Locator -> WinElement ---------------------------------------

    /**
     * Переход от локатора к {@link WinElement}: резолвит управляющий элемент и
     * оборачивает его в {@link WinElement} в клиентских координатах окна
     * {@code scope}.  Создаёт свой {@link OcrDriver}, если не передан.
     */
    public WinElement toWinElement() {
        return toWinElement(new com.qa.winat.robot.OcrDriver());
    }

    /**
     * Переход от локатора к {@link WinElement} с указанным {@code OcrDriver}.
     * Резолвит управляющий элемент и оборачивает его в {@link WinElement} в
     * координатах клиентской области окна {@code scope}.
     */
    public WinElement toWinElement(com.qa.winat.robot.OcrDriver ocr) {
        WinWindow control = resolve();
        // Для комбо-элемента координаты считаются в клиентских пикселях САМОГО
        // контрола (window=control), поэтому bounds = (0,0,width,height).  Это
        // делает isComboBox()/комбо-методы корректными и сохраняет геометрию.
        int[] r = control.rect();
        Rectangle client = new Rectangle(0, 0, r[2] - r[0], r[3] - r[1]);
        return new WinElement(control, client, ocr);
    }

    // ----- actions -------------------------------------------------------

    public Locator fill(String value) {
        resolve().fill(value);
        return this;
    }

    public Locator type(String value) {
        resolve().fill(value);
        return this;
    }

    public Locator click() {
        resolve().click();
        return this;
    }

    /** Edit text of the resolved control. */
    public String value() {
        return resolve().editText();
    }

    /** Window text (title / caption) of the resolved control. */
    public String innerText() {
        return resolve().text();
    }

    public boolean isVisible() {
        WinWindow w = firstOrNull();
        return w != null && w.isVisible();
    }

    public boolean isEnabled() {
        WinWindow w = firstOrNull();
        return w != null && w.isEnabled();
    }

    /** Wait (until timeoutMs) for the control to become visible. */
    public Locator waitFor(long timeoutMs) {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            if (isVisible()) {
                return this;
            }
            WinDriver.sleep(100);
        }
        throw new WinException("Timed out waiting for " + by + " to become visible");
    }

    /** Number of children of the resolved control matching a nested selector. */
    public int childCount(By nestedBy) {
        return resolve().children(nestedBy).size();
    }

    @Override
    public String toString() {
        return "Locator[" + by + "]";
    }
}
