package ru.securevault.util;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;

import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.text.Font;

/**
 * Загрузка FXML-представлений с внедрением готового контроллера.
 *
 * <p>Контроллеры создаются вручную с зависимостями в конструкторе
 * (constructor injection), поэтому в FXML нет атрибута {@code fx:controller}:
 * загрузчик получает экземпляр через {@link FXMLLoader#setController(Object)}.
 * Все сцены автоматически получают общую таблицу стилей темы EnderChest,
 * а при первом обращении регистрируется пиксельный шрифт Minecraft Rus.</p>
 */
public final class ViewLoader {

    private static final String STYLESHEET = "/ru/securevault/view/css/app.css";
    /** Пиксельная гарнитура Minecraft Rus: латиница, кириллица и типографские знаки. */
    private static final String FONT_MINECRAFT = "/ru/securevault/view/fonts/MinecraftRus.ttf";

    static {
        loadFont(FONT_MINECRAFT);
    }

    /**
     * Закрытый конструктор: класс утилитный, экземпляры не создаются.
     * Шрифт регистрируется статическим блоком инициализации, поэтому
     * создавать объект загрузчика не требуется.
     */
    private ViewLoader() {
    }

    /**
     * Регистрирует шрифт из ресурсов, чтобы CSS мог обращаться к нему по имени
     * семейства. Отсутствие шрифта не считается ошибкой: тема откажется на
     * системную гарнитуру.
     *
     * @param resource путь к TTF-файлу в classpath
     */
    private static void loadFont(String resource) {
        try (InputStream stream = ViewLoader.class.getResourceAsStream(resource)) {
            if (stream != null) {
                Font.loadFont(stream, 14);
            }
        } catch (IOException ignored) {
            // шрифт недоступен — интерфейс останется на системной гарнитуре
        }
    }

    /**
     * Загружает FXML и привязывает к нему переданный контроллер.
     *
     * @param fxmlPath   абсолютный путь ресурса, например {@code /ru/securevault/view/login.fxml}
     * @param controller экземпляр контроллера
     * @return корневой узел представления
     * @throws IllegalStateException если ресурс не найден или FXML повреждён
     */
    public static Parent load(String fxmlPath, Object controller) {
        URL resource = ViewLoader.class.getResource(fxmlPath);
        if (resource == null) {
            throw new IllegalStateException("FXML-ресурс не найден: " + fxmlPath);
        }
        FXMLLoader loader = new FXMLLoader(resource);
        loader.setCharset(StandardCharsets.UTF_8);
        loader.setController(controller);
        try {
            Parent root = loader.load();
            root.getStylesheets().add(stylesheet());
            return root;
        } catch (IOException exception) {
            throw new IllegalStateException("Не удалось загрузить представление " + fxmlPath, exception);
        }
    }

    /**
     * Создаёт сцену с загруженным представлением и стилями.
     *
     * @param fxmlPath   путь к FXML
     * @param controller контроллер представления
     * @param width      ширина сцены
     * @param height     высота сцены
     * @return готовая сцена
     */
    public static Scene createScene(String fxmlPath, Object controller, double width, double height) {
        return new Scene(load(fxmlPath, controller), width, height);
    }

    /**
     * @return URL общей таблицы стилей
     */
    public static String stylesheet() {
        URL resource = ViewLoader.class.getResource(STYLESHEET);
        if (resource == null) {
            throw new IllegalStateException("Таблица стилей не найдена: " + STYLESHEET);
        }
        return resource.toExternalForm();
    }
}
