package ru.securevault.controller;

import java.util.Objects;

import javafx.scene.Scene;
import javafx.stage.Modality;
import javafx.stage.Stage;

import ru.securevault.config.AppConfig;
import ru.securevault.crypto.CryptoService;
import ru.securevault.repository.VaultRepository;
import ru.securevault.service.AuthService;
import ru.securevault.service.Session;
import ru.securevault.service.ValidationService;
import ru.securevault.service.VaultService;
import ru.securevault.util.Dialogs;
import ru.securevault.util.ViewLoader;

/**
 * Контекст приложения: связывает сервисы с окнами и управляет навигацией.
 *
 * <p>Единственное место, где контроллеры получают зависимости; сами
 * контроллеры не создают сервисы и не знают о базе данных.</p>
 */
public final class AppContext {

    private static final String LOGIN_VIEW = "/ru/securevault/view/login.fxml";
    private static final String REGISTER_VIEW = "/ru/securevault/view/register.fxml";
    private static final String MAIN_VIEW = "/ru/securevault/view/main.fxml";

    private final AppConfig config;
    private final AuthService authService;
    private final ValidationService validationService;
    private final VaultRepository vaultRepository;
    private final CryptoService cryptoService;
    private final Stage loginStage;

    private LoginController loginController;
    private Stage registerStage;
    private Stage vaultStage;

    /**
     * @param config            конфигурация приложения
     * @param authService       сервис аутентификации
     * @param validationService сервис валидации
     * @param vaultRepository   репозиторий записей
     * @param cryptoService     криптографический сервис
     * @param loginStage        главное окно входа, созданное JavaFX
     */
    public AppContext(AppConfig config, AuthService authService, ValidationService validationService,
                      VaultRepository vaultRepository, CryptoService cryptoService, Stage loginStage) {
        this.config = Objects.requireNonNull(config, "config");
        this.authService = Objects.requireNonNull(authService, "authService");
        this.validationService = Objects.requireNonNull(validationService, "validationService");
        this.vaultRepository = Objects.requireNonNull(vaultRepository, "vaultRepository");
        this.cryptoService = Objects.requireNonNull(cryptoService, "cryptoService");
        this.loginStage = Objects.requireNonNull(loginStage, "loginStage");
    }

    /**
     * Показывает окно входа — стартовая точка приложения.
     */
    public void start() {
        loginStage.setTitle("EnderChest — вход");
        loginController = new LoginController(this);
        loginStage.setScene(ViewLoader.createScene(LOGIN_VIEW, loginController, 540, 700));
        loginStage.setResizable(false);
        loginStage.show();
    }

    /**
     * Открывает окно регистрации.
     */
    public void showRegister() {
        if (registerStage != null && registerStage.isShowing()) {
            registerStage.toFront();
            return;
        }
        RegisterController controller = new RegisterController(this);
        registerStage = new Stage();
        registerStage.initOwner(loginStage);
        registerStage.initModality(Modality.WINDOW_MODAL);
        registerStage.setTitle("EnderChest — регистрация");
        registerStage.setScene(ViewLoader.createScene(REGISTER_VIEW, controller, 580, 820));
        registerStage.setResizable(false);
        registerStage.show();
    }

    /**
     * Закрывает окно регистрации, если оно открыто.
     */
    public void closeRegister() {
        if (registerStage != null) {
            Stage stage = registerStage;
            registerStage = null;
            stage.close();
        }
    }

    /**
     * Открывает хранилище после успешной аутентификации.
     *
     * @param session активная сессия пользователя
     */
    public void openVault(Session session) {
        VaultService vaultService = createVaultService(session);
        MainController controller = new MainController(this, session, vaultService);

        Stage stage = new Stage();
        stage.setTitle("EnderChest — хранилище");
        stage.setMinWidth(1060);
        stage.setMinHeight(680);
        Scene scene;
        try {
            scene = ViewLoader.createScene(MAIN_VIEW, controller, 1280, 820);
        } catch (RuntimeException exception) {
            authService.logout(session);
            Dialogs.error(loginStage, "Не удалось открыть хранилище", String.valueOf(exception.getMessage()));
            return;
        }
        stage.setScene(scene);
        stage.setOnCloseRequest(event -> authService.logout(session));

        closeRegister();
        loginStage.hide();
        vaultStage = stage;
        stage.show();
    }

    /**
     * Завершает сессию и возвращает пользователя к окну входа.
     *
     * @param session сессия для закрытия
     */
    public void logout(Session session) {
        authService.logout(session);
        if (vaultStage != null) {
            Stage stage = vaultStage;
            vaultStage = null;
            stage.setOnCloseRequest(null);
            stage.close();
        }
        if (loginController != null) {
            loginController.reset();
        }
        loginStage.show();
        loginStage.toFront();
    }

    /**
     * Создаёт сервис хранилища для указанной сессии.
     *
     * @param session активная сессия
     * @return сервис операций с записями
     */
    public VaultService createVaultService(Session session) {
        return new VaultService(session, vaultRepository, cryptoService, validationService);
    }

    /**
     * @return окно, которое сейчас является активным для диалогов
     */
    public javafx.stage.Window getPrimaryWindow() {
        return vaultStage != null ? vaultStage : loginStage;
    }

    /**
     * @return конфигурация приложения
     */
    public AppConfig getConfig() {
        return config;
    }

    /**
     * @return сервис аутентификации
     */
    public AuthService getAuthService() {
        return authService;
    }

    /**
     * @return сервис валидации
     */
    public ValidationService getValidationService() {
        return validationService;
    }

    /**
     * @return криптографический сервис
     */
    public CryptoService getCryptoService() {
        return cryptoService;
    }
}
