package ru.securevault;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.CodeSource;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import ru.securevault.launcher.LaunchMode;
import ru.securevault.launcher.PlatformResolver;

/**
 * Лаунчер EnderChest: выбирает способ запуска и, если нужно, перезапускает
 * приложение в дочерней JVM с правильным набором библиотек JavaFX.
 *
 * <p>JavaFX поставляется отдельными JAR-файлами под каждую платформу, а нативные
 * библиотеки несовместимы между системами. Поэтому в манифесте JAR остаются
 * только общие зависимости ({@code lib/}), а JavaFX подключается модулями из
 * каталога {@code lib-win}, {@code lib-linux}, {@code lib-mac} или
 * {@code lib-mac-aarch64} — того, который соответствует текущей системе.</p>
 *
 * <p>Класс не импортирует JavaFX: обращение к {@code javafx.application.Application}
 * произошло бы до проверки и привело бы к {@link NoClassDefFoundError}.</p>
 */
public final class Main {

    /** Имя класса, наличие которого означает, что JavaFX уже в class-path. */
    private static final String JAVAFX_CLASS = "javafx.application.Application";

    /** Класс JavaFX-точки входа, вызываемый в текущем процессе. */
    private static final String APP_MAIN_CLASS = "ru.securevault.AppMain";

    /** Имя каталога с общими библиотеками дистрибутива. */
    private static final String SHARED_LIB_DIR = "lib";

    /** Размер отступа для перечисления найденных каталогов в сообщениях. */
    private static final String BULLET = "  - ";

    /**
     * Закрытый конструктор: класс содержит только точку входа лаунчера.
     */
    private Main() {
    }

    /**
     * Точка входа JAR: запускает приложение и завершает процесс кодом результата.
     *
     * @param args аргументы командной строки, передаются приложению
     */
    public static void main(String[] args) {
        int exitCode = run(args);
        if (exitCode != 0) {
            System.exit(exitCode);
        }
    }

