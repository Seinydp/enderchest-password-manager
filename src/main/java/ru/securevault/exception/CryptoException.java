package ru.securevault.exception;

/**
 * Ошибка криптографической операции: повреждённые данные, неверный ключ,
 * неподдерживаемый алгоритм.
 */
public class CryptoException extends SecureVaultException {

    private static final long serialVersionUID = 1L;

    /**
     * @param message описание ошибки
     */
    public CryptoException(String message) {
        super(message);
    }

    /**
     * @param message описание ошибки
     * @param cause   первопричина
     */
    public CryptoException(String message, Throwable cause) {
        super(message, cause);
    }
}
