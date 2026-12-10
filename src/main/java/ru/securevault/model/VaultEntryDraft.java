package ru.securevault.model;

import java.util.Objects;

/**
 * Данные формы записи, вводимые пользователем.
 *
 * <p>Это транспортный объект между интерфейсом и сервисом: он содержит пароль
 * в открытом виде, но живёт только внутри одного вызова
 * {@code VaultService.create/update} и никогда не сохраняется.</p>
 *
 * @param serviceName название сервиса
 * @param login       логин на сервисе
 * @param password    новый пароль в открытом виде; {@code null} при редактировании
 *                    означает «оставить прежний секрет»
 * @param websiteUrl  адрес сайта (может быть пустым)
 * @param notes       комментарий (может быть пустым)
 * @param storageMode выбранный режим хранения
 */
public record VaultEntryDraft(String serviceName,
                              String login,
                              String password,
                              String websiteUrl,
                              String notes,
                              StorageMode storageMode) {

    /**
     * Проверяет обязательные поля.
     */
    public VaultEntryDraft {
        Objects.requireNonNull(serviceName, "serviceName не должен быть null");
        Objects.requireNonNull(login, "login не должен быть null");
        Objects.requireNonNull(storageMode, "storageMode не должен быть null");
    }

    /**
     * @return {@code true}, если пользователь ввёл новый пароль
     */
    public boolean hasPassword() {
        return password != null && !password.isEmpty();
    }

    /**
     * Маскирует пароль при выводе объекта в журнал или отладочное сообщение.
     *
     * @return описание без секрета
     */
    @Override
    public String toString() {
        return "VaultEntryDraft{serviceName='" + serviceName + "', login='" + login
                + "', password=" + (hasPassword() ? "***" : "null")
                + ", websiteUrl='" + websiteUrl + "', storageMode=" + storageMode.getCode() + '}';
    }
}
