package ru.securevault.controller;

import java.util.Optional;

import javafx.fxml.FXML;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

import ru.securevault.exception.SecureVaultException;
import ru.securevault.exception.ValidationException;
import ru.securevault.model.StorageMode;
import ru.securevault.model.VaultEntry;
import ru.securevault.model.VaultEntryDraft;
import ru.securevault.service.VaultService;
import ru.securevault.util.ViewLoader;

/**
 * Контроллер формы создания и редактирования записи.
 *
 * <p>Одна форма обслуживает оба сценария: при {@code existing == null}
 * создаётся новая запись, иначе обновляется выбранная.</p>
 */
public final class EntryFormController {

    @FXML private Label titleLabel;
    @FXML private Label subtitleLabel;
    @FXML private Label passwordHint;
    @FXML private Label modeDescription;
    @FXML private Label errorLabel;
    @FXML private TextField serviceField;
    @FXML private TextField loginField;
    @FXML private TextField urlField;
    @FXML private TextField visiblePasswordField;
    @FXML private PasswordField passwordField;
    @FXML private TextArea notesArea;
    @FXML private ComboBox<StorageMode> modeCombo;
    @FXML private CheckBox showPasswordCheck;
    @FXML private Button saveButton;

    private final VaultService vaultService;
    private final VaultEntry existing;

    private Stage stage;
    private VaultEntry result;

    /**
     * @param vaultService сервис хранилища
     * @param existing     редактируемая запись или {@code null} для создания
     */
    public EntryFormController(VaultService vaultService, VaultEntry existing) {
        this.vaultService = vaultService;
        this.existing = existing;
    }

    /**
     * Готовит форму: заполняет список режимов, связывает видимое и скрытое поля
     * пароля и, для редактирования, подставляет текущие значения записи.
     */

    @FXML
    private void initialize() {
        modeCombo.getItems().setAll(StorageMode.values());
        modeCombo.valueProperty().addListener((observable, oldValue, newValue) -> updateModeDescription(newValue));
        visiblePasswordField.textProperty().bindBidirectional(passwordField.textProperty());
        showPasswordCheck.selectedProperty().addListener((observable, oldValue, selected) ->
                togglePasswordVisibility(selected));

        if (existing == null) {
            titleLabel.setText("Новая запись");
            subtitleLabel.setText("Данные сохраняются локально в выбранном режиме.");
            passwordHint.setText("Обязательное поле: пароль сохраняется вместе с записью.");
            modeCombo.setValue(StorageMode.AES_GCM);
        } else {
            titleLabel.setText("Редактирование записи");
            subtitleLabel.setText(existing.getServiceName() + " — " + existing.getStorageMode().getDisplayName());
            serviceField.setText(existing.getServiceName());
            loginField.setText(existing.getLogin());
            urlField.setText(existing.getWebsiteUrl() == null ? "" : existing.getWebsiteUrl());
            notesArea.setText(existing.getNotes() == null ? "" : existing.getNotes());
            modeCombo.setValue(existing.getStorageMode());
            passwordHint.setText(existing.getStorageMode().isReversible()
                    ? "Оставьте поле пустым, чтобы сохранить текущий пароль."
                    : "Пароль хранится необратимо: пустое поле оставит хеш без изменений.");
            saveButton.setText("Сохранить изменения");
        }
        updateModeDescription(modeCombo.getValue());
    }

    /**
     * Показывает модальное окно формы.
     *
     * @param owner окно-владелец
     * @return сохранённая запись либо пустой {@link Optional}, если пользователь отменил ввод
     */
    public Optional<VaultEntry> show(Window owner) {
        Stage dialog = new Stage();
        dialog.initOwner(owner);
        dialog.initModality(Modality.WINDOW_MODAL);
        dialog.setTitle(existing == null ? "EnderChest — новая запись" : "EnderChest — редактирование записи");
        dialog.setResizable(false);
        dialog.setScene(new Scene(ViewLoader.load("/ru/securevault/view/entry-form.fxml", this)));
        dialog.sizeToScene();
        this.stage = dialog;
        dialog.showAndWait();
        return Optional.ofNullable(result);
    }

    /**
     * Обработчик кнопки «Сохранить»: собирает данные формы и вызывает сервис.
     *
     * <p>Пустое поле пароля при редактировании означает «оставить прежний секрет».
     * Нарушения правил показываются над кнопками, форма при этом не закрывается.</p>
     */

    @FXML
    private void handleSave() {
        hideError();
        saveButton.setDisable(true);
        try {
            String password = passwordField.getText();
            VaultEntryDraft draft = new VaultEntryDraft(
                    serviceField.getText(),
                    loginField.getText(),
                    password.isEmpty() ? null : password,
                    urlField.getText(),
                    notesArea.getText(),
                    modeCombo.getValue());
            result = existing == null ? vaultService.create(draft) : vaultService.update(existing.getId(), draft);
            passwordField.clear();
            stage.close();
        } catch (ValidationException exception) {
            showError(String.join("\n", exception.getViolations()));
        } catch (SecureVaultException exception) {
            showError(exception.getMessage());
        } finally {
            saveButton.setDisable(false);
        }
    }

    /**
     * Обработчик кнопки «Отмена»: закрывает окно без сохранения.
     */

    @FXML
    private void handleCancel() {
        stage.close();
    }

    /**
     * Показывает пояснение к выбранному режиму хранения.
     *
     * @param mode выбранный режим или {@code null}, если выбор ещё не сделан
     */

    private void updateModeDescription(StorageMode mode) {
        if (mode == null) {
            modeDescription.setText("");
            return;
        }
        modeDescription.setText(mode.getDescription());
    }

    /**
     * Переключает поле пароля между скрытым и открытым видом.
     *
     * <p>Два поля связаны двусторонне, поэтому текст не теряется при
     * переключении; курсор переносится в конец, чтобы набор продолжался.</p>
     *
     * @param visible {@code true}, если пароль показывается открытым текстом
     */

    private void togglePasswordVisibility(boolean visible) {
        passwordField.setVisible(!visible);
        passwordField.setManaged(!visible);
        visiblePasswordField.setVisible(visible);
        visiblePasswordField.setManaged(visible);
        if (visible) {
            visiblePasswordField.requestFocus();
            visiblePasswordField.positionCaret(visiblePasswordField.getText().length());
        } else {
            passwordField.requestFocus();
        }
    }

    /**
     * Показывает сообщение об ошибке над кнопками формы.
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
