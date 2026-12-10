package ru.securevault.controller;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import ru.securevault.exception.AuthenticationException;
import ru.securevault.exception.SecureVaultException;
import ru.securevault.model.StorageMode;
import ru.securevault.model.VaultEntry;
import ru.securevault.service.Session;
import ru.securevault.service.VaultService;
import ru.securevault.util.ClipboardUtil;
import ru.securevault.util.Dialogs;
import ru.securevault.util.TimeFormats;

/**
 * Контроллер главного окна: инвентарь записей, поиск, фильтр и панель деталей.
 *
 * <p>Записи показываются ячейками инвентаря ({@link FlowPane} с карточками-
 * слотами), поэтому выбор хранится в самом контроллере, а не в
 * {@code TableView}. Вся работа с данными по-прежнему выполняется через
 * {@link VaultService}: контроллер только преобразует действия пользователя
 * в вызовы сервиса и обновляет представление.</p>
 */
public final class MainController {

    private static final Logger LOG = LogManager.getLogger(MainController.class);
    private static final String MASK = "••••••••••";
    private static final String SELECTED_STYLE = "slot-selected";
    private static final String ICON_PATH = "/ru/securevault/view/img/";

    @FXML private FlowPane entryGrid;
    @FXML private Label placeholderLabel;
    @FXML private TextField searchField;
    @FXML private ComboBox<StorageMode> modeFilter;
    @FXML private Label countLabel;
    @FXML private Label userLabel;
    @FXML private Label detailService;
    @FXML private Label detailMode;
    @FXML private Label detailLogin;
    @FXML private Label detailUrl;
    @FXML private Label detailCreated;
    @FXML private Label detailUpdated;
    @FXML private Label detailHint;
    @FXML private TextField detailPassword;
    @FXML private TextArea detailNotes;
    @FXML private Button revealButton;
    @FXML private Button copyButton;
    @FXML private Button verifyButton;

    private final AppContext context;
    private final Session session;
    private final VaultService vaultService;
    private final Map<StorageMode, Image> modeIcons = new EnumMap<>(StorageMode.class);

    private VaultEntry selectedEntry;
    private boolean passwordVisible;

    /**
     * @param context      контекст приложения
     * @param session      активная сессия
     * @param vaultService сервис хранилища для этой сессии
     */
    public MainController(AppContext context, Session session, VaultService vaultService) {
        this.context = context;
        this.session = session;
        this.vaultService = vaultService;
    }

    /**
     * Готовит главное окно: подписывает пользователя, настраивает фильтр,
     * горячие клавиши и подписки на изменение поиска, затем загружает записи.
     */

    @FXML
    private void initialize() {
        userLabel.setText(session.getUser().username());
        configureFilter();
        configureAccelerators();

        searchField.textProperty().addListener((observable, oldValue, newValue) -> reload());
        modeFilter.valueProperty().addListener((observable, oldValue, newValue) -> reload());

        clearDetails();
        reload();
    }

    /**
     * Регистрирует горячие клавиши, дожидаясь появления сцены.
     *
     * <p>Во время {@code initialize} сцена ещё не создана, поэтому при первом
     * показе окна используется слушатель свойства {@code scene}.</p>
     */

    private void configureAccelerators() {
        if (entryGrid.getScene() != null) {
            registerAccelerators(entryGrid.getScene());
            return;
        }
        entryGrid.sceneProperty().addListener((observable, oldScene, newScene) -> {
            if (newScene != null) {
                registerAccelerators(newScene);
            }
        });
    }

    /**
     * Назначает сцене сочетания клавиш для основных действий.
     *
     * @param scene сцена главного окна
     */

