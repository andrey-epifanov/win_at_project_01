package com.qa.winat.driver;

import com.sun.jna.Memory;
import com.sun.jna.Pointer;

/**
 * Windows clipboard helpers: put UTF-16 text on the clipboard, read it back,
 * and paste it into the focused control with Ctrl+V.
 *
 * <p><b>Usage.</b> {@link #setText(String)} replaces the clipboarrd content with
 * Unicode text.  {@link #paste()} presses Ctrl+V via {@link WinKey#ctrl(int)}
 * into whatever is the current foreground/focused control.
 */
public final class Clipboard {

    private Clipboard() {
    }

    /**
     * Put {@code text} on the clipboard as UTF-16 ({@code CF_UNICODETEXT}).
     * The precious previous content is replaced.  Uses GlobalAlloc + SetClipboardData,
     * so any amount fits (bounded by memory).  Returns true on success.
     */
    public static boolean setText(String text) {
        if (text == null) {
            text = "";
        }
        boolean ok = false;
        if (!Win32.INSTANCE.OpenClipboard(null)) {
            throw new IllegalStateException("Не удалось открыть буфер обмена (занят другим процессом)");
        }
        try {
            Win32.INSTANCE.EmptyClipboard();
            // UTF-16 chars + terminating NUL, stored as bytes.
            int byteLen = (text.length() + 1) * 2;
            Pointer hMem = Kernel32Bridge.globalAlloc(Win32.GMEM_MOVEABLE | Win32.GMEM_ZEROINIT, byteLen);
            if (hMem == null || hMem == Pointer.NULL) {
                throw new IllegalStateException("GlobalAlloc не удалась");
            }
            Pointer locked = Kernel32Bridge.globalLock(hMem);
            if (locked == null || locked == Pointer.NULL) {
                Kernel32Bridge.globalFree(hMem);
                throw new IllegalStateException("GlobalLock не удалась");
            }
            try {
                char[] chars = text.toCharArray();
                // Write UTF-16 chars (little-endian) followed by NUL into the block.
                Memory mem = new Memory(byteLen);
                mem.clear();
                for (int i = 0; i < chars.length; i++) {
                    mem.setShort((long) i * 2, (short) chars[i]);
                }
                locked.write(0, mem.getByteArray(0, byteLen), 0, byteLen);
            } finally {
                Kernel32Bridge.globalUnlock(hMem);
            }
            // Ownership of hMem passes to the clipboard; do NOT free on success.
            Pointer res = Win32.INSTANCE.SetClipboardData(Win32.CF_UNICODETEXT, hMem);
            ok = res != null && res != Pointer.NULL;
        } finally {
            Win32.INSTANCE.CloseClipboard();
        }
        return ok;
    }

    /**
     * Read the clipboard as UTF-16 text ({@code CF_UNICODETEXT}); returns empty
     * string if the clipboard has no text.  Frees the returned handle.
     */
    public static String getText() {
        if (!Win32.INSTANCE.OpenClipboard(null)) {
            throw new IllegalStateException("Не удалось открыть буфер обмена (занят другим процессом)");
        }
        try {
            Pointer hMem = Win32.INSTANCE.GetClipboardData(Win32.CF_UNICODETEXT);
            if (hMem == null || hMem == Pointer.NULL) {
                return "";
            }
            Pointer locked = Kernel32Bridge.globalLock(hMem);
            if (locked == null || locked == Pointer.NULL) {
                return "";
            }
            try {
                int size = Kernel32Bridge.globalSize(hMem);
                if (size <= 0) {
                    return "";
                }
                int maxChars = Math.min(size / 2, 65536);
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < maxChars; i++) {
                    char c = (char) locked.getShort((long) i * 2);
                    if (c == '\0') {
                        break;
                    }
                    sb.append(c);
                }
                return sb.toString();
            } finally {
                Kernel32Bridge.globalUnlock(hMem);
            }
        } finally {
            Win32.INSTANCE.CloseClipboard();
        }
    }

    /**
     * Paste the clipboard text into the currently focused control (Ctrl+V).  The
     * target must be the active/foreground window; call
     * {@code Mouse.waitForeground(...)} / {@code WinWindow.goToThisWindow()} before.
     */
    public static void paste() {
        WinKey.ctrl(WinKey.VK_V);
    }

    /** Get current clipboard text; convenience alias of {@link #getText()}. */
    public static String text() {
        return getText();
    }
}
