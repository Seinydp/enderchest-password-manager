package ru.securevault;

import javafx.application.Application;

/**
 * Точка входа приложения EnderChest.
 *
 * <p>Класс намеренно не наследует {@link Application}: запуск JavaFX вынесен
 * в {@link SecureVaultApp}, что позволяет собирать и запускать приложение
 * как обычный JAR (в том числе на JDK без модуля javafx.graphics в
 * class-path-режиме).</p>
 *
 * <p>Если JavaFX отсутствует в class-path, приложение не показывает стектрейс,
 * а печатает понятную подсказку и завершается с кодом 1: чаще всего это значит,
 * что JAR запущен без соседнего каталога {@code lib/}.</p>
 */
public final class Main {

    private static final String JAVAFX_CLASS = "javafx.application.Application";

    private static final String HINT_NO_JAVAFX = """
            EnderChest: не найдены классы JavaFX.
            Запускайте приложение из папки дистрибутива, где рядом с JAR лежит каталог lib/:
                EnderChest.bat            (Windows)
                ./EnderChest.sh           (Linux, macOS)
                java -jar EnderChest-1.0.0.jar
            """;

    /**
     * Закрытый конструктор: класс утилитный, экземпляры не создаются.
     */
    private Main() {
    }

    /**
     * Запускает графический интерфейс.
     *
     * <p>Перед запуском проверяется наличие JavaFX: без него
     * {@link Application#launch(Class, String...)} завершился бы ошибкой
     * {@link NoClassDefFoundError} с длинным стектрейсом.</p>
     *
     * @param args аргументы командной строки (не используются)
     */
    public static void main(String[] args) {
        if (!isJavaFxAvailable()) {
            exitWithHint();
            return;
        }
        try {
            Application.launch(SecureVaultApp.class, args);
        } catch (NoClassDefFoundError error) {
            exitWithHint();
        }
    }

    /**
     * Проверяет, доступны ли классы JavaFX в текущем class-path.
     *
     * @return {@code true}, если класс {@code javafx.application.Application} найден
     */
    private static boolean isJavaFxAvailable() {
        try {
            Class.forName(JAVAFX_CLASS, false, Main.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError error) {
            return false;
        }
    }

    /**
     * Печатает подсказку о запуске и завершает приложение с кодом 1.
     *
     * <p>Стектрейс намеренно не выводится: это не ошибка программы, а неверный
     * способ запуска.</p>
     */
    private static void exitWithHint() {
        System.err.print(HINT_NO_JAVAFX);
        System.exit(1);
    }
}