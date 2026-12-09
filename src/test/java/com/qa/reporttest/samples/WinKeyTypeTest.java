package com.qa.reporttest.samples;

import com.qa.winat.driver.Win32;
import com.qa.winat.driver.WinKey;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Детерминированная проверка технологии ввода текста через {@code SendInput} с
 * {@code KEYEVENTF_UNICODE} (см. {@link WinKey#type(String)}).
 *
 * <p>Причина появления бага «вводится только -01 вместо WelcomeWelcome-01»:
 * прежняя реализация {@code type()} использовала устаревший {@code keybd_event},
 * который доставляет события только в FOREGROUND-окно и молча теряет нажатия,
 * пока целевой контрол ещё не получил фокус.  Мы перешли на {@code SendInput}
 * + {@code KEYEVENTF_UNICODE}: ввод не зависит от раскладки/модификаторов и
 * код-юниты идут как есть.  Этот тест проверяет сам генератор событий.
 *
 * <p><b>Размер структуры.</b> Нативный {@code INPUT} на 64-битной Windows имеет
 * размер 40 байт; {@code SendInput} требует {@code cbSize == sizeof(INPUT)},
 * поэтому {@link Win32.INPUT#size()} обязан быть 40, иначе события отклоняются.
 */
class WinKeyTypeTest {

    @Test
    @DisplayName("INPUT для SendInput на x64 имеет нативный размер 40 байт")
    void inputStructHasNativeSize() {
        Win32.INPUT in = new Win32.INPUT(Win32.INPUT_KEYBOARD,
                new Win32.KEYBDINPUT((short) 0, (short) 'A', Win32.KEYEVENTF_UNICODE));
        // Нативный sizeof(INPUT) == 40 байт на 64-бит Windows. Если меньше,
        // SendInput вернёт 0 и ввод молча не доходит.
        assertEquals(40, in.size(), "sizeof(INPUT) должен быть 40 (x64)");
    }

    @Test
    @DisplayName("buildEvents не теряет ни один символ и создаёт KEYDOWN+KEYUP на каждый")
    void typeBuildsOneDownUpPerChar() {
        String value = "WelcomeWelcome-01";
        List<Win32.INPUT> events = WinKey.buildEvents(value);

        // На каждый символ — ровно по паре (KEYDOWN, KEYUP).
        assertEquals(value.length() * 2, events.size(),
                "каждый символ должен породить ровно KEYDOWN+KEYUP (нет потерь)");

        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            Win32.INPUT down = events.get(i * 2);
            Win32.INPUT up = events.get(i * 2 + 1);

            assertEquals(Win32.INPUT_KEYBOARD, down.type, "событие должно быть keyboard");
            assertEquals((short) ch, down.ki.wScan, "UNICODE-код символа должен идти в wScan");
            assertEquals(Win32.KEYEVENTF_UNICODE, down.ki.dwFlags,
                    "KEYDOWN должен иметь KEYEVENTF_UNICODE");

            assertEquals((short) ch, up.ki.wScan,
                    "KEYUP должен нести тот же код-юнит " + ch);
            assertEquals(Win32.KEYEVENTF_UNICODE | Win32.KEYEVENTF_KEYUP, up.ki.dwFlags,
                    "KEYUP должен иметь KEYEVENTF_UNICODE|KEYEVENTF_KEYUP");
        }
    }

    @Test
    @DisplayName("buildEvents сохраняет порядок и кириллицу, пустая строка пуста")
    void typePreservesOrderAndCyrillic() {
        String value = "Привет-01";
        List<Win32.INPUT> events = WinKey.buildEvents(value);
        assertEquals(value.length() * 2, events.size());

        // Порядок символов сохраняется.
        for (int i = 0; i < value.length(); i++) {
            assertEquals((short) value.charAt(i), events.get(i * 2).ki.wScan, "позиция " + i);
        }

        assertEquals(0, WinKey.buildEvents("").size(), "пустая строка даёт 0 событий");
        assertEquals(0, WinKey.buildEvents(null).size(), "null даёт 0 событий");
    }

    @Test
    @DisplayName("KEYDOWN и KEYUP идут попарно (Down_Up_Down_Up, не сбиваются в бурст)")
    void typeSendsDownAndUpInOrder() {
        String value = "AB";
        List<Win32.INPUT> events = WinKey.buildEvents(value);
        assertEquals(4, events.size());

        // A down, A up, B down, B up.
        assertTrue((events.get(0).ki.dwFlags & Win32.KEYEVENTF_KEYUP) == 0, "A down");
        assertTrue((events.get(1).ki.dwFlags & Win32.KEYEVENTF_KEYUP) != 0, "A up");
        assertTrue((events.get(2).ki.dwFlags & Win32.KEYEVENTF_KEYUP) == 0, "B down");
        assertTrue((events.get(3).ki.dwFlags & Win32.KEYEVENTF_KEYUP) != 0, "B up");
    }
}
