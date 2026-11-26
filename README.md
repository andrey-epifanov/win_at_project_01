# win-at-robot

UI automation library for driving native **Win32** applications (Windows Forms /
Delphi / Lazarus / classic Win32 windows) the way Playwright drives a browser.
It is screenshot-driven and OCR-capable (Tesseract via Tess4J), so it can locate
elements that have no separate HWND (custom-drawn menu, toolbar buttons, grid
rows) by their visible text or by a reference image.

The project is generic — it does **not** know about any particular app.  The same
API lets you automate any Win32 window.

---

## Packages

| Package | What it is |
|---|---|
| `com.qa.winat.driver` | Low-level, Playwright-like Win32 toolkit: `WinDriver`, `WinProcess`, `WinWindow`, `By`, `Locator`, `WinKey`, `WinException`.  Generic Win32 access (launch app, find window/control, click, type, screenshot). |
| `com.qa.winat.robot` | Higher-level screenshot navigation: `OcrDriver` (OCR), `ScreenNavigator`, `ScreenDriver`, `WinElement`, `Waiting`, `TemplateMatcher`, `Screenshot`, `Mouse`, `NativeWindow`.  Locates by text/image and acts on screen coordinates, with or without a specific window handle. |

Both packages are bundled into a single jar; you can use them independently.

---

## Dependencies

- Java 17+ (`maven.compiler.release = 17`)
- **JNA** + **jna-platform** — native Win32 access (`user32`, `gdi32`)
- **Tess4J 5.11.0** — OCR (bundles the Tesseract native for Windows; no system install)
- **Lombok** — compile-time only (`provided`)
- **JUnit Jupiter** — `test` scope only

Spring Boot is **optional** (`<optional>true</optional>`): it is needed only for
the ReportSearch-specific driver and its tests.  If you use only the core
`com.qa.winat.driver` / `com.qa.winat.robot` classes, Spring is not pulled in.

---

## Build the library (jar)

From the project root (`win_at_project_01`):

```bash
mvn clean package -DskipTests
```

You get **`target/win-at-robot-1.0.0.jar`** — a plain library jar (not an
executable Spring Boot fat-jar).  It contains:

- `com.qa.winat.driver.*` — generic Win32 toolkit
- `com.qa.winat.robot.*` — screenshot/OCR navigation
- `tessdata/{eng,osd,rus}.traineddata` — bundled OCR data (loaded from the
  classpath at runtime, independent of the working directory)

To also run the tests locally (needs a Windows session / the target app):

```bash
mvn test
```

The pure unit tests (`WaitingTest`, `WinElementTest`, `ScreenNavigatorTest`)
run without any GUI; the live tests (`ScreenDriverTest`, `ScreenNavigatorExampleTest`,
`ScreenshotReportScenarioTest`) launch a real app and need an interactive desktop.

### Install into the local Maven repo

```bash
mvn install -DskipTests
```

### Use as a dependency in another project

```xml
<dependency>
  <groupId>com.qa</groupId>
  <artifactId>win-at-robot</artifactId>
  <version>1.0.0</version>
</dependency>
```

Transitive runtime deps that come along: `jna`, `jna-platform`, `tess4j`.  Spring
is pulled in only if you touch the ReportSearch-specific classes.

---

## Example: screenshot-driven navigation (no window handle)

```java
import com.qa...;   // actual runtime packages: com.qa.winat.driver / com.qa.winat.robot

ScreenDriver screen = new ScreenDriver(new OcrDriver());
WinElement label = screen.findText("Сокращение", someScreenRegion);
if (label != null) {
    label.click();               // click the CENTER by default
    label.click(WinElement.ClickPart.LEFT);   // left edge +10px
    screen.type("nrb_Pasp1trp");
}
```

### Click into a specific part of an element

`WinElement.click()` / `doubleClick()` use the **center** by default.  You can
pick a horizontal part via `ClickPart` (vertical is always the middle):

| Part | X |
|---|---|
| `LEFT` | left edge + 10px |
| `CENTER` | horizontal center |
| `RIGHT` | right edge − 10px |

```java
el.click(WinElement.ClickPart.LEFT);
el.click(WinElement.ClickPart.CENTER);
el.click(WinElement.ClickPart.RIGHT);
el.doubleClick(WinElement.ClickPart.RIGHT);
```

### Wait for an element to appear

```java
WinElement e = Waiting.waitForText(screen, "Сокращение", region, 15_000);
// returns the element, or null if it did not appear in time
```

