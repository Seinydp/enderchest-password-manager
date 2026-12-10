package ru.securevault.support;

import java.nio.file.Path;
import java.util.Properties;

import ru.securevault.config.AppConfig;
import ru.securevault.crypto.CryptoService;
import ru.securevault.database.DatabaseManager;
import ru.securevault.repository.UserRepository;
import ru.securevault.repository.VaultRepository;
import ru.securevault.service.AuthService;
import ru.securevault.service.Session;
import ru.securevault.service.ValidationService;
import ru.securevault.service.VaultService;

/**
 * Тестовое окружение: временная база данных, ускоренные параметры PBKDF2 и
 * собранные сервисы.
 *
 * <p>Итерации PBKDF2 снижены до 1000, чтобы тесты выполнялись быстро; сами
 * параметры алгоритма проверяются отдельным тестом конфигурации.</p>
 */
public final class TestEnvironment {

    /** Корректный мастер-пароль, удовлетворяющий всем правилам сложности. */
    public static final char[] MASTER_PASSWORD = "Test!Master1".toCharArray();

    private final AppConfig config;
    private final DatabaseManager databaseManager;
    private final UserRepository userRepository;
    private final VaultRepository vaultRepository;
    private final CryptoService cryptoService;
    private final ValidationService validationService;
    private final AuthService authService;

    private TestEnvironment(Path directory) {
        Properties properties = new Properties();
        properties.setProperty("database.path", directory.resolve("securevault-test.db").toString());
        properties.setProperty("logging.directory", directory.resolve("logs").toString());
        properties.setProperty("security.pbkdf2.master.iterations", "1000");
        properties.setProperty("security.pbkdf2.entry.iterations", "1000");
        this.config = AppConfig.fromProperties(properties);
        this.databaseManager = new DatabaseManager(config.getDatabasePath());
        this.databaseManager.initialize();
        this.userRepository = new UserRepository(databaseManager);
        this.vaultRepository = new VaultRepository(databaseManager);
        this.cryptoService = new CryptoService(config);
        this.validationService = new ValidationService(config);
        this.authService = new AuthService(userRepository, vaultRepository, cryptoService,
                validationService, databaseManager);
    }

    /**
     * Создаёт окружение с базой данных в указанном каталоге.
     *
     * @param directory временный каталог теста
     * @return готовое окружение
     */
    public static TestEnvironment create(Path directory) {
        return new TestEnvironment(directory);
    }

    /**
     * Регистрирует пользователя и возвращает его сессию.
     *
     * @param username логин
     * @return активная сессия
     */
    public Session register(String username) {
        return authService.register(username, MASTER_PASSWORD, MASTER_PASSWORD);
    }

    /**
     * Создаёт сервис хранилища для сессии.
     *
     * @param session сессия пользователя
     * @return сервис хранилища
     */
    public VaultService vaultService(Session session) {
        return new VaultService(session, vaultRepository, cryptoService, validationService);
    }

    /** @return конфигурация приложения */
    public AppConfig getConfig() {
        return config;
    }

    /** @return менеджер базы данных */
    public DatabaseManager getDatabaseManager() {
        return databaseManager;
    }

    /** @return репозиторий пользователей */
    public UserRepository getUserRepository() {
        return userRepository;
    }

    /** @return репозиторий записей */
    public VaultRepository getVaultRepository() {
        return vaultRepository;
    }

    /** @return криптографический сервис */
    public CryptoService getCryptoService() {
        return cryptoService;
    }

    /** @return сервис валидации */
    public ValidationService getValidationService() {
        return validationService;
    }

    /** @return сервис аутентификации */
    public AuthService getAuthService() {
        return authService;
    }
}