    private void registerAccelerators(Scene scene) {
        scene.getAccelerators().put(
                new KeyCodeCombination(KeyCode.F, KeyCombination.CONTROL_DOWN), searchField::requestFocus);
        scene.getAccelerators().put(
                new KeyCodeCombination(KeyCode.N, KeyCombination.CONTROL_DOWN), this::handleAdd);
        scene.getAccelerators().put(
                new KeyCodeCombination(KeyCode.E, KeyCombination.CONTROL_DOWN), this::handleEdit);
        scene.getAccelerators().put(
                new KeyCodeCombination(KeyCode.D, KeyCombination.CONTROL_DOWN), this::handleDelete);
        scene.getAccelerators().put(
                new KeyCodeCombination(KeyCode.L, KeyCombination.CONTROL_DOWN), this::handleLogout);
        Platform.runLater(searchField::requestFocus);
    }

    /**
     * Заполняет выпадающий список режимов, добавляя пункт «Все режимы».
     */

    private void configureFilter() {
        modeFilter.getItems().add(null);
        modeFilter.getItems().addAll(StorageMode.values());
        modeFilter.setCellFactory(list -> filterCell());
        modeFilter.setButtonCell(filterCell());
        modeFilter.getSelectionModel().selectFirst();
    }

    /**
     * Создаёт ячейку списка фильтра с названием режима.
     *
     * @return ячейка, которая показывает «Все режимы» для пустого значения
     */

