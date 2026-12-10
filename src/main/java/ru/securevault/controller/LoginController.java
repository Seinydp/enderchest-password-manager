package ru.securevault.controller;

import java.util.Arrays;

import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;

import ru.securevault.exception.SecureVaultException;
import ru.securevault.service.Session;

/**
 * Контроллер окна входа.
 *
 * <p>Содержит только логику представления: чтение полей, вызов
 * {@link ru.securevault.service.AuthService} и отображение ошибки.</p>
 */
public final class LoginController {

    @FXML private TextField usernameField;
    @FXML private PasswordField passwordField;
    @FXML private Label errorLabel;
    @FXML private Label versionLabel;
    @FXML private Button loginButton;

    private final AppContext context;

    /**
     * @param context контекст приложения
     */
    public LoginController(AppContext context) {
        this.context = context;
    }

    /**
     * Готовит окно входа: показывает версию приложения, очищает ошибку при вводе
     * и ставит курсор в поле логина.
     */

    @FXML
    private void initialize() {
        versionLabel.setText(context.getConfig().getAppName() + " " + context.getConfig().getAppVersion()
                + " — Java " + System.getProperty("java.version"));
        usernameField.textProperty().addListener((observable, oldValue, newValue) -> hideError());
        passwordField.textProperty().addListener((observable, oldValue, newValue) -> hideError());
        Platform.runLater(usernameField::requestFocus);
    }

    /**
     * Очищает поля и сообщение об ошибке.
     */
    public void reset() {
        usernameField.clear();
        passwordField.clear();
        hideError();
        Platform.runLater(usernameField::requestFocus);
    }

    /**
     * Обработчик кнопки «Войти»: проверяет пароль и открывает хранилище.
     *
     * <p>Кнопка блокируется на время проверки, чтобы повторное нажатие не
     * запускало вход дважды, а введённый пароль затирается в {@code finally}.</p>
     */

    @FXML
    private void handleLogin() {
        hideError();
        loginButton.setDisable(true);
        char[] password = passwordField.getText().toCharArray();
        try {
            Session session = context.getAuthService().login(usernameField.getText(), password);
            passwordField.clear();
            context.openVault(session);
        } catch (SecureVaultException exception) {
            passwordField.clear();
            showError(exception.getMessage());
            passwordField.requestFocus();
        } catch (RuntimeException exception) {
            showError("Непредвиденная ошибка: " + exception.getMessage());
        } finally {
            Arrays.fill(password, '\0');
            loginButton.setDisable(false);
        }
    }

    /**
     * Обработчик ссылки «Регистрация»: открывает окно создания учётной записи.
     */

    @FXML
    private void handleOpenRegister() {
        context.showRegister();
    }

    /**
     * Показывает сообщение об ошибке под полями ввода.
     *
     * @param message текст ошибки
     */

    private void showError(String message) {
        errorLabel.setText(message);
        errorLabel.setVisible(true);
        errorLabel.setManaged(true);
    }

    /**
     * Скрывает сообщение об ошибке и убирает его из расчёта раскладки.
     */
    private void hideError() {
        errorLabel.setVisible(false);
        errorLabel.setManaged(false);
    }
}
