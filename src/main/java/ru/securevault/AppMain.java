package ru.securevault;

import javafx.application.Application;

/**
 * Точка входа JavaFX: единственное место, где вызывается
 * {@link Application#launch(Class, String...)}.
 *
 * <p>Класс отделён от {@link Main} намеренно. {@code Main} — лаунчер без
 * импортов JavaFX: он либо запускает приложение в текущей JVM, если JavaFX уже
 * есть в class-path, либо перезапускает JAR в дочерней JVM с
 * {@code --module-path}. Если бы {@code Main} сам ссылался на JavaFX, JVM
 * попыталась бы загрузить эти классы до проверки и упала бы с
 * {@link NoClassDefFoundError}.</p>
 */
public final class AppMain {

    /**
     * Закрытый конструктор: класс содержит только точку входа.
     */
    private AppMain() {
    }

    /**
     * Запускает графический интерфейс EnderChest.
     *
     * <p>Метод вызывается либо напрямую ({@code gradlew run}), либо лаунчером
     * {@link Main} в дочернем процессе, где JavaFX подключён модулями.</p>
     *
     * @param args аргументы командной строки, передаются в приложение
     */
    public static void main(String[] args) {
        Application.launch(SecureVaultApp.class, args);
    }
}
