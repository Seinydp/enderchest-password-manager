package ru.securevault.exception;

/**
 * Ошибка доступа к базе данных: нарушение ограничений, недоступность файла,
 * некорректный SQL. Первопричина всегда сохраняется в {@code cause}.
 */
public class DataAccessException extends SecureVaultException {

    private static final long serialVersionUID = 1L;

    /**
     * @param message описание ошибки
     * @param cause   исключение JDBC
     */
    public DataAccessException(String message, Throwable cause) {
        super(message, cause);
    }

    /**
     * @param message описание ошибки
     */
    public DataAccessException(String message) {
        super(message);
    }
}