---

## Low-level Win32 toolkit (`com.qa.winat.driver`)

### Launch an app and find a window

```java
WinProcess app = WinDriver.launch(exePath, workDir);
WinWindow main = app.mainWindow(By.title("My App"), 10_000);   // wait up to 10s
```

### Address child controls

```java
WinWindow edit = main.child(By.className("Edit"));
WinWindow ok   = main.child(By.text("OK"));
WinWindow folder = main.child(By.className("Edit").nth(1));
```

### Lazy locator (resolves each time you act)

```java
main.locator(By.className("Edit").nth(1)).fill("hello");
main.locator(By.text("OK")).click();
int count = main.locator(By.className("Button")).count();
```

### Type into an Edit control

```java
main.locator(By.className("Edit")).fill("C:\\data\\reports");
System.out.println(main.locator(By.className("Edit")).value());
```

### Screenshot

```java
main.screenshot(Path.of("shots"), "main.png");
```

### Cleanup

```java
app.terminate();   // or try-with-resources (WinProcess implements AutoCloseable)
```

### Selectors (By)

- `By.className("Edit")` — Win32 window class (`GetClassNameW`)
- `By.text("OK")` / `By.title("...")` — exact control text / window title
- `By.textContains("xml")` — substring match
- `.nth(n)` — pick the n-th matching sibling (default 0)

Simple string forms for `locator(String)`:

- `"#Edit"` → class name
- `"text=OK"` → exact text
- `"title=..."` → exact title

### Keyboard / control keys (WinKey)

Send control keys (Enter, Delete, Tab, Escape, Backspace, arrows, F1..F12) to a
focused control.  `keybd_event` targets the FOREGROUND window, so call
`goToThisWindow()` (or `clickFocus()`) first to bring the window to front.

```java
main.goToThisWindow();
folder.enter();            // VK_RETURN
folder.tab();              // VK_TAB
folder.escape();           // VK_ESCAPE
folder.arrow(WinKey.VK_DOWN);
WinKey.chord(WinKey.VK_CONTROL, WinKey.VK_RETURN);  // Ctrl+Enter
```

Relevant VK constants live in `WinKey`: `VK_BACK, VK_TAB, VK_RETURN, VK_ESCAPE,
VK_SPACE, VK_END, VK_HOME, VK_LEFT, VK_UP, VK_RIGHT, VK_DOWN, VK_DELETE, VK_SHIFT,
VK_CONTROL, VK_MENU`.

### Checkboxes

```java
WinWindow cb = main.child(By.text("Enable logging"));
cb.isCheckBox();          // true if checkbox
cb.isChecked();           // true if checked
cb.checkState();          // BST_CHECKED / BST_INDETERMINATE / BST_UNCHECKED
cb.setChecked(true);      // click if not already checked (fires OnClick)
cb.setCheck(true);        // set state without firing OnClick
cb.click();               // plain click
```

### Checkboxes inside a table / TCheckListBox

A checkbox in a grid cell is still a Win32 `Button` control — treat it exactly
like a standalone checkbox.  For a Lazarus **TCheckListBox** the rows are list
items carrying a check flag:

```java
WinWindow table = main.child(By.className("LCLCheckListBox"));
table.itemCount();
table.itemTexts();
table.itemCheckState(0);
table.isItemChecked(0);
table.setItemChecked(0, true);
table.clickItemCheck(0);
```

> Note: `LCLCheckListBox` stores its row-check flags internally; the standard
> `LB_GETCHECK`/`LB_SETCHECK` helpers may not reflect the widget's own state.

### Menus

A menu bar is not a child window.  Read it from the window's menu bar:

```java
main.hasMenu();              // true if the window has a menu bar
main.menuItems();            // top-level item texts
```

---

## Notes / gotchas

- **Typing** uses `SendMessage(WM_CHAR)` (not `keybd_event`) so it works from a
  background JVM and updates the control's `OnChange`.
- **Reading Edit text** uses `SendMessage(WM_GETTEXT)`, not `GetWindowText`
  (avoids a cached value cross-process).
- **Clicking** uses `SendMessageTimeoutW(BM_CLICK)` so a busy UI thread never
  hangs the caller.
- **Screenshots** use `PrintWindow` + `GetDIBits` because `java.awt.Robot` may
  be denied in a non-interactive (forked/CI) session.
- Always scope to the correct PID: `WinProcess` filters top-level windows by its
  own PID, so you won't pick up a stray window from a duplicate instance.
