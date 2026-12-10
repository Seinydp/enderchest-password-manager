package ru.securevault.service;

import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Objects;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import ru.securevault.crypto.CryptoService;
import ru.securevault.crypto.ProtectedValue;
import ru.securevault.database.DatabaseManager;
import ru.securevault.exception.AuthenticationException;
import ru.securevault.exception.DuplicateUsernameException;
import ru.securevault.exception.EntityNotFoundException;
import ru.securevault.exception.ValidationException;
import ru.securevault.model.User;
import ru.securevault.model.VaultEntry;
import ru.securevault.repository.UserRepository;
import ru.securevault.repository.VaultRepository;

/**
 * Регистрация, вход, выход и смена мастер-пароля.
 *
 * <p>Мастер-пароль никогда не сохраняется: в базе лежат только PBKDF2-хеш и
 * случайная соль. Ключ шифрования хранилища выводится из пароля в момент входа
 * и живёт лишь в объекте {@link Session}.</p>
 */
public final class AuthService {

    private static final Logger LOG = LogManager.getLogger(AuthService.class);

    private final UserRepository userRepository;
    private final VaultRepository vaultRepository;
    private final CryptoService cryptoService;
    private final ValidationService validationService;
    private final DatabaseManager databaseManager;

    /**
     * @param userRepository    доступ к таблице пользователей
     * @param vaultRepository   доступ к записям хранилища (для смены пароля)
     * @param cryptoService     криптографические операции
     * @param validationService проверка ввода
     * @param databaseManager   менеджер транзакций
     */
    public AuthService(UserRepository userRepository,
                       VaultRepository vaultRepository,
                       CryptoService cryptoService,
                       ValidationService validationService,
                       DatabaseManager databaseManager) {
        this.userRepository = Objects.requireNonNull(userRepository, "userRepository не должен быть null");
        this.vaultRepository = Objects.requireNonNull(vaultRepository, "vaultRepository не должен быть null");
        this.cryptoService = Objects.requireNonNull(cryptoService, "cryptoService не должен быть null");
        this.validationService = Objects.requireNonNull(validationService, "validationService не должен быть null");
        this.databaseManager = Objects.requireNonNull(databaseManager, "databaseManager не должен быть null");
    }

    /**
     * Регистрирует пользователя и сразу открывает сессию.
     *
     * @param username     логин
     * @param password     мастер-пароль
     * @param confirmation подтверждение мастер-пароля
     * @return активная сессия нового пользователя
     * @throws ValidationException        если логин или пароль не соответствуют правилам
     * @throws DuplicateUsernameException если логин уже занят
     */
    public Session register(String username, char[] password, char[] confirmation) {
        validationService.validateRegistration(username, password, confirmation);
        String normalizedUsername = ValidationService.normalizeUsername(username);
        if (userRepository.existsByUsername(normalizedUsername)) {
            LOG.warn("Попытка регистрации существующего логина");
            throw new DuplicateUsernameException(normalizedUsername);
        }

        byte[] salt = cryptoService.generateSalt();
        String passwordHash = cryptoService.hashMasterPassword(password, salt);
        User user = userRepository.save(normalizedUsername, passwordHash,
                Base64.getEncoder().encodeToString(salt));
        byte[] masterKey = cryptoService.deriveMasterKey(password, salt);
        LOG.info("Зарегистрирован пользователь id={}", user.id());
        return new Session(user, masterKey);
    }

    /**
     * Выполняет вход по мастер-паролю.
     *
     * @param username логин
     * @param password мастер-пароль
     * @return активная сессия
     * @throws AuthenticationException если логин не найден или пароль неверен
     */
    public Session login(String username, char[] password) {
        if (username == null || username.isBlank() || password == null || password.length == 0) {
            throw new AuthenticationException("Введите логин и мастер-пароль.");
        }
        String normalizedUsername = ValidationService.normalizeUsername(username);
        User user = userRepository.findByUsername(normalizedUsername)
                .orElseThrow(() -> {
                    LOG.warn("Попытка входа под неизвестным логином");
                    return new AuthenticationException("Неверный логин или мастер-пароль.");
                });

        byte[] salt = Base64.getDecoder().decode(user.passwordSalt());
        if (!cryptoService.verifyMasterPassword(password, salt, user.passwordHash())) {
            LOG.warn("Неверный мастер-пароль для пользователя id={}", user.id());
            throw new AuthenticationException("Неверный логин или мастер-пароль.");
        }

        byte[] masterKey = cryptoService.deriveMasterKey(password, salt);
        LOG.info("Успешный вход пользователя id={}", user.id());
        return new Session(user, masterKey);
    }

    /**
     * Завершает сессию и затирает ключ шифрования.
     *
     * @param session завершаемая сессия (может быть {@code null})
     */
    public void logout(Session session) {
        if (session == null) {
            return;
        }
        long userId = session.getUserId();
        session.close();
        LOG.info("Выход из аккаунта пользователя id={}", userId);
    }

