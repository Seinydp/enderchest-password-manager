package ru.securevault.launcher;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Чистые правила запуска: какой каталог JavaFX нужен платформе и как собрать
 * команду дочерней JVM.
 *
 * <p>Класс намеренно не работает с файловой системой и не запускает процессы:
 * на вход подаются строки {@code os.name}, {@code os.arch} и пути, на выходе
 * получаются имя каталога и список аргументов. Благодаря этому вся логика
 * выбора платформы покрывается обычными модульными тестами.</p>
 */
public final class PlatformResolver {

    /** Минимальная поддерживаемая версия Java (feature release). */
    public static final int MIN_JAVA_FEATURE = 21;

    /** Каталог библиотек JavaFX для Windows. */
    public static final String DIR_WINDOWS = "lib-win";

    /** Каталог библиотек JavaFX для Linux (x86-64). */
    public static final String DIR_LINUX = "lib-linux";

    /** Каталог библиотек JavaFX для macOS на процессорах Intel. */
    public static final String DIR_MACOS = "lib-mac";

    /** Каталог библиотек JavaFX для macOS на Apple Silicon. */
    public static final String DIR_MACOS_ARM = "lib-mac-aarch64";

    /** Класс, который запускает JavaFX в дочерней JVM. */
    public static final String APP_MAIN_CLASS = "ru.securevault.AppMain";

    /** Модули JavaFX, подключаемые в дочерней JVM. */
    public static final String JAVAFX_MODULES = "javafx.controls,javafx.fxml";

    /**
     * Закрытый конструктор: класс содержит только статические методы.
     */
    private PlatformResolver() {
    }

    /**
     * Определяет каталог библиотек JavaFX для указанной платформы.
     *
     * @param osName значение системного свойства {@code os.name}
     * @param osArch значение системного свойства {@code os.arch}
     * @return имя каталога {@code lib-*} или {@code null}, если платформа
     *         не поддерживается
     */
    public static String directoryFor(String osName, String osArch) {
        String os = normalize(osName);
        String arch = normalize(osArch);
        // Порядок важен: строка "darwin" содержит "win", поэтому macOS
        // проверяется раньше Windows.
        if (os.contains("mac") || os.contains("darwin")) {
            return isArm(arch) ? DIR_MACOS_ARM : (isX86(arch) ? DIR_MACOS : null);
        }
        if (os.contains("win")) {
            return DIR_WINDOWS;
        }
        if (os.contains("linux")) {
            return isX86(arch) ? DIR_LINUX : null;
        }
        return null;
    }

    /**
     * Описывает платформу для сообщений об ошибке.
     *
     * @param osName значение системного свойства {@code os.name}
     * @param osArch значение системного свойства {@code os.arch}
     * @return строка вида {@code "Linux (amd64)"}
     */
    public static String describePlatform(String osName, String osArch) {
        return String.valueOf(osName) + " (" + osArch + ")";
    }

    /**
     * Проверяет, достаточно ли свежая версия Java.
     *
     * @param featureVersion значение {@code Runtime.version().feature()}
     * @return {@code true}, если версия не ниже {@link #MIN_JAVA_FEATURE}
     */
    public static boolean isJavaSupported(int featureVersion) {
        return featureVersion >= MIN_JAVA_FEATURE;
    }

    /**
     * Выбирает способ запуска по наличию JavaFX в class-path.
     *
     * @param javaFxOnClasspath {@code true}, если классы JavaFX уже доступны
     * @return режим запуска приложения
     */
    public static LaunchMode modeFor(boolean javaFxOnClasspath) {
        return LaunchMode.select(javaFxOnClasspath);
    }

    /**
     * Собирает командную строку дочерней JVM с JavaFX на module-path.
     *
     * <p>Общие библиотеки передаются в class-path шаблоном {@code lib/*}: так
     * JVM загружает SQLite JDBC и Log4j2, а JavaFX приходит модулями, и
     * предупреждение «classes were loaded from unnamed module» не возникает.</p>
     *
     * @param javaExecutable путь к исполняемому файлу {@code java}
     * @param jarPath путь к JAR приложения
     * @param sharedLibDir каталог общих библиотек {@code lib}
     * @param javaFxDir каталог библиотек JavaFX выбранной платформы
     * @param applicationArgs аргументы командной строки приложения
     * @return неизменяемый список аргументов процесса
     */
    public static List<String> childCommand(String javaExecutable, String jarPath, String sharedLibDir,
                                            String javaFxDir, List<String> applicationArgs) {
        List<String> command = new ArrayList<>();
        command.add(javaExecutable);
        command.add("--module-path");
        command.add(javaFxDir);
        command.add("--add-modules");
        command.add(JAVAFX_MODULES);
        command.add("-cp");
        command.add(jarPath + File.pathSeparator + sharedLibDir + File.separator + "*");
        command.add(APP_MAIN_CLASS);
        command.addAll(applicationArgs);
        return List.copyOf(command);
    }

    /**
     * Проверяет, что архитектура относится к ARM.
     *
     * @param arch нормализованное значение {@code os.arch}
     * @return {@code true} для {@code aarch64}, {@code arm64} и {@code arm}
     */
    private static boolean isArm(String arch) {
        return arch.contains("aarch64") || arch.contains("arm64") || arch.contains("arm");
    }

    /**
     * Проверяет, что архитектура относится к x86.
     *
     * @param arch нормализованное значение {@code os.arch}
     * @return {@code true} для {@code x86_64}, {@code amd64}, {@code x86} и {@code i386}
     */
    private static boolean isX86(String arch) {
        return arch.contains("x86") || arch.contains("amd64") || arch.contains("i386") || arch.contains("i686");
    }

    /**
     * Приводит значение системного свойства к нижнему регистру без пробелов.
     *
     * @param value исходная строка, возможно {@code null}
     * @return нормализованная строка; для {@code null} — пустая строка
     */
    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }
}
