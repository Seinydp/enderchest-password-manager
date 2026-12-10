package ru.securevault.exception;

/**
 * Попытка зарегистрировать логин, который уже занят.
 */
public class DuplicateUsernameException extends SecureVaultException {

    private static final long serialVersionUID = 1L;

    /**
     * @param username занятый логин
     */
    public DuplicateUsernameException(String username) {
        super("Логин «" + username + "» уже используется. Выберите другой.");
    }
}