    private ListCell<StorageMode> filterCell() {
        return new ListCell<>() {
            /**
             * Показывает название режима в списке и в поле выбора.
             *
             * @param item  режим хранения или {@code null} для пункта «Все режимы»
             * @param empty признак пустой ячейки списка
             */
            @Override
            protected void updateItem(StorageMode item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty ? "" : item == null ? "Все режимы" : item.getShortName());
            }
        };
    }

    /**
     * Перестраивает список ячеек по текущему запросу и фильтру.
     *
     * <p>После обновления сохраняется прежний выбор, а если запись исчезла из
     * результата — выбирается первая подходящая, чтобы панель деталей не
     * оставалась пустой.</p>
     */
    private void reload() {
        try {
            List<VaultEntry> entries = vaultService.search(searchField.getText(), modeFilter.getValue());
            showSlots(entries);
            updatePlaceholder(entries);
            countLabel.setText("Найдено " + entries.size() + " из " + vaultService.count());
            restoreSelection(entries);
        } catch (AuthenticationException exception) {
            handleError(exception);
        } catch (SecureVaultException exception) {
            Dialogs.error(window(), "Не удалось загрузить записи", exception.getMessage());
        }
    }

    /**
     * Заменяет содержимое инвентаря ячейками найденных записей.
     *
     * @param entries записи, попавшие в результат поиска
     */
    private void showSlots(List<VaultEntry> entries) {
        entryGrid.getChildren().clear();
        for (VaultEntry entry : entries) {
            entryGrid.getChildren().add(createSlot(entry));
        }
    }

    /**
     * Показывает подсказку при пустом результате и различает две причины.
     *
     * <p>Сообщение «Сундук пуст» выводится только для нового пользователя,
     * а «Ничего не найдено» — когда записи есть, но не подходят под запрос.</p>
     *
     * @param entries результат текущего поиска
     */
    private void updatePlaceholder(List<VaultEntry> entries) {
        boolean empty = entries.isEmpty();
        placeholderLabel.setVisible(empty);
        placeholderLabel.setManaged(empty);
        if (empty) {
            placeholderLabel.setText(vaultService.count() == 0
                    ? "Сундук пуст. Нажмите «Добавить», чтобы положить первую запись."
                    : "Ничего не найдено. Измените запрос или режим хранения.");
        }
    }

    /**
     * Восстанавливает выбор после обновления списка.
     *
     * @param entries новый результат поиска
     */
    private void restoreSelection(List<VaultEntry> entries) {
        VaultEntry current = selectedEntry;
        VaultEntry match = current == null ? null : entries.stream()
                .filter(entry -> entry.getId() == current.getId())
                .findFirst()
                .orElse(null);
        if (match != null) {
            select(match);
        } else if (!entries.isEmpty()) {
            select(entries.get(0));
        } else {
            clearDetails();
        }
    }

    /**
     * Создаёт ячейку инвентаря для одной записи.
     *
     * <p>Ячейка собирается из отдельных частей (иконка режима, название, логин,
     * метка режима), поэтому стили и обработчики описаны в отдельных методах.</p>
     *
     * @param entry запись хранилища
     * @return готовый узел-слот
     */
    private Node createSlot(VaultEntry entry) {
        VBox slot = new VBox(3, createModeIcon(entry), createSlotName(entry),
                createSlotLogin(entry), createSlotMode(entry));
        styleSlot(slot, entry);
        bindSlotActions(slot, entry);
        return slot;
    }

    /**
     * Создаёт пиксельную иконку режима хранения для ячейки.
     *
     * @param entry запись хранилища
     * @return иконка 30×30 без сглаживания
     */
    private ImageView createModeIcon(VaultEntry entry) {
        ImageView icon = new ImageView(modeIcon(entry.getStorageMode()));
        icon.setFitWidth(30);
        icon.setFitHeight(30);
        icon.setSmooth(false);
        return icon;
    }

    /**
     * Создаёт подпись с названием сервиса.
     *
     * @param entry запись хранилища
     * @return подпись ячейки
     */
    private static Label createSlotName(VaultEntry entry) {
        Label name = new Label(entry.getServiceName());
        name.getStyleClass().add("slot-name");
        name.setWrapText(true);
        name.setMaxWidth(132);
        return name;
    }

    /**
     * Создаёт подпись с логином на сервисе.
     *
     * @param entry запись хранилища
     * @return подпись ячейки
     */
    private static Label createSlotLogin(VaultEntry entry) {
        Label login = new Label(entry.getLogin());
        login.getStyleClass().add("slot-login");
        login.setMaxWidth(132);
        return login;
    }

    /**
     * Создаёт метку режима хранения.
     *
     * @param entry запись хранилища
     * @return подпись с коротким названием режима
     */
    private static Label createSlotMode(VaultEntry entry) {
        Label mode = new Label(entry.getStorageMode().getShortName());
        mode.getStyleClass().add("slot-mode");
        return mode;
    }

    /**
     * Настраивает размеры, стили и признак выбора ячейки.
     *
     * @param slot  создаваемая ячейка
     * @param entry запись, которую она показывает
     */
    private void styleSlot(VBox slot, VaultEntry entry) {
        slot.setAlignment(Pos.TOP_LEFT);
        slot.getStyleClass().addAll("slot", modeStyleClass(entry.getStorageMode()));
        slot.setPrefSize(150, 122);
        slot.setMinSize(150, 122);
        slot.setMaxSize(150, 122);
        slot.setUserData(entry);
        slot.setFocusTraversable(true);
        if (selectedEntry != null && selectedEntry.getId() == entry.getId()) {
            slot.getStyleClass().add(SELECTED_STYLE);
        }
    }

    /**
     * Подключает обработчики мыши и клавиатуры к ячейке.
     *
     * <p>Клик выбирает запись, двойной клик открывает редактирование; стрелки
     * перемещают выбор по инвентарю, {@code Enter} открывает форму.</p>
     *
     * @param slot  ячейка инвентаря
     * @param entry запись, которую она показывает
     */
    private void bindSlotActions(VBox slot, VaultEntry entry) {
        slot.setOnMouseClicked(event -> {
            slot.requestFocus();
            select(entry);
            if (event.getClickCount() == 2) {
                handleEdit();
            }
        });
        slot.setOnKeyPressed(event -> {
            switch (event.getCode()) {
                case LEFT, UP -> step(-1);
                case RIGHT, DOWN -> step(1);
                case ENTER -> handleEdit();
                default -> { }
            }
        });
    }

    /**
     * Перемещает выбор на соседнюю ячейку инвентаря.
     *
     * @param delta смещение: -1 — назад, 1 — вперёд
     */
    private void step(int delta) {
        List<Node> slots = List.copyOf(entryGrid.getChildren());
        if (slots.isEmpty()) {
            return;
        }
        int index = 0;
        for (int i = 0; i < slots.size(); i++) {
            if (slots.get(i).getUserData() instanceof VaultEntry candidate
                    && selectedEntry != null && candidate.getId() == selectedEntry.getId()) {
                index = i;
                break;
            }
        }
        int target = Math.max(0, Math.min(slots.size() - 1, index + delta));
        Node node = slots.get(target);
        if (node.getUserData() instanceof VaultEntry entry) {
            node.requestFocus();
            select(entry);
        }
    }

    /**
     * Возвращает CSS-класс цвета ячейки для режима хранения.
     *
     * @param mode режим хранения
     * @return имя класса оформления
     */

    private String modeStyleClass(StorageMode mode) {
        return switch (mode) {
            case PLAIN -> "slot-plain";
            case BASE64 -> "slot-base64";
            case MD5 -> "slot-md5";
            case FEISTEL -> "slot-feistel";
            case PBKDF2 -> "slot-pbkdf2";
            case AES_GCM -> "slot-aes";
        };
    }

    /**
     * Возвращает иконку режима, загружая её при первом обращении.
     *
     * @param mode режим хранения
     * @return изображение 32×32 из ресурсов
     */

    private Image modeIcon(StorageMode mode) {
        return modeIcons.computeIfAbsent(mode, value -> {
            String file = switch (value) {
                case PLAIN -> "mode-plain.png";
                case BASE64 -> "mode-base64.png";
                case MD5 -> "mode-md5.png";
                case FEISTEL -> "mode-feistel.png";
                case PBKDF2 -> "mode-pbkdf2.png";
                case AES_GCM -> "mode-aes.png";
            };
            return new Image(MainController.class.getResource(ICON_PATH + file).toExternalForm());
        });
    }

    /**
     * Делает запись текущей и подсвечивает её ячейку в инвентаре.
     *
     * @param entry выбираемая запись
     */

    private void select(VaultEntry entry) {
        selectedEntry = entry;
        showDetails(entry);
        for (Node node : entryGrid.getChildren()) {
            node.getStyleClass().remove(SELECTED_STYLE);
            if (node.getUserData() instanceof VaultEntry candidate && candidate.getId() == entry.getId()) {
                node.getStyleClass().add(SELECTED_STYLE);
            }
        }
    }

    /**
     * Показывает детали записи в правой панели.
     *
     * @param entry выбранная запись или {@code null}, если выбор снят
     */
    private void showDetails(VaultEntry entry) {
        selectedEntry = entry;
        passwordVisible = false;
        revealButton.setText("Показать");

        if (entry == null) {
            clearDetails();
            return;
        }
        boolean reversible = entry.getStorageMode().isReversible();
        fillDetailFields(entry, reversible);
        configureDetailButtons(reversible);

        detailHint.setText(reversible
                ? entry.getStorageMode().getDescription()
                : "Пароль сохранён в режиме " + entry.getStorageMode().getDisplayName()
                        + ": показать его нельзя, но можно проверить введённый вариант.");
    }

    /**
     * Заполняет текстовые поля панели деталей.
     *
     * <p>Для необратимых режимов вместо пароля показывается прочерк: секрет
     * невозможно восстановить, поэтому и показывать нечего.</p>
     *
     * @param entry      выбранная запись
     * @param reversible можно ли восстановить пароль
     */
    private void fillDetailFields(VaultEntry entry, boolean reversible) {
        detailService.setText(entry.getServiceName());
        detailMode.setText(entry.getStorageMode().getDisplayName());
        detailLogin.setText(entry.getLogin());
        detailUrl.setText(entry.getWebsiteUrl() == null || entry.getWebsiteUrl().isBlank()
                ? "—" : entry.getWebsiteUrl());
        detailCreated.setText(TimeFormats.format(entry.getCreatedAt()));
        detailUpdated.setText(TimeFormats.format(entry.getUpdatedAt()));
        detailNotes.setText(entry.getNotes() == null ? "" : entry.getNotes());
        detailPassword.setText(reversible ? MASK : "—");
    }

    /**
     * Настраивает доступность кнопок панели деталей под режим хранения.
     *
     * <p>Для обратимых режимов доступны «Показать» и «Копировать», для
     * необратимых — только «Проверить».</p>
     *
     * @param reversible можно ли восстановить пароль
     */
    private void configureDetailButtons(boolean reversible) {
        revealButton.setDisable(!reversible);
        copyButton.setDisable(!reversible);
        verifyButton.setDisable(reversible);
        show(revealButton, reversible);
        show(copyButton, reversible);
        show(verifyButton, !reversible);
    }

    /**
     * Полностью очищает панель деталей, когда выбирать нечего.
     */

    private void clearDetails() {
        selectedEntry = null;
        passwordVisible = false;
        detailService.setText("Выберите запись");
        detailMode.setText("Детали появятся после выбора ячейки в хранилище");
        detailLogin.setText("—");
        detailUrl.setText("—");
        detailCreated.setText("—");
        detailUpdated.setText("—");
        detailNotes.clear();
        detailPassword.setText("");
        detailHint.setText("");
        revealButton.setDisable(true);
        copyButton.setDisable(true);
        verifyButton.setDisable(true);
        show(revealButton, true);
        show(copyButton, true);
        show(verifyButton, true);
        revealButton.setText("Показать");
    }

    /**
     * Обработчик кнопки «Показать»: раскрывает или снова скрывает пароль.
     *
     * <p>Для необратимых режимов выводится уведомление: восстановить пароль
     * невозможно, доступна только проверка.</p>
     */

    @FXML
    private void handleReveal() {
        if (selectedEntry == null) {
            return;
        }
        if (passwordVisible) {
            detailPassword.setText(MASK);
            passwordVisible = false;
            revealButton.setText("Показать");
            return;
        }
        try {
            Optional<String> secret = vaultService.revealPassword(selectedEntry.getId());
            if (secret.isEmpty()) {
                notify("Этот режим не позволяет восстановить пароль.", true);
                return;
            }
            detailPassword.setText(secret.get());
            passwordVisible = true;
            revealButton.setText("Скрыть");
        } catch (AuthenticationException exception) {
            handleError(exception);
        } catch (SecureVaultException exception) {
            Dialogs.error(window(), "Не удалось показать пароль", exception.getMessage());
        }
    }

    /**
     * Обработчик кнопки «Копировать»: кладёт пароль в буфер обмена с автоочисткой.
     */

    @FXML
    private void handleCopy() {
        if (selectedEntry == null) {
            return;
        }
        try {
            Optional<String> secret = vaultService.revealPassword(selectedEntry.getId());
            if (secret.isEmpty()) {
                notify("Пароль хранится необратимо — копировать нечего.", true);
                return;
            }
            ClipboardUtil.copy(secret.get(), context.getConfig().getClipboardClearSeconds());
            notify("Пароль скопирован. Буфер обмена очистится через "
                    + context.getConfig().getClipboardClearSeconds() + " с.");
        } catch (AuthenticationException exception) {
            handleError(exception);
        } catch (SecureVaultException exception) {
            Dialogs.error(window(), "Не удалось скопировать пароль", exception.getMessage());
        }
    }

    /**
     * Обработчик кнопки «Проверить»: спрашивает пароль и сравнивает с сохранённым.
     */

    @FXML
    private void handleVerify() {
        if (selectedEntry == null) {
            return;
        }
        VaultEntry entry = selectedEntry;
        Dialogs.prompt(window(), "Проверка пароля",
                        "Введите пароль для записи «" + entry.getServiceName() + "»:", "Пароль")
                .ifPresent(candidate -> {
                    try {
                        boolean matches = vaultService.verifyPassword(entry.getId(), candidate);
                        notify(matches ? "Пароль совпадает с сохранённым." : "Пароль не совпадает.", !matches);
                    } catch (AuthenticationException exception) {
                        handleError(exception);
                    } catch (SecureVaultException exception) {
                        Dialogs.error(window(), "Не удалось проверить пароль", exception.getMessage());
                    }
                });
    }

    /**
     * Обработчик кнопки «Добавить»: открывает пустую форму и после сохранения
     * выбирает созданную запись.
     */

    @FXML
    private void handleAdd() {
        EntryFormController form = new EntryFormController(vaultService, null);
        form.show(window()).ifPresent(entry -> {
            reload();
            selectEntry(entry.getId());
            notify("Запись «" + entry.getServiceName() + "» добавлена.");
        });
    }

    /**
     * Обработчик кнопки «Изменить»: открывает форму с данными выбранной записи.
     */

    @FXML
    private void handleEdit() {
        if (selectedEntry == null) {
            notify("Сначала выберите запись в хранилище.", true);
            return;
        }
        EntryFormController form = new EntryFormController(vaultService, selectedEntry);
        form.show(window()).ifPresent(entry -> {
            reload();
            selectEntry(entry.getId());
            notify("Изменения сохранены.");
        });
    }

    /**
     * Обработчик кнопки «Удалить»: подтверждает действие и удаляет запись.
     */

    @FXML
    private void handleDelete() {
        if (selectedEntry == null) {
            notify("Сначала выберите запись в хранилище.", true);
            return;
        }
        VaultEntry entry = selectedEntry;
        boolean confirmed = Dialogs.confirm(window(), "Удаление записи",
                "Удалить запись «" + entry.getServiceName() + "»? Действие необратимо.", "Удалить", true);
        if (!confirmed) {
            return;
        }
        try {
            vaultService.delete(entry.getId());
            clearDetails();
            reload();
            notify("Запись «" + entry.getServiceName() + "» удалена.");
        } catch (AuthenticationException exception) {
            handleError(exception);
        } catch (SecureVaultException exception) {
            Dialogs.error(window(), "Не удалось удалить запись", exception.getMessage());
        }
    }

    /**
     * Обработчик кнопки «Настройки защиты»: открывает окно с параметрами криптографии.
     */

    @FXML
    private void handleOpenSettings() {
        SettingsController settings = new SettingsController(context, session);
        settings.show(window());
    }

    /**
     * Обработчик кнопки «Выйти»: подтверждает выход и завершает сессию.
     */

    @FXML
    private void handleLogout() {
        boolean confirmed = Dialogs.confirm(window(), "Выход",
                "Завершить сеанс и вернуться к окну входа?", "Выйти");
        if (confirmed) {
            context.logout(session);
        }
    }

    /**
     * Выбирает запись по идентификатору среди построенных ячеек.
     *
     * @param entryId идентификатор записи
     */

    private void selectEntry(long entryId) {
        entryGrid.getChildren().stream()
                .map(Node::getUserData)
                .filter(VaultEntry.class::isInstance)
                .map(VaultEntry.class::cast)
                .filter(entry -> entry.getId() == entryId)
                .findFirst()
                .ifPresent(this::select);
    }

    /**
     * Показывает или скрывает узел вместе с его местом в раскладке.
     *
     * @param node    узел интерфейса
     * @param visible {@code true}, если узел должен быть виден
     */

    private static void show(Node node, boolean visible) {
        node.setVisible(visible);
        node.setManaged(visible);
    }

    /**
     * Показывает уведомление об успешном действии.
     *
     * @param message текст уведомления
     */

    private void notify(String message) {
        Dialogs.toast(window(), message, false);
    }

    /**
     * Показывает уведомление с указанным типом.
     *
     * @param message текст уведомления
     * @param failure {@code true} для сообщения об ошибке
     */

    private void notify(String message, boolean failure) {
        Dialogs.toast(window(), message, failure);
    }

    /**
     * Реагирует на завершённую сессию: показывает сообщение и возвращает вход.
     *
     * @param exception исключение с пояснением причины
     */

    private void handleError(AuthenticationException exception) {
        Dialogs.error(window(), "Сессия завершена", exception.getMessage());
        context.logout(session);
    }

    /**
     * Возвращает окно главного экрана для диалогов и уведомлений.
     *
     * @return окно или {@code null}, если сцена ещё не создана
     */
    private Window window() {
        return entryGrid.getScene() == null ? null : entryGrid.getScene().getWindow();
    }
}
