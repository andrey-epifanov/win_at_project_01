package com.qa.winat.robot;

import com.qa.winat.driver.Win32;
import com.qa.winat.driver.WinKey;
import com.sun.jna.Pointer;

import java.util.List;

/**
 * Global mouse/keyboard actions that do NOT depend on a specific window handle.
 *
 * <p>These operate in SCREEN coordinates and target whatever is under the
 * cursor / has keyboard focus.  Useful for screenshot navigation:
 * <ul>
 *   <li>{@link #clickAt(int, int, int)} — click (or double-click) at absolute
 *       screen coordinates;</li>
 *   <li>{@link #type(String)} — type text via synthetic key events into the
 *       focused control.</li>
 * </ul>
 *
 * <p><b>Reliability of {@link #type(String)}.</b>  The previous implementation
 * used the deprecated {@code keybd_event}, which only reaches the FOREGROUND
 * window and silently drops keys when the target control isn't yet the input
 * focus — the source of "leading characters eaten" flakiness.  We now use
 * {@code SendInput} with {@code KEYEVENTF_UNICODE}, which is layout-independent
 * (no VkKeyScan/shift fragility) and returns the number of injected events so
 * callers can detect a partial/dropped send.  Callers should ensure the target
 * window is foreground (see {@link WinElement#type(String)} / {@code click()})
 * and call {@link #waitForeground(long, Pointer)} before typing.
 */
public final class Mouse {

    private static final int KEYEVENTF_KEYUP = 0x0002;
    private static final int KEYEVENTF_UNICODE = 0x0004;

    private Mouse() {
    }

    /** Move the real cursor and click {@code count} times at screen (x,y). */
    public static void clickAt(int x, int y, int count) {
        Win32.INSTANCE.SetCursorPos(x, y);
        sleep(40);
        for (int i = 0; i < count; i++) {
            Win32.INSTANCE.mouse_event(Win32.MOUSEEVENTF_LEFTDOWN, 0, 0, 0, null);
            sleep(25);
            Win32.INSTANCE.mouse_event(Win32.MOUSEEVENTF_LEFTUP, 0, 0, 0, null);
            sleep(45);
        }
        sleep(60);
    }

    /** Click once at screen (x,y). */
    public static void clickAt(int x, int y) {
        clickAt(x, y, 1);
    }

    /** Double-click at screen (x,y). */
    public static void doubleClickAt(int x, int y) {
        clickAt(x, y, 2);
    }

    /** Type text via synthetic key events into the focused control. */
    public static void type(String value) {
        WinKey.type(value);
    }

    /**
     * Wait up to {@code timeoutMs} for the given top-level window to become the
     * foreground window.  Returns true if it did, false on timeout.  Synthetic
     * keyboard input only reaches the foreground window, so call this before
     * {@link #type} when you have a target window handle.
     */
    public static boolean waitForeground(long timeoutMs, Pointer targetHwnd) {
        if (targetHwnd == null) {
            return true;
        }
        long want = Pointer.nativeValue(targetHwnd);
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            Pointer fg = Win32.INSTANCE.GetForegroundWindow();
            if (fg != null && Pointer.nativeValue(fg) == want) {
                return true;
            }
            sleep(20);
        }
        return false;
    }

    /**
     * Build the {@code INPUT} events for {@code value} using Unicode-mode key
     * injection.  Each character produces a KEYDOWN and KEYUP with the UTF-16
     * code unit in {@code wScan} and {@code KEYEVENTF_UNICODE}, so layout / left
     * shift never affects the output.  Exposed for deterministic unit tests.
     */
    public static List<Win32.INPUT> buildEvents(String value) {
        return WinKey.buildEvents(value);
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
