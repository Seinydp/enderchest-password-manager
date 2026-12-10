package ru.securevault.model;

import java.time.Instant;
import java.util.Objects;

/**
 * Учётная запись пользователя.
 *
 * <p>Мастер-пароль в модели отсутствует: хранятся только его производные —
 * PBKDF2-хеш {@code passwordHash} и индивидуальная случайная соль
 * {@code passwordSalt}. Оба значения закодированы в Base64.</p>
 *
 * @param id           идентификатор в базе данных
 * @param username     логин (уникален без учёта регистра)
 * @param passwordHash PBKDF2-хеш мастер-пароля в Base64
 * @param passwordSalt индивидуальная соль в Base64
 * @param createdAt    момент регистрации
 */
public record User(long id, String username, String passwordHash, String passwordSalt, Instant createdAt) {

    /**
     * Проверяет обязательные поля записи.
     */
    public User {
        Objects.requireNonNull(username, "username не должен быть null");
        Objects.requireNonNull(passwordHash, "passwordHash не должен быть null");
        Objects.requireNonNull(passwordSalt, "passwordSalt не должен быть null");
        Objects.requireNonNull(createdAt, "createdAt не должен быть null");
    }

    /**
     * Не выводит хеш и соль, чтобы случайно не попасть в журнал.
     *
     * @return краткое описание учётной записи
     */
    @Override
    public String toString() {
        return "User{id=" + id + ", username='" + username + "', createdAt=" + createdAt + '}';
    }
}
