package ru.securevault.model;

import java.time.Instant;
import java.util.Objects;

/**
 * Запись хранилища паролей.
 *
 * <p>Поле {@code passwordData} содержит секрет в защищённом виде согласно
 * {@link StorageMode}: шифротекст в Base64, хеш или открытый текст. Открытый
 * пароль никогда не попадает в модель — расшифрование выполняется по запросу
 * в {@code VaultService}.</p>
 *
 * <p>Класс неизменяем; изменение записи выполняется методами {@code with...},
 * возвращающими новую копию.</p>
 */
public final class VaultEntry {

    private final long id;
    private final long userId;
    private final String serviceName;
    private final String login;
    private final String passwordData;
    private final String websiteUrl;
    private final String notes;
    private final StorageMode storageMode;
    private final String salt;
    private final String nonce;
    private final Instant createdAt;
    private final Instant updatedAt;

    /**
     * Создаёт запись хранилища.
     *
     * @param id           идентификатор (0 для ещё не сохранённой записи)
     * @param userId       владелец записи
     * @param serviceName  название сервиса
     * @param login        логин на сервисе
     * @param passwordData секрет в защищённом виде
     * @param websiteUrl   адрес сайта (может быть {@code null})
     * @param notes        комментарий (может быть {@code null})
     * @param storageMode  режим хранения
     * @param salt         соль в Base64 для режимов с хешированием/Фейстелем
     * @param nonce        nonce в Base64 для AES-GCM
     * @param createdAt    дата создания
     * @param updatedAt    дата последнего изменения
     */
    public VaultEntry(long id,
                      long userId,
                      String serviceName,
                      String login,
                      String passwordData,
                      String websiteUrl,
                      String notes,
                      StorageMode storageMode,
                      String salt,
                      String nonce,
                      Instant createdAt,
                      Instant updatedAt) {
        this.id = id;
        this.userId = userId;
        this.serviceName = Objects.requireNonNull(serviceName, "serviceName не должен быть null");
        this.login = Objects.requireNonNull(login, "login не должен быть null");
        this.passwordData = Objects.requireNonNull(passwordData, "passwordData не должен быть null");
        this.websiteUrl = websiteUrl;
        this.notes = notes;
        this.storageMode = Objects.requireNonNull(storageMode, "storageMode не должен быть null");
        this.salt = salt;
        this.nonce = nonce;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt не должен быть null");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt не должен быть null");
    }

    /** @return идентификатор записи */
    public long getId() {
        return id;
    }

    /** @return идентификатор владельца записи */
    public long getUserId() {
        return userId;
    }

    /** @return название сервиса */
    public String getServiceName() {
        return serviceName;
    }

    /** @return логин на сервисе */
    public String getLogin() {
        return login;
    }

    /** @return секрет в защищённом виде */
    public String getPasswordData() {
        return passwordData;
    }

    /** @return адрес сайта или {@code null} */
    public String getWebsiteUrl() {
        return websiteUrl;
    }

    /** @return комментарий или {@code null} */
    public String getNotes() {
        return notes;
    }

    /** @return режим хранения секрета */
    public StorageMode getStorageMode() {
        return storageMode;
    }

    /** @return соль в Base64 или {@code null} */
    public String getSalt() {
        return salt;
    }

    /** @return nonce в Base64 или {@code null} */
    public String getNonce() {
        return nonce;
    }

    /** @return дата создания записи */
    public Instant getCreatedAt() {
        return createdAt;
    }

    /** @return дата последнего изменения */
    public Instant getUpdatedAt() {
        return updatedAt;
    }

    /**
     * @param newId идентификатор, присвоенный базой данных
     * @return копия записи с новым идентификатором
     */
    public VaultEntry withId(long newId) {
        return new VaultEntry(newId, userId, serviceName, login, passwordData, websiteUrl, notes,
                storageMode, salt, nonce, createdAt, updatedAt);
    }

    /**
     * Заменяет редактируемые пользователем поля.
     *
     * @param newServiceName новое название сервиса
     * @param newLogin       новый логин
     * @param newWebsiteUrl  новый адрес сайта
     * @param newNotes       новый комментарий
     * @return копия записи с обновлёнными полями
     */
    public VaultEntry withDetails(String newServiceName, String newLogin, String newWebsiteUrl, String newNotes) {
        return new VaultEntry(id, userId, newServiceName, newLogin, passwordData, newWebsiteUrl, newNotes,
                storageMode, salt, nonce, createdAt, updatedAt);
    }

    /**
     * Заменяет защищённое представление секрета и режим хранения.
     *
     * @param newMode         новый режим хранения
     * @param newPasswordData новое защищённое представление
     * @param newSalt         новая соль
     * @param newNonce        новый nonce
     * @return копия записи с новым секретом
     */
    public VaultEntry withProtectedData(StorageMode newMode, String newPasswordData, String newSalt, String newNonce) {
        return new VaultEntry(id, userId, serviceName, login, newPasswordData, websiteUrl, notes,
                newMode, newSalt, newNonce, createdAt, updatedAt);
    }

    /**
     * @param newUpdatedAt отметка времени изменения
     * @return копия записи с новой датой изменения
     */
    public VaultEntry withUpdatedAt(Instant newUpdatedAt) {
        return new VaultEntry(id, userId, serviceName, login, passwordData, websiteUrl, notes,
                storageMode, salt, nonce, createdAt, newUpdatedAt);
    }

    /**
     * Сравнивает записи по всем полям, включая защищённое представление секрета.
     *
     * @param other объект для сравнения
     * @return {@code true}, если все поля совпадают
     */
    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof VaultEntry entry)) {
            return false;
        }
        return id == entry.id
                && userId == entry.userId
                && serviceName.equals(entry.serviceName)
                && login.equals(entry.login)
                && passwordData.equals(entry.passwordData)
                && Objects.equals(websiteUrl, entry.websiteUrl)
                && Objects.equals(notes, entry.notes)
                && storageMode == entry.storageMode
                && Objects.equals(salt, entry.salt)
                && Objects.equals(nonce, entry.nonce)
                && createdAt.equals(entry.createdAt)
                && updatedAt.equals(entry.updatedAt);
    }

    /**
     * Считает хеш по тем же полям, что участвуют в {@link #equals(Object)}.
     *
     * @return хеш-код записи
     */
    @Override
    public int hashCode() {
        return Objects.hash(id, userId, serviceName, login, passwordData, websiteUrl, notes,
                storageMode, salt, nonce, createdAt, updatedAt);
    }

    /**
     * Не выводит {@code passwordData}, чтобы секрет не попал в журнал.
     *
     * @return краткое описание записи
     */
    @Override
    public String toString() {
        return "VaultEntry{id=" + id + ", userId=" + userId + ", service='" + serviceName
                + "', login='" + login + "', mode=" + storageMode.getCode() + '}';
    }
}
