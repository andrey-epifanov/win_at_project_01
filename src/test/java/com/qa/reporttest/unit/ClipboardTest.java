package com.qa.reporttest.unit;

import com.qa.winat.driver.Clipboard;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Детерминированный тест буфера обмена: setText/getText круговая проверка.
 * Перед прогоном в реальный буфер положится/восстановится текст — тест
 * восстанавливает исходное содержимое в finally.
 */
class ClipboardTest {

    @Test
    @DisplayName("Clipboard.setText + getText: латиница и кириллица сохраняются")
    void roundtripLatinAndCyrillic() {
        String before = Clipboard.getText();
        try {
            String value = "Привет world — 123!\n\u0414\u0430";
            assertTrue(Clipboard.setText(value), "setText должен вернуть true");
            assertEquals(value, Clipboard.getText(), "getText должен вернуть вставленный текст");

            Clipboard.setText("");
            assertEquals("", Clipboard.getText(), "пустая строка -> пусто");
        } finally {
            if (before != null && !before.isEmpty()) {
                Clipboard.setText(before);
            }
        }
    }
}
