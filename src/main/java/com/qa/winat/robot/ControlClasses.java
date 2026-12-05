package com.qa.winat.robot;

import com.qa.winat.driver.WinWindow;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Registry of the known Win32 control classes that show up in the tested
 * desktop applications (native Windows EDI/Combo/List plus the Lazarus/"LCL"
 * and Delphi/"T*" classes the framework targets).
 *
 * <p>These are the classes seen in the real app tree (see
 * {@code ScreenNavigatorExampleTest}):
 * <ul>
 *   <li>{@link #EDIT} — plain text input;</li>
 *   <li>{@link #COMBOBOX} — drop-down selector;</li>
 *   <li>{@link #LISTVIEW} — grid rows / list (e.g. {@code SysListView32});</li>
 *   <li>and their Lazarus/Delphi equivalents ({@code LCLComboBox},
 *       {@code TEdit}, {@code LCLComponent}, ...).</li>
 * </ul>
 *
 * <p>It exists so that "find the control near a label" (see
 * {@link ScreenNavigator#controlNearLabel(WinWindow, String, ScreenNavigator.Direction)})
 * can work WITHOUT the caller naming a single class: we classify a real HWND as
 * "input-like" when its class is one of the known input/editable classes, and
 * we otherwise treat it as a generic control.
 */
public final class ControlClasses {

    // ----- well-known Win32 classes --------------------------------------

    public static final String EDIT = "Edit";
    public static final String COMBOBOX = "ComboBox";
    public static final String LISTBOX = "ListBox";
    public static final String BUTTON = "Button";
    public static final String STATIC = "Static";
    public static final String CHECKBOX = "CheckBox";
    public static final String RADIOBUTTON = "RadioButton";
    public static final String SCROLLBAR = "ScrollBar";
    public static final String LISTVIEW = "SysListView32";
    public static final String TREEVIEW = "SysTreeView32";
    public static final String TABCONTROL = "SysTabControl32";
    public static final String HEADER = "SysHeader32";
    public static final String TRACKBAR = "msctls_trackbar32";
    public static final String PROGRESS = "msctls_progress32";
    public static final String UPDOWN = "msctls_updown32";
    public static final String RICHEDIT = "RichEdit20W";
    public static final String RICHEDIT_DP = "RichEditD2DPT";
    public static final String DATETIMEPICK = "SysDateTimePick32";
    public static final String COMBOBOXEX = "ComboBoxEx32";

    // ----- Lazarus (LCL) / Delphi (VCL) classes ----------------------------

    public static final String LCL_COMBOBOX = "LCLComboBox";
    public static final String LCL_COMPONENT = "LCLComponent";
    public static final String LCL_EDIT = "LCLEdit";
    public static final String LCL_MEMO = "LCLMemo";
    public static final String TEDIT = "TEdit";
    public static final String TMEMO = "TMemo";
    public static final String TCOMBOBOX = "TComboBox";
    public static final String TLISTBOX = "TListBox";
    public static final String TCHECKBOX = "TCheckBox";
    public static final String TRADIOBUTTON = "TRadioButton";
    public static final String TDBEDIT = "TDBEdit";
    public static final String TDBCOMBO = "TDBComboBox";
    public static final String TDBLOOKUPCOMBO = "TDBLookupComboBox";
    public static final String TDBNAVIGATOR = "TDBNavigator";
    public static final String TGRID = "TGrid";
    public static final String TDBGRID = "TDBGrid";
    public static final String STRINGGRID = "TStringGrid";
    public static final String TMASKEDIT = "TMaskEdit";
    public static final String TSPINEDIT = "TSpinEdit";

    /** All known control class names (for documentation / diagnostics). */
    public static final Set<String> KNOWN = new LinkedHashSet<>(java.util.Arrays.asList(
            EDIT, COMBOBOX, LISTBOX, BUTTON, STATIC, CHECKBOX, RADIOBUTTON, SCROLLBAR,
            LISTVIEW, TREEVIEW, TABCONTROL, HEADER, TRACKBAR, PROGRESS, UPDOWN,
            RICHEDIT, RICHEDIT_DP, DATETIMEPICK, COMBOBOXEX,
            LCL_COMBOBOX, LCL_COMPONENT, LCL_EDIT, LCL_MEMO,
            TEDIT, TMEMO, TCOMBOBOX, TLISTBOX, TCHECKBOX, TRADIOBUTTON, TDBEDIT,
            TDBCOMBO, TDBLOOKUPCOMBO, TDBNAVIGATOR, TGRID, TDBGRID, STRINGGRID,
            TMASKEDIT, TSPINEDIT));

    /** Classes that read/type text (true "editable" inputs). */
    private static final Set<String> EDIT_TYPES = Set.of(
            EDIT, RICHEDIT, RICHEDIT_DP, LCL_EDIT, TEDIT, TMEMO, LCL_MEMO,
            TDBEDIT, TMASKEDIT, TSPINEDIT);

    /** Classes that offer a drop-down selection (combo boxes). */
    private static final Set<String> COMBO_TYPES = Set.of(
            COMBOBOX, COMBOBOXEX, LCL_COMBOBOX, TCOMBOBOX, TDBCOMBO, TDBLOOKUPCOMBO);

    /** Classes that present a list (including grid rows). */
    private static final Set<String> LIST_TYPES = Set.of(
            LISTBOX, LISTVIEW, TLISTBOX);

    /** Classes that look like an interactive “input” to a user (text, combo, list, spin). */
    private static final Set<String> INPUT_TYPES;

    static {
        Set<String> all = new LinkedHashSet<>();
        all.addAll(EDIT_TYPES);
        all.addAll(COMBO_TYPES);
        all.addAll(LIST_TYPES);
        all.add(UPDOWN);
        all.add(DATETIMEPICK);
        INPUT_TYPES = all;
    }

    private ControlClasses() {
    }

    /**
     * True when {@code className} is one of the known editable/input classes
     * (text field, combo box, list, spin, date-time picker).  Used to pick the
     * “right” control near a label without the caller naming a class.
     */
    public static boolean isInputClass(String className) {
        if (className == null) {
            return false;
        }
        return INPUT_TYPES.contains(normalize(className));
    }

    /** True when the given real window is an editable/input control. */
    public static boolean isInput(WinWindow w) {
        return w != null && isInputClass(w.className());
    }

    /** True when the given real window is a plain static label (non-interactive). */
    public static boolean isLabel(WinWindow w) {
        return w != null && STATIC.equalsIgnoreCase(w.className());
    }

    /**
     * A predicate for “any real control that is NOT a static label” — used by
     * {@link ScreenNavigator#controlNearLabel} to return the nearest genuinely
     * interactive neighbour of a label.
     */
    public static boolean isNotStatic(WinWindow w) {
        return w != null && !isLabel(w);
    }

    /** True when the class name was recognized as a known control at all. */
    public static boolean isKnownControl(String className) {
        return className != null && KNOWN.contains(normalize(className));
    }

    private static String normalize(String className) {
        String c = className.trim();
        // Some frameworks (Lazarus/Delphi) suffix the class with an index, e.g. "TEdit".
        int dot = c.indexOf('.');
        if (dot > 0) {
            c = c.substring(0, dot);
        }
        // Case-insensitive compare, but preserve the original string.
        return c;
    }

    /** Best-effort human name for a className (for logs). */
    public static String describe(String className) {
        if (className == null) {
            return "null";
        }
        String n = normalize(className);
        if (EDIT_TYPES.contains(n)) {
            return "edit";
        }
        if (COMBO_TYPES.contains(n)) {
            return "combo";
        }
        if (LIST_TYPES.contains(n)) {
            return "list";
        }
        if (BUTTON.equalsIgnoreCase(n) || TCHECKBOX.equalsIgnoreCase(n)
                || TRADIOBUTTON.equalsIgnoreCase(n)) {
            return "button";
        }
        if (n.isEmpty()) {
            return "";
        }
        return n.toLowerCase(Locale.ROOT);
    }
}
