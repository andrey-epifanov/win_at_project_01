package com.qa.winat.driver;

import java.util.ArrayList;
import java.util.List;

/**
 * Synthetic keyboard support for the win.driver toolkit.
 *
 * NOTE: keybd_event only reaches the FOREGROUND window.  For reliably typing
 * into an Edit control use {@link WinWindow#fill(String)} (WM_CHAR), which does
 * not depend on foreground.  WinKey is provided for the cases where you need to
 * simulate modifier keys / navigation to a focused control.
 */
public final class WinKey {

    private WinKey() {
    }

    // Common virtual-key codes
    public static final int VK_BACK      = 0x08;
    public static final int VK_TAB       = 0x09;
    public static final int VK_RETURN    = 0x0D;
    public static final int VK_ESCAPE    = 0x1B;
    public static final int VK_SPACE     = 0x20;
    public static final int VK_END       = 0x23;
    public static final int VK_HOME      = 0x24;
    public static final int VK_LEFT      = 0x25;
    public static final int VK_UP        = 0x26;
    public static final int VK_RIGHT     = 0x27;
    public static final int VK_DOWN      = 0x28;
    public static final int VK_DELETE    = 0x2E;
    public static final int VK_A         = 0x41;
    public static final int VK_V         = 0x56;
    public static final int VK_SHIFT     = 0x10;
    public static final int VK_CONTROL   = 0x11;
    public static final int VK_MENU      = 0x12;
    public static final int VK_S         = 0x53;
    public static final int VK_F8        = 0x77;

    private static final int KEYEVENTF_KEYUP = 0x0002;

    /** Press and release a single virtual key. */
    public static void press(int vk) {
        event((byte) vk, false);
        event((byte) vk, true);
    }

    /**
     * Press and release a virtual key via {@code SendInput} (not {@code keybd_event}).
     *
     * <p>Modern Win11 Notepad (UWP) drives its editor and flyout menus via
     * {@code SendInput}; legacy {@code keybd_event} may be swallowed.  Mirrors
     * {@link #type(String)}.  Use for menu navigation (DOWN/UP/ENTER) on UWP.
     */
    public static void pressSendInput(int vk) {
        sendVk((short) vk, 0);
        sendVk((short) vk, KEYEVENTF_KEYUP);
    }

    private static void sendVk(short vk, int flags) {
        Win32.INPUT in = new Win32.INPUT(Win32.INPUT_KEYBOARD, new Win32.KEYBDINPUT(vk, (short) 0, flags));
        int cb = in.size();
        int sent = Win32.INSTANCE.SendInput(1, new Win32.INPUT[]{in}, cb);
        if (sent != 1) {
            throw new IllegalStateException(
                    "SendInput не доставил событие (ожидалось 1, отправлено " + sent + ")");
        }
        WinDriver.sleep(25);
    }

    /**
     * Type a string by synthesising key presses via {@code SendInput} with
     * {@code KEYEVENTF_UNICODE}, which is layout-independent and does not depend
     * on {@code VkKeyScan} / shift-state mapping.  Reaches the FOREGROUND window —
     * call {@code WinWindow.goToThisWindow()} / {@code clickFocus()} first.
     */
    public static void type(String value) {
        if (value == null || value.isEmpty()) {
            return;
        }
        // JNA does NOT allow a Structure[] array of separately-allocated objects
        // to be passed directly to SendInput ("must use contiguous memory");
        // sending one INPUT per call works reliably.
        for (Win32.INPUT in : buildEvents(value)) {
            int cb = in.size();
            int sent = Win32.INSTANCE.SendInput(1, new Win32.INPUT[]{in}, cb);
            if (sent != 1) {
                throw new IllegalStateException(
                        "SendInput не доставил событие (ожидалось 1, отправлено " + sent + ")");
            }
            // UWP-редактор (современный Блокнот) асинхронно обрабатывает
            // синтетические события; слишком быстрая подача по одному приводит к
            // выпадению отдельных символов.  25 мс — надёжно и приемлемо по скорости.
            WinDriver.sleep(25);
        }
    }

    /**
     * Build the {@code INPUT} events for {@code value} using Unicode-mode key
     * injection.  Each character produces a KEYDOWN and KEYUP with the UTF-16
     * code unit in {@code wScan} and {@code KEYEVENTF_UNICODE}, so layout / left
     * shift never affects the output.  Exposed for deterministic unit tests.
     */
    public static List<Win32.INPUT> buildEvents(String value) {
        List<Win32.INPUT> out = new ArrayList<>();
        if (value == null) {
            return out;
        }
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            out.add(new Win32.INPUT(Win32.INPUT_KEYBOARD,
                    new Win32.KEYBDINPUT((short) 0, (short) ch, Win32.KEYEVENTF_UNICODE)));
            out.add(new Win32.INPUT(Win32.INPUT_KEYBOARD,
                    new Win32.KEYBDINPUT((short) 0, (short) ch, Win32.KEYEVENTF_UNICODE | Win32.KEYEVENTF_KEYUP)));
        }
        return out;
    }

    /** Press and release a virtual key while holding Control. */
    public static void ctrl(int vk) {
        chord(VK_CONTROL, vk);
    }

    /** Hold one key, tap the second, release the first (e.g. Ctrl+Shift+Esc). */
    public static void chord(int modifierVk, int vk) {
        event((byte) modifierVk, false);
        event((byte) vk, false);
        event((byte) vk, true);
        event((byte) modifierVk, true);
    }

    /** Hold two modifiers, tap the key, release in reverse (e.g. Ctrl+Shift+S). */
    public static void chord(int mod1, int mod2, int vk) {
        event((byte) mod1, false);
        event((byte) mod2, false);
        event((byte) vk, false);
        event((byte) vk, true);
        event((byte) mod2, true);
        event((byte) mod1, true);
    }

    /** Ctrl+Shift+{@code vk} (e.g. Ctrl+Shift+S = Save As). */
    public static void ctrlShift(int vk) {
        chord(VK_CONTROL, VK_SHIFT, vk);
    }

    private static void event(byte vk, boolean keyUp) {
        Win32.INSTANCE.keybd_event(vk, (byte) 0, keyUp ? KEYEVENTF_KEYUP : 0, null);
        WinDriver.sleep(15);
    }
}
