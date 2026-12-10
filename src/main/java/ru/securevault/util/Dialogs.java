package ru.securevault.util;

import java.util.Optional;

import javafx.animation.FadeTransition;
import javafx.animation.PauseTransition;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.TextInputDialog;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;
import javafx.util.Duration;

/**
 * Диалоги и всплывающие уведомления приложения.
 *
 * <p>Все окна оформлены в стиле EnderChest (Minecraft-inspired) через общую
 * таблицу стилей и пиксельную иконку сундука в заголовке.</p>
 */
public final class Dialogs {

    private static final double TOAST_LIFETIME_SECONDS = 2.8;
    private static final String ICON = "/ru/securevault/view/img/icon-enderchest-small.png";
    private static Image iconImage;
    private static Stage activeToast;

    /**
     * Закрытый конструктор: класс утилитный, экземпляры не создаются.
     */
    private Dialogs() {
    }

    /**
     * Показывает диалог ошибки.
     *
     * @param owner   окно-владелец (может быть {@code null})
     * @param header  заголовок
     * @param message текст ошибки
     */
    public static void error(Window owner, String header, String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.initOwner(owner);
        alert.setTitle("EnderChest");
        alert.setHeaderText(header);
        alert.setContentText(message);
        alert.setGraphic(icon());
        style(alert.getDialogPane());
        alert.showAndWait();
    }

    /**
     * Показывает диалог подтверждения.
     *
     * @param owner        окно-владелец
     * @param header       заголовок
     * @param message      вопрос
     * @param confirmLabel текст кнопки подтверждения
     * @return {@code true}, если пользователь подтвердил действие
     */
    public static boolean confirm(Window owner, String header, String message, String confirmLabel) {
        return confirm(owner, header, message, confirmLabel, false);
    }

