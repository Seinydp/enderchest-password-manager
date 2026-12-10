package ru.securevault.exception;

/**
 * Запись не найдена или принадлежит другому пользователю.
 *
 * <p>Используется, чтобы не раскрывать существование чужих записей: для
 * постороннего пользователя запись «не существует».</p>
 */
public class EntityNotFoundException extends SecureVaultException {

    private static final long serialVersionUID = 1L;

    /**
     * @param message описание ошибки
     */
    public EntityNotFoundException(String message) {
        super(message);
    }
}
