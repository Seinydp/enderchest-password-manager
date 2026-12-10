package ru.securevault.util;

import javafx.animation.PauseTransition;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.util.Duration;

/**
 * Работа с системным буфером обмена.
 *
 * <p>Скопированный пароль автоматически удаляется из буфера через заданный
 * интервал: если пользователь успел заменить содержимое, буфер не очищается,
 * чтобы не уничтожить чужие данные.</p>
 */
public final class ClipboardUtil {

    private static PauseTransition clearTimer;

    /**
     * Закрытый конструктор: класс утилитный, экземпляры не создаются.
     */
    private ClipboardUtil() {
    }

    /**
     * Копирует текст и планирует очистку буфера.
     *
     * @param text              текст для копирования
     * @param clearAfterSeconds задержка очистки в секундах (&lt;= 0 — не очищать)
     * @return {@code true}, если текст был скопирован
     */
    public static boolean copy(String text, int clearAfterSeconds) {
        if (text == null || text.isEmpty()) {
            return false;
        }
        ClipboardContent content = new ClipboardContent();
        content.putString(text);
        Clipboard.getSystemClipboard().setContent(content);

        if (clearTimer != null) {
            clearTimer.stop();
            clearTimer = null;
        }
        if (clearAfterSeconds > 0) {
            clearTimer = new PauseTransition(Duration.seconds(clearAfterSeconds));
            clearTimer.setOnFinished(event -> {
                Clipboard clipboard = Clipboard.getSystemClipboard();
                if (text.equals(clipboard.getString())) {
                    clipboard.clear();
                }
            });
            clearTimer.play();
        }
        return true;
    }
}