    /**
     * Показывает диалог подтверждения с опциональной «опасной» кнопкой.
     *
     * @param owner        окно-владелец
     * @param header       заголовок
     * @param message      вопрос
     * @param confirmLabel текст кнопки подтверждения
     * @param danger       {@code true}, если действие необратимо (кнопка красная)
     * @return {@code true}, если пользователь подтвердил действие
     */
    public static boolean confirm(Window owner, String header, String message, String confirmLabel, boolean danger) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.initOwner(owner);
        alert.setTitle("EnderChest");
        alert.setHeaderText(header);
        alert.setContentText(message);
        alert.setGraphic(icon());
        ButtonType confirm = new ButtonType(confirmLabel, ButtonBar.ButtonData.OK_DONE);
        ButtonType cancel = new ButtonType("Отмена", ButtonBar.ButtonData.CANCEL_CLOSE);
        alert.getButtonTypes().setAll(confirm, cancel);
        style(alert.getDialogPane());
        if (danger) {
            alert.getDialogPane().lookupButton(confirm).getStyleClass().add("danger");
        }
        return alert.showAndWait().filter(button -> button == confirm).isPresent();
    }

    /**
     * Запрашивает у пользователя строку.
     *
     * @param owner      окно-владелец
     * @param header     заголовок
     * @param message    пояснение
     * @param promptText подсказка в поле ввода
     * @return введённое значение либо пустой {@link Optional}
     */
    public static Optional<String> prompt(Window owner, String header, String message, String promptText) {
        TextInputDialog dialog = new TextInputDialog();
        dialog.initOwner(owner);
        dialog.setTitle("EnderChest");
        dialog.setHeaderText(header);
        dialog.setContentText(message);
        dialog.setGraphic(icon());
        dialog.getEditor().setPromptText(promptText);
        ButtonType ok = new ButtonType("ОК", ButtonBar.ButtonData.OK_DONE);
        ButtonType cancel = new ButtonType("Отмена", ButtonBar.ButtonData.CANCEL_CLOSE);
        dialog.getDialogPane().getButtonTypes().setAll(ok, cancel);
        style(dialog.getDialogPane());
        return dialog.showAndWait();
    }

    /**
     * Показывает всплывающее уведомление в правом нижнем углу окна.
     *
     * <p>Уведомление живёт около трёх секунд и плавно исчезает. Одновременно
     * показывается только одно: предыдущее закрывается, чтобы сообщения
     * не накладывались друг на друга.</p>
     *
     * @param owner   окно-владелец, относительно которого позиционируется уведомление
     * @param message текст уведомления
     * @param failure {@code true} для сообщения об ошибке
     */
    public static void toast(Window owner, String message, boolean failure) {
        if (owner == null || message == null || message.isBlank()) {
            return;
        }
        closeActiveToast();

        Label label = createToastLabel(message, failure);
        StackPane root = new StackPane(label);
        Stage stage = showToastStage(owner, root);
        positionToast(owner, stage);
        activeToast = stage;
        scheduleToastHide(stage, root);
    }

    /**
     * Создаёт подпись уведомления с нужным оформлением.
     *
     * @param message текст уведомления
     * @param failure {@code true} для сообщения об ошибке
     * @return готовая подпись с переносами строк
     */
    private static Label createToastLabel(String message, boolean failure) {
        Label label = new Label(message);
        label.setWrapText(true);
        label.setMaxWidth(430);
        label.getStyleClass().addAll("toast", failure ? "toast-error" : "toast-success");
        return label;
    }

    /**
     * Создаёт и показывает прозрачное окно уведомления.
     *
     * @param owner окно-владелец
     * @param root  корневой узел с подписью
     * @return показанное окно
     */
    private static Stage showToastStage(Window owner, StackPane root) {
        Scene scene = new Scene(root);
        scene.setFill(Color.TRANSPARENT);
        scene.getStylesheets().add(ViewLoader.stylesheet());

        Stage stage = new Stage(StageStyle.TRANSPARENT);
        stage.initOwner(owner);
        stage.initModality(Modality.NONE);
        stage.setScene(scene);
        stage.show();
        return stage;
    }

    /**
     * Ставит окно уведомления в правый нижний угол окна-владельца.
     *
     * @param owner окно-владелец
     * @param stage окно уведомления
     */
    private static void positionToast(Window owner, Stage stage) {
        stage.setX(owner.getX() + owner.getWidth() - stage.getWidth() - 28);
        stage.setY(owner.getY() + owner.getHeight() - stage.getHeight() - 28);
    }

    /**
     * Запускает таймер: уведомление плавно исчезает и закрывается.
     *
     * @param stage окно уведомления
     * @param root  корневой узел, который анимируется
     */
    private static void scheduleToastHide(Stage stage, StackPane root) {
        PauseTransition hold = new PauseTransition(Duration.seconds(TOAST_LIFETIME_SECONDS));
        hold.setOnFinished(event -> {
            FadeTransition fade = new FadeTransition(Duration.millis(220), root);
            fade.setToValue(0);
            fade.setOnFinished(finished -> stage.close());
            fade.play();
        });
        hold.play();
    }

    /**
     * Закрывает ранее показанное уведомление, если оно ещё на экране.
     */
    private static void closeActiveToast() {
        if (activeToast != null) {
            activeToast.close();
            activeToast = null;
        }
    }

    /**
     * Возвращает иконку сундука Края для заголовка диалога.
     *
     * <p>Картинка загружается один раз и переиспользуется всеми диалогами.</p>
     *
     * @return готовый узел с иконкой 32×32
     */
    private static ImageView icon() {
        if (iconImage == null) {
            iconImage = new Image(Dialogs.class.getResource(ICON).toExternalForm(), 32, 32, true, false);
        }
        return new ImageView(iconImage);
    }

    /**
     * Применяет к диалогу общую таблицу стилей и класс оформления.
     *
     * @param pane панель диалога
     */
    private static void style(DialogPane pane) {
        pane.getStylesheets().add(ViewLoader.stylesheet());
        pane.getStyleClass().add("mc-dialog");
        pane.setMinWidth(440);
    }
}
