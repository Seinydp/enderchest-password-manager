package ru.securevault;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.stage.Stage;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import ru.securevault.config.AppConfig;
import ru.securevault.config.LoggingConfig;
import ru.securevault.controller.AppContext;
import ru.securevault.crypto.CryptoService;
import ru.securevault.database.DatabaseManager;
import ru.securevault.repository.UserRepository;
import ru.securevault.repository.VaultRepository;
import ru.securevault.service.AuthService;
import ru.securevault.service.ValidationService;
import ru.securevault.util.Dialogs;

/**
 * JavaFX-приложение EnderChest: собирает зависимости и открывает окно входа.
 *
 * <p>Здесь находится единственная точка сборки графа объектов (composition
 * root): конфигурация → база данных → репозитории → сервисы → контекст
 * приложения. Контроллеры получают готовые зависимости через конструктор.</p>
 */
public final class SecureVaultApp extends Application {

    private static final Logger LOG = LogManager.getLogger(SecureVaultApp.class);

    private AppConfig config;

    /**
     * Собирает граф зависимостей приложения и открывает окно входа.
     *
     * <p>Метод выполняется JavaFX на старте: читает конфигурацию, готовит каталоги,
     * включает журналирование, поднимает базу данных и передаёт управление
     * в {@link AppContext}. Любая ошибка показывается пользователю диалогом,
     * а не стектрейсом в консоли.</p>
     *
     * @param loginStage главное окно, созданное JavaFX
     */

    @Override
    public void start(Stage loginStage) {
        try {
            config = AppConfig.load();
            config.prepareDirectories();
            LoggingConfig.initialize(config);
            Thread.setDefaultUncaughtExceptionHandler((thread, throwable) ->
                    LOG.error("Необработанная ошибка в потоке {}", thread.getName(), throwable));
            LOG.info("Запуск {} {} (Java {})", config.getAppName(), config.getAppVersion(),
                    System.getProperty("java.version"));

            DatabaseManager databaseManager = new DatabaseManager(config.getDatabasePath());
            databaseManager.initialize();

            UserRepository userRepository = new UserRepository(databaseManager);
            VaultRepository vaultRepository = new VaultRepository(databaseManager);
            CryptoService cryptoService = new CryptoService(config);
            ValidationService validationService = new ValidationService(config);
            AuthService authService = new AuthService(userRepository, vaultRepository, cryptoService,
                    validationService, databaseManager);

            AppContext context = new AppContext(config, authService, validationService,
                    vaultRepository, cryptoService, loginStage);
            context.start();
        } catch (RuntimeException exception) {
            LOG.error("Не удалось запустить приложение", exception);
            Dialogs.error(null, "Ошибка запуска",
                    exception.getMessage() == null ? exception.getClass().getSimpleName() : exception.getMessage());
            Platform.exit();
        }
    }

    /**
     * Завершает работу приложения: пишет прощальную строку в журнал и
     * останавливает Log4j2, чтобы файлы успели закрыться.
     */
    @Override
    public void stop() {
        LOG.info("Завершение работы приложения");
        LoggingConfig.shutdown();
    }
}
