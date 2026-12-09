package com.qa.winat.driver;

import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.win32.StdCallLibrary;

/**
 * Internal holder for kernel32 calls: thread id + global-memory functions
 * needed to put UTF-16 text into the Windows clipboard.
 */
final class Kernel32Bridge {

    private Kernel32Bridge() {
    }

    /** Minimal kernel32 mapping for global memory (clipboard data). */
    private interface Kernel32Native extends StdCallLibrary {
        Kernel32Native INSTANCE = Native.load("kernel32", Kernel32Native.class);

        Pointer GlobalAlloc(int uFlags, long dwBytes);
        Pointer GlobalLock(Pointer hMem);
        boolean GlobalUnlock(Pointer hMem);
        int     GlobalSize(Pointer hMem);
        Pointer GlobalFree(Pointer hMem);
    }

    static long currentThreadId() {
        return com.sun.jna.platform.win32.Kernel32.INSTANCE.GetCurrentThreadId();
    }

    /** Allocate movable, zero-initialised global memory (clipboard-compatible). */
    static Pointer globalAlloc(int flags, long bytes) {
        return Kernel32Native.INSTANCE.GlobalAlloc(flags, bytes);
    }

    static Pointer globalLock(Pointer hMem) {
        return Kernel32Native.INSTANCE.GlobalLock(hMem);
    }

    static boolean globalUnlock(Pointer hMem) {
        return Kernel32Native.INSTANCE.GlobalUnlock(hMem);
    }

    static void globalFree(Pointer hMem) {
        if (hMem != null && hMem != Pointer.NULL) {
            Kernel32Native.INSTANCE.GlobalFree(hMem);
        }
    }

    /** Size in bytes of the global memory block (0 if not valid). */
    static int globalSize(Pointer hMem) {
        if (hMem == null || hMem == Pointer.NULL) {
            return 0;
        }
        return Kernel32Native.INSTANCE.GlobalSize(hMem);
    }
}
