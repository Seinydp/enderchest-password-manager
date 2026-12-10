package ru.securevault.exception;

/**
 * Базовое проверяемое-во-время-выполнения исключение приложения.
 *
 * <p>Все прикладные ошибки наследуются от этого класса, чтобы слой
 * представления мог единообразно перехватывать их и показывать пользователю
 * понятное сообщение, не раскрывая внутренние детали реализации.</p>
 */
public class SecureVaultException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * @param message описание ошибки для пользователя
     */
    public SecureVaultException(String message) {
        super(message);
    }

    /**
     * @param message описание ошибки для пользователя
     * @param cause   первопричина
     */
    public SecureVaultException(String message, Throwable cause) {
        super(message, cause);
    }
}
