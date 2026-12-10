package ru.securevault.exception;

/**
 * Ошибка конфигурации: отсутствующий ресурс, некорректное значение параметра,
 * недоступность рабочего каталога.
 */
public class ConfigurationException extends SecureVaultException {

    private static final long serialVersionUID = 1L;

    /**
     * @param message описание ошибки
     */
    public ConfigurationException(String message) {
        super(message);
    }

    /**
     * @param message описание ошибки
     * @param cause   первопричина
     */
    public ConfigurationException(String message, Throwable cause) {
        super(message, cause);
    }
}
