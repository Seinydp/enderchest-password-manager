package ru.securevault.controller;

import java.util.Arrays;

import javafx.fxml.FXML;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.control.PasswordField;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

import ru.securevault.config.AppConfig;
import ru.securevault.crypto.CryptoService;
import ru.securevault.exception.SecureVaultException;
import ru.securevault.service.Session;
import ru.securevault.util.Dialogs;
import ru.securevault.util.ViewLoader;

/**
 * Контроллер окна настроек защиты.
 *
 * <p>Показывает фактические параметры криптографии и позволяет сменить
 * мастер-пароль. Смена пароля перешифровывает обратимо защищённые записи
 * и завершает сессию — после этого требуется повторный вход.</p>
 */
public final class SettingsController {

    @FXML private Label userLabel;
    @FXML private Label masterHashLabel;
    @FXML private Label vaultKeyLabel;
    @FXML private Label aesLabel;
    @FXML private Label feistelLabel;
    @FXML private Label databaseLabel;
    @FXML private Label errorLabel;
    @FXML private PasswordField currentPasswordField;
    @FXML private PasswordField newPasswordField;
    @FXML private PasswordField confirmPasswordField;

    private final AppContext context;
    private final Session session;

    private Stage stage;

    /**
     * @param context контекст приложения
     * @param session активная сессия пользователя
     */
    public SettingsController(AppContext context, Session session) {
        this.context = context;
        this.session = session;
    }

    /**
     * Готовит окно настроек: подставляет фактически используемые параметры
     * криптографии и путь к файлу базы данных.
     */
    @FXML
    private void initialize() {
        AppConfig config = context.getConfig();
        CryptoService cryptoService = context.getCryptoService();

        userLabel.setText("Пользователь: " + session.getUser().username());
        masterHashLabel.setText("PBKDF2-HMAC-SHA256, " + cryptoService.getMasterIterations()
                + " итераций, соль " + config.getSaltLengthBytes() + " байт");
        vaultKeyLabel.setText("PBKDF2-HMAC-SHA256, " + config.getPbkdf2KeyLengthBits()
                + " бит, домен «" + CryptoService.KEY_PURPOSE + "»");
        aesLabel.setText("AES-256-GCM: nonce " + cryptoService.getNonceLengthBytes()
                + " байт, тег " + cryptoService.getGcmTagBits() + " бит");
        feistelLabel.setText("Сеть Фейстеля: " + cryptoService.getFeistelRounds()
                + " раундов, блок 64 бита, режим CBC");
        showDatabasePath(config.getDatabasePath().toString());
    }

    /**
     * Показывает путь к базе данных, не ломая раскладку окна.
     *
     * <p>В метке остаётся короткий вариант (домашний каталог заменяется на
     * {@code ~}, а длинный путь сокращается до трёх последних сегментов),
     * полный путь доступен во всплывающей подсказке.</p>
     *
     * @param rawPath абсолютный путь к файлу базы данных
     */
    private void showDatabasePath(String rawPath) {
        String fullPath = replaceHome(rawPath);
        databaseLabel.setText(shortenPath(fullPath));
        databaseLabel.setTooltip(new Tooltip(fullPath));
    }

    /**
     * Заменяет домашний каталог пользователя на {@code ~}.
     *
     * @param path абсолютный путь
     * @return путь с сокращённым домашним каталогом
     */
    private static String replaceHome(String path) {
        String home = System.getProperty("user.home");
        if (home != null && !home.isEmpty() && path.startsWith(home)) {
            return "~" + path.substring(home.length());
        }
        return path;
    }

    /**
     * Сокращает длинный путь до трёх последних сегментов.
     *
     * @param path путь для вывода
     * @return короткий путь с многоточием или исходный, если он короткий
     */
    private static String shortenPath(String path) {
        String[] segments = path.split("\\\\");
        if (segments.length <= 3) {
            return path;
        }
        String tail = String.join("\\", Arrays.copyOfRange(segments, segments.length - 3, segments.length));
        return "…\\" + tail;
    }

    /**
     * Показывает модальное окно настроек.
     *
     * @param owner окно-владелец
     */
    public void show(Window owner) {
        Stage dialog = new Stage();
        dialog.initOwner(owner);
        dialog.initModality(Modality.WINDOW_MODAL);
        dialog.setTitle("EnderChest — настройки защиты");
        dialog.setResizable(false);
        dialog.setScene(new Scene(ViewLoader.load("/ru/securevault/view/settings.fxml", this)));
        dialog.sizeToScene();
        this.stage = dialog;
        dialog.showAndWait();
    }

    /**
     * Обработчик кнопки «Сменить пароль»: меняет мастер-пароль и завершает сессию.
     *
     * <p>После успешной смены окно закрывается, показывается уведомление и
     * выполняется выход: работать со старым ключом больше нельзя. Введённые
     * пароли затираются в {@code finally}.</p>
     */

    @FXML
    private void handleChangePassword() {
        hideError();
        char[] current = currentPasswordField.getText().toCharArray();
        char[] fresh = newPasswordField.getText().toCharArray();
        char[] confirmation = confirmPasswordField.getText().toCharArray();
        try {
            context.getAuthService().changeMasterPassword(session, current, fresh, confirmation);
            currentPasswordField.clear();
            newPasswordField.clear();
            confirmPasswordField.clear();
            stage.close();
            Dialogs.toast(context.getPrimaryWindow(),
                    "Мастер-пароль изменён, записи перешифрованы. Войдите заново.", false);
            context.logout(session);
        } catch (SecureVaultException exception) {
            showError(exception.getMessage());
        } finally {
            Arrays.fill(current, '\0');
            Arrays.fill(fresh, '\0');
            Arrays.fill(confirmation, '\0');
        }
    }

    /**
     * Обработчик кнопки «Закрыть»: закрывает окно настроек без изменений.
     */

    @FXML
    private void handleClose() {
        stage.close();
    }

    /**
     * Показывает сообщение об ошибке в нижней части окна настроек.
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