    /**
     * Меняет мастер-пароль и перешифровывает все записи в одной транзакции.
     *
     * <p>Новая соль генерируется случайно, поэтому даже при повторном
     * использовании пароля хеш и ключ получаются другими. Записи в режимах
     * AES-GCM и Фейстеля перешифровываются новым ключом; хеш-режимы не зависят
     * от мастер-пароля и остаются без изменений.</p>
     *
     * @param session         активная сессия
     * @param currentPassword текущий мастер-пароль
     * @param newPassword     новый мастер-пароль
     * @param confirmation    подтверждение нового мастер-пароля
     * @throws AuthenticationException если текущий пароль неверен
     * @throws ValidationException     если новый пароль не соответствует правилам
     */
    public void changeMasterPassword(Session session,
                                     char[] currentPassword,
                                     char[] newPassword,
                                     char[] confirmation) {
        requireActiveSession(session);
        validationService.validateMasterPassword(newPassword, confirmation);
        if (Arrays.equals(currentPassword, newPassword)) {
            throw new ValidationException("Новый мастер-пароль совпадает с текущим.");
        }

        User user = loadUser(session);
        verifyCurrentPassword(user, currentPassword);

        byte[] newSalt = cryptoService.generateSalt();
        byte[] oldKey = session.getMasterKey();
        byte[] newKey = cryptoService.deriveMasterKey(newPassword, newSalt);
        boolean changed = false;
        try {
            int reencrypted = storeNewCredentials(user.id(), newSalt, newPassword, oldKey, newKey);
            changed = true;
            LOG.info("Мастер-пароль изменён, перешифровано записей: {}", reencrypted);
        } finally {
            Arrays.fill(newKey, (byte) 0);
            Arrays.fill(oldKey, (byte) 0);
            if (changed) {
                session.close();
            }
        }
    }

    /**
     * Проверяет, что сессия существует и ещё активна.
     *
     * @param session проверяемая сессия
     * @throws AuthenticationException если сессия завершена или отсутствует
     */
    private static void requireActiveSession(Session session) {
        Objects.requireNonNull(session, "session не должен быть null");
        if (!session.isActive()) {
            throw new AuthenticationException("Сессия завершена. Войдите в аккаунт заново.");
        }
    }

    /**
     * Загружает учётную запись текущей сессии.
     *
     * @param session активная сессия
     * @return пользователь из базы данных
     * @throws EntityNotFoundException если запись исчезла из базы
     */
    private User loadUser(Session session) {
        return userRepository.findById(session.getUserId())
                .orElseThrow(() -> new EntityNotFoundException("Учётная запись не найдена."));
    }

    /**
     * Проверяет текущий мастер-пароль по сохранённому хешу.
     *
     * @param user            учётная запись пользователя
     * @param currentPassword введённый текущий пароль
     * @throws AuthenticationException если пароль неверен
     */
    private void verifyCurrentPassword(User user, char[] currentPassword) {
        byte[] currentSalt = Base64.getDecoder().decode(user.passwordSalt());
        if (!cryptoService.verifyMasterPassword(currentPassword, currentSalt, user.passwordHash())) {
            LOG.warn("Смена мастер-пароля: неверный текущий пароль, пользователь id={}", user.id());
            throw new AuthenticationException("Текущий мастер-пароль введён неверно.");
        }
    }

    /**
     * Записывает новые учётные данные и перешифрованные записи одной транзакцией.
     *
     * <p>Если обновление учётной записи или хотя бы одной записи хранилища не
     * удалось, транзакция откатывается целиком: пароль и данные остаются
     * в согласованном состоянии.</p>
     *
     * @param userId     идентификатор пользователя
     * @param newSalt    новая соль мастер-пароля
     * @param newPassword новый мастер-пароль
     * @param oldKey     прежний ключ сессии
     * @param newKey     новый ключ сессии
     * @return число перешифрованных записей
     */
    private int storeNewCredentials(long userId,
                                    byte[] newSalt,
                                    char[] newPassword,
                                    byte[] oldKey,
                                    byte[] newKey) {
        String newHash = cryptoService.hashMasterPassword(newPassword, newSalt);
        List<VaultEntry> reencrypted = reencryptEntries(userId, oldKey, newKey);
        String encodedSalt = Base64.getEncoder().encodeToString(newSalt);
        databaseManager.inTransaction(connection -> {
            int updated = userRepository.updateCredentials(connection, userId, newHash, encodedSalt);
            if (updated != 1) {
                throw new SQLException("Учётная запись не найдена при обновлении пароля");
            }
            vaultRepository.updateAll(connection, reencrypted);
            return null;
        });
        return reencrypted.size();
    }

    /**
     * Перешифровывает все записи пользователя новым ключом.
     *
     * @param userId идентификатор пользователя
     * @param oldKey прежний ключ сессии
     * @param newKey новый ключ сессии
     * @return записи с обновлённым защищённым представлением
     */
    private List<VaultEntry> reencryptEntries(long userId, byte[] oldKey, byte[] newKey) {
        List<VaultEntry> entries = vaultRepository.findAllByUserId(userId);
        List<VaultEntry> result = new ArrayList<>(entries.size());
        Instant now = Instant.now();
        for (VaultEntry entry : entries) {
            ProtectedValue current = new ProtectedValue(entry.getPasswordData(), entry.getSalt(), entry.getNonce());
            ProtectedValue updated = cryptoService.reprotect(current, entry.getStorageMode(), oldKey, newKey, userId);
            result.add(entry.withProtectedData(entry.getStorageMode(), updated.data(), updated.salt(), updated.nonce())
                    .withUpdatedAt(now));
        }
        return result;
    }
}
