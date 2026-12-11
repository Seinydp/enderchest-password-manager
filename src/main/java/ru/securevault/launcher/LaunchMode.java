package ru.securevault.launcher;

/**
 * Способ запуска приложения: в текущей JVM или в дочернем процессе.
 *
 * <p>JavaFX нельзя держать в манифесте {@code Class-Path}: набор нативных
 * библиотек зависит от платформы, и «универсальный» class-path загрузит чужой
 * native-код. Поэтому JAR без JavaFX в class-path перезапускает себя в дочерней
 * JVM с {@code --module-path} на каталог нужной платформы, а при запуске из IDE
 * или {@code gradlew run} приложение стартует в текущем процессе.</p>
 */
public enum LaunchMode {

    /** JavaFX уже доступен в class-path: приложение запускается в этой JVM. */
    IN_PROCESS,

    /** JavaFX в class-path нет: нужен дочерний процесс с module-path. */
    CHILD_PROCESS;

    /**
     * Выбирает способ запуска по наличию JavaFX в class-path.
     *
     * @param javaFxOnClasspath {@code true}, если класс JavaFX уже загружается
     * @return режим запуска приложения
     */
    public static LaunchMode select(boolean javaFxOnClasspath) {
        return javaFxOnClasspath ? IN_PROCESS : CHILD_PROCESS;
    }
}
