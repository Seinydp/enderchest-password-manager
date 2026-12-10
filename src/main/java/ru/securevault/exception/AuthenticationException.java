package ru.securevault.exception;

/**
 * Ошибка аутентификации: неверный логин или мастер-пароль.
 *
 * <p>Текст сообщения намеренно не уточняет, что именно неверно, чтобы
 * не позволять перебором определять существующие учётные записи.</p>
 */
public class AuthenticationException extends SecureVaultException {

    private static final long serialVersionUID = 1L;

    /**
     * @param message описание ошибки
     */
    public AuthenticationException(String message) {
        super(message);
    }
}
