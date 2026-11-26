package com.qa.winat.robot;

import com.sun.jna.Pointer;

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
 */
public final class Mouse {

    private static final int KEYEVENTF_KEYUP = 0x0002;
    private static final int VK_SHIFT = 0x10;

    private Mouse() {
    }

    /** Move the real cursor and click {@code count} times at screen (x,y). */
    public static void clickAt(int x, int y, int count) {
        Win32.INSTANCE.SetCursorPos(x, y);
        sleep(40);
        for (int i = 0; i < count; i++) {
            Win32.INSTANCE.mouse_event(Win32.MOUSEEVENTF_LEFTDOWN, 0, 0, 0, Pointer.NULL);
            sleep(25);
            Win32.INSTANCE.mouse_event(Win32.MOUSEEVENTF_LEFTUP, 0, 0, 0, Pointer.NULL);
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

    /** Type text via synthetic key events (keybd_event) into the focused control. */
    public static void type(String value) {
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            short scan = Win32.INSTANCE.VkKeyScanW(ch);
            if (scan == -1) {
                continue;
            }
            int vk = scan & 0xFF;
            boolean shift = (scan & 0x100) != 0;
            if (shift) {
                event((byte) VK_SHIFT, false);
            }
            event((byte) vk, false);
            event((byte) vk, true);
            if (shift) {
                event((byte) VK_SHIFT, true);
            }
        }
    }

    private static void event(byte vk, boolean keyUp) {
        Win32.INSTANCE.keybd_event(vk, (byte) 0, keyUp ? KEYEVENTF_KEYUP : 0, Pointer.NULL);
        sleep(15);
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}