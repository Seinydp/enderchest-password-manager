package ru.securevault.controller;

import java.util.Arrays;

import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TextField;

import ru.securevault.exception.SecureVaultException;
import ru.securevault.exception.ValidationException;
import ru.securevault.service.Session;

/**
 * Контроллер окна регистрации.
 *
 * <p>Показывает требования к паролю, оценивает его стойкость и передаёт
 * данные в {@link ru.securevault.service.AuthService}.</p>
 */
public final class RegisterController {

    @FXML private TextField usernameField;
    @FXML private PasswordField passwordField;
    @FXML private PasswordField confirmField;
    @FXML private ProgressBar strengthBar;
    @FXML private Label strengthLabel;
    @FXML private Label policyLabel;
    @FXML private Label errorLabel;
    @FXML private Button registerButton;

    private final AppContext context;

    /**
     * @param context контекст приложения
     */
    public RegisterController(AppContext context) {
        this.context = context;
    }

    /**
     * Готовит окно регистрации: печатает требования к паролю, подключает
     * пересчёт индикатора стойкости и скрывает прежнюю ошибку при вводе.
     */

    @FXML
    private void initialize() {
        policyLabel.setText(context.getValidationService().describePasswordPolicy());
        passwordField.textProperty().addListener((observable, oldValue, newValue) -> {
            updateStrength(newValue);
            hideError();
        });
        confirmField.textProperty().addListener((observable, oldValue, newValue) -> hideError());
        usernameField.textProperty().addListener((observable, oldValue, newValue) -> hideError());
        updateStrength("");
        Platform.runLater(usernameField::requestFocus);
    }

    /**
     * Обработчик кнопки «Создать сундук»: регистрирует пользователя и открывает
     * его пустое хранилище.
     *
     * <p>Нарушения правил показываются списком, по одному сообщению в строке.
     * Введённые пароли затираются в {@code finally}.</p>
     */

    @FXML
    private void handleRegister() {
        hideError();
        registerButton.setDisable(true);
        char[] password = passwordField.getText().toCharArray();
        char[] confirmation = confirmField.getText().toCharArray();
        try {
            Session session = context.getAuthService().register(usernameField.getText(), password, confirmation);
            passwordField.clear();
            confirmField.clear();
            context.openVault(session);
        } catch (ValidationException exception) {
            showError(String.join("\n", exception.getViolations()));
        } catch (SecureVaultException exception) {
            showError(exception.getMessage());
        } finally {
            Arrays.fill(password, '\0');
            Arrays.fill(confirmation, '\0');
            registerButton.setDisable(false);
        }
    }

    /**
     * Обработчик ссылки «Назад»: закрывает окно регистрации и возвращает вход.
     */

    @FXML
    private void handleBackToLogin() {
        context.closeRegister();
    }

    /**
     * Пересчитывает индикатор стойкости пароля.
     *
     * @param password текущее значение поля пароля
     */

    private void updateStrength(String password) {
        int score = context.getValidationService().evaluateStrength(password);
        strengthBar.setProgress(score / 4.0);
        strengthLabel.setText(switch (score) {
            case 0 -> "—";
            case 1 -> "Слабый";
            case 2 -> "Средний";
            case 3 -> "Хороший";
            default -> "Стойкий";
        });
        strengthBar.getStyleClass().removeAll("strength-weak", "strength-medium", "strength-strong");
        if (!password.isEmpty()) {
            strengthBar.getStyleClass().add(strengthStyleClass(score));
        }
    }

    /**
     * Возвращает CSS-класс цвета индикатора для оценки стойкости.
     *
     * @param score оценка от 0 до 4
     * @return класс {@code strength-weak}, {@code strength-medium} или {@code strength-strong}
     */
    private static String strengthStyleClass(int score) {
        if (score <= 1) {
            return "strength-weak";
        }
        return score < 4 ? "strength-medium" : "strength-strong";
    }

    /**
     * Показывает сообщение об ошибке под полями ввода.
     *
     * @param message текст ошибки (для списка нарушений — несколько строк)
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