    /**
     * Выполняет запуск приложения выбранным способом.
     *
     * @param args аргументы командной строки
     * @return код выхода: 0 при успешном завершении приложения
     */
    static int run(String[] args) {
        int featureVersion = Runtime.version().feature();
        if (!PlatformResolver.isJavaSupported(featureVersion)) {
            printOldJava(featureVersion);
            return 1;
        }
        if (PlatformResolver.modeFor(isJavaFxAvailable()) == LaunchMode.IN_PROCESS) {
            return launchInProcess(args);
        }
        return launchChild(args);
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
     * Запускает приложение в текущей JVM через отражение.
     *
     * <p>Отражение обязательно: прямое обращение к {@code AppMain} заставило бы
     * загрузчик разрешить ссылки на JavaFX, которых в class-path может не быть.</p>
     *
     * @param args аргументы командной строки
     * @return код выхода приложения
     */
    private static int launchInProcess(String[] args) {
        try {
            Class<?> appMain = Class.forName(APP_MAIN_CLASS);
            Method launch = appMain.getMethod("main", String[].class);
            launch.invoke(null, (Object) args);
            return 0;
        } catch (ClassNotFoundException | NoSuchMethodException | IllegalAccessException
                 | InvocationTargetException error) {
            printInProcessFailure(error);
            return 1;
        }
    }

    /**
     * Запускает приложение в дочерней JVM с JavaFX на module-path.
     *
     * @param args аргументы командной строки
     * @return код выхода дочернего процесса
     */
    private static int launchChild(String[] args) {
        Path jar = locateOwnJar();
        if (jar == null) {
            printJarNotFound();
            return 1;
        }
        String directory = PlatformResolver.directoryFor(osName(), osArch());
        if (directory == null) {
            printUnsupportedPlatform(jar.getParent());
            return 1;
        }
        Path javaFxDir = jar.getParent().resolve(directory);
        if (!Files.isDirectory(javaFxDir)) {
            printMissingJavaFx(jar, javaFxDir);
            return 1;
        }
        String javaExecutable = javaExecutable().toString();
        String sharedLib = jar.getParent().resolve(SHARED_LIB_DIR).toString();
        List<String> command = PlatformResolver.childCommand(javaExecutable, jar.toString(), sharedLib,
                javaFxDir.toString(), new ArrayList<>(Arrays.asList(args)));
        return runChild(command);
    }

    /**
     * Запускает дочерний процесс, ждёт его завершения и завершает его при
     * остановке лаунчера.
     *
     * @param command командная строка дочерней JVM
     * @return код выхода дочернего процесса
     */
    private static int runChild(List<String> command) {
        ProcessBuilder builder = new ProcessBuilder(command).inheritIO();
        try {
            Process child = builder.start();
            Thread hook = new Thread(() -> stopChild(child), "enderchest-launcher-stop");
            Runtime.getRuntime().addShutdownHook(hook);
            int exitCode = child.waitFor();
            removeHook(hook);
            return exitCode;
        } catch (IOException error) {
            printChildFailure(command, error);
            return 1;
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            return 1;
        }
    }

    /**
     * Завершает дочерний процесс, если он ещё работает.
     *
     * @param child процесс JavaFX
     */
    private static void stopChild(Process child) {
        if (child.isAlive()) {
            child.destroy();
        }
    }

    /**
     * Снимает обработчик завершения после нормальной остановки приложения.
     *
     * @param hook ранее зарегистрированный обработчик
     */
    private static void removeHook(Thread hook) {
        try {
            Runtime.getRuntime().removeShutdownHook(hook);
        } catch (IllegalStateException alreadyStopping) {
            // JVM уже завершается — обработчик отработает сам.
        }
    }

    /**
     * Находит JAR, из которого запущен лаунчер.
     *
     * @return путь к JAR или {@code null}, если путь определить не удалось
     */
    private static Path locateOwnJar() {
        try {
            CodeSource source = Main.class.getProtectionDomain().getCodeSource();
            if (source == null) {
                return null;
            }
            Path location = Path.of(source.getLocation().toURI());
            return Files.isRegularFile(location) ? location : null;
        } catch (URISyntaxException | RuntimeException error) {
            return null;
        }
    }

    /**
     * Возвращает путь к исполняемому файлу Java текущей JVM.
     *
     * @return путь {@code <java.home>/bin/java[.exe]}
     */
    private static Path javaExecutable() {
        String executable = isWindows() ? "java.exe" : "java";
        return Path.of(System.getProperty("java.home"), "bin", executable);
    }

    /**
     * Проверяет, что приложение запущено на Windows.
     *
     * @return {@code true} для Windows
     */
    private static boolean isWindows() {
        return osName().toLowerCase(Locale.ROOT).contains("win");
    }

    /**
     * Возвращает системное свойство {@code os.name}.
     *
     * @return название операционной системы
     */
    private static String osName() {
        return System.getProperty("os.name", "");
    }

    /**
     * Возвращает системное свойство {@code os.arch}.
     *
     * @return архитектура процессора
     */
    private static String osArch() {
        return System.getProperty("os.arch", "");
    }

    /**
     * Перечисляет каталоги {@code lib-*} рядом с JAR для сообщения об ошибке.
     *
     * @param home каталог дистрибутива
     * @return строки с именами каталогов или пояснение, что их нет
     */
    private static String listJavaFxDirectories(Path home) {
        if (home == null || !Files.isDirectory(home)) {
            return BULLET + "каталог дистрибутива не найден";
        }
        try (Stream<Path> entries = Files.list(home)) {
            List<String> names = entries.filter(Files::isDirectory)
                    .map(path -> path.getFileName().toString())
                    .filter(name -> name.startsWith("lib-"))
                    .sorted()
                    .toList();
            if (names.isEmpty()) {
                return BULLET + "каталогов lib-* рядом с JAR нет";
            }
            return String.join(System.lineSeparator(), names.stream().map(name -> BULLET + name).toList());
        } catch (IOException error) {
            return BULLET + "не удалось прочитать каталог: " + error.getMessage();
        }
    }

    /**
     * Печатает сообщение о слишком старой версии Java.
     *
     * @param featureVersion найденная версия Java
     */
    private static void printOldJava(int featureVersion) {
        String message = """
                EnderChest: нужна Java 21 или новее, найдена %d.
                Установите Java 21 и запустите приложение снова:
                  Windows        winget install EclipseAdoptium.Temurin.21.JRE
                  Arch           sudo pacman -S jdk21-openjdk
                  Debian/Ubuntu  sudo apt install openjdk-21-jre
                  Fedora         sudo dnf install java-21-openjdk
                  macOS          brew install openjdk@21
                """.formatted(featureVersion);
        System.err.print(message);
    }

    /**
     * Печатает сообщение о неподдерживаемой платформе.
     *
     * @param home каталог дистрибутива с библиотеками
     */
    private static void printUnsupportedPlatform(Path home) {
        String message = """
                EnderChest: платформа %s не поддерживается.
                Нужна Windows, Linux (x86-64) или macOS (Intel либо Apple Silicon).
                Найдены каталоги библиотек JavaFX:
                %s
                """.formatted(PlatformResolver.describePlatform(osName(), osArch()), listJavaFxDirectories(home));
        System.err.print(message);
    }

    /**
     * Печатает сообщение об отсутствии каталога JavaFX нужной платформы.
     *
     * @param jar путь к JAR приложения
     * @param expected ожидаемый каталог библиотек JavaFX
     */
    private static void printMissingJavaFx(Path jar, Path expected) {
        String message = """
                EnderChest: рядом с JAR не найден каталог библиотек JavaFX.
                Ожидался: %s
                Найдены каталоги:
                %s
                Скачайте универсальный архив целиком (zip или tar.gz) и запускайте JAR из его каталога.
                """.formatted(expected, listJavaFxDirectories(jar.getParent()));
        System.err.print(message);
    }

    /**
     * Печатает сообщение о невозможности определить путь к JAR.
     */
    private static void printJarNotFound() {
        System.err.print("""
                EnderChest: не удалось определить путь к JAR приложения.
                Запускайте приложение из папки дистрибутива: ./EnderChest.sh или EnderChest.bat.
                """);
    }

    /**
     * Печатает сообщение об ошибке запуска приложения в текущем процессе.
     *
     * @param error причина сбоя
     */
    private static void printInProcessFailure(ReflectiveOperationException error) {
        Throwable cause = error.getCause() == null ? error : error.getCause();
        System.err.println("EnderChest: не удалось запустить приложение: " + cause);
    }

    /**
     * Печатает сообщение о том, что дочерний процесс не запустился.
     *
     * @param command командная строка, которую не удалось выполнить
     * @param error причина сбоя
     */
    private static void printChildFailure(List<String> command, IOException error) {
        String message = """
                EnderChest: не удалось запустить JavaFX-приложение.
                Команда: %s
                Причина: %s
                Проверьте, что JAVA_HOME указывает на Java 21 и каталоги lib-* распакованы рядом с JAR.
                """.formatted(String.join(" ", command), error.getMessage());
        System.err.print(message);
    }
}
