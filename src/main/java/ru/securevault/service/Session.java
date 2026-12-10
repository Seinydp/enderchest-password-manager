package ru.securevault.service;

import java.time.Instant;
import java.util.Arrays;
import java.util.Objects;

import ru.securevault.exception.AuthenticationException;
import ru.securevault.model.User;

/**
 * Активная сессия пользователя.
 *
 * <p>Сессия хранит учётную запись и ключ шифрования хранилища, выведенный из
 * мастер-пароля при входе. Ключ существует только в памяти и обнуляется при
 * выходе из аккаунта или смене мастер-пароля.</p>
 */
public final class Session {

    private final User user;
    private final byte[] masterKey;
    private final Instant startedAt;
    private boolean active = true;

    /**
     * @param user      аутентифицированный пользователь
     * @param masterKey ключ шифрования хранилища
     */
    public Session(User user, byte[] masterKey) {
        this.user = Objects.requireNonNull(user, "user не должен быть null");
        this.masterKey = Objects.requireNonNull(masterKey, "masterKey не должен быть null").clone();
        if (this.masterKey.length == 0) {
            throw new IllegalArgumentException("Ключ сессии не должен быть пустым");
        }
        this.startedAt = Instant.now();
    }

    /**
     * @return учётная запись сессии
     */
    public User getUser() {
        return user;
    }

    /**
     * @return идентификатор пользователя
     */
    public long getUserId() {
        return user.id();
    }

    /**
     * Возвращает копию ключа шифрования.
     *
     * @return копия ключа
     * @throws AuthenticationException если сессия уже завершена
     */
    public byte[] getMasterKey() {
        if (!active) {
            throw new AuthenticationException("Сессия завершена. Войдите в аккаунт заново.");
        }
        return masterKey.clone();
    }

    /**
     * @return момент начала сессии
     */
    public Instant getStartedAt() {
        return startedAt;
    }

    /**
     * @return {@code true}, пока сессия активна
     */
    public boolean isActive() {
        return active;
    }

    /**
     * Завершает сессию и затирает ключ шифрования в памяти.
     */
    public void close() {
        active = false;
        Arrays.fill(masterKey, (byte) 0);
    }

    /**
     * @return логин пользователя без раскрытия секретов
     */
    @Override
    public String toString() {
        return "Session{user='" + user.username() + "', startedAt=" + startedAt + ", active=" + active + '}';
    }
}
