package ru.securevault.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Тесты правил запуска: выбор каталога JavaFX по платформе и сборка команды
 * дочерней JVM.
 *
 * <p>Логика вынесена в {@link PlatformResolver} без обращения к файловой
 * системе и процессам, поэтому все ветки проверяются обычными модульными
 * тестами, в том числе неподдерживаемые платформы и параметры Java.</p>
 */
class PlatformResolverTest {

    /** Путь к java в тестах: значение не влияет на разбор аргументов. */
    private static final String JAVA = "/usr/lib/jvm/java-21/bin/java";

    /** Путь к JAR приложения в тестах. */
    private static final String JAR = "/opt/enderchest/EnderChest-1.0.2.jar";

    /** Путь к каталогу общих библиотек в тестах. */
    private static final String LIB = "/opt/enderchest/lib";

    /** Путь к каталогу JavaFX в тестах. */
    private static final String JAVAFX = "/opt/enderchest/lib-linux";

    /**
     * Проверяет выбор каталога для Windows.
     */
    @Test
    @DisplayName("Windows x86-64 -> lib-win")
    void windowsUsesLibWin() {
        assertEquals(PlatformResolver.DIR_WINDOWS, PlatformResolver.directoryFor("Windows 11", "amd64"));
        assertEquals(PlatformResolver.DIR_WINDOWS, PlatformResolver.directoryFor("Windows Server 2022", "x86_64"));
    }

    /**
     * Проверяет выбор каталога для Linux x86-64.
     */
    @Test
    @DisplayName("Linux x86-64 -> lib-linux")
    void linuxUsesLibLinux() {
        assertEquals(PlatformResolver.DIR_LINUX, PlatformResolver.directoryFor("Linux", "amd64"));
        assertEquals(PlatformResolver.DIR_LINUX, PlatformResolver.directoryFor("Linux", "x86_64"));
    }

    /**
     * Проверяет выбор каталога для macOS на Intel.
     */
    @Test
    @DisplayName("macOS x86-64 -> lib-mac")
    void macOSIntelUsesLibMac() {
        assertEquals(PlatformResolver.DIR_MACOS, PlatformResolver.directoryFor("Mac OS X", "x86_64"));
        assertEquals(PlatformResolver.DIR_MACOS, PlatformResolver.directoryFor("Darwin", "amd64"));
    }

    /**
     * Проверяет выбор каталога для macOS на Apple Silicon.
     */
    @Test
    @DisplayName("macOS arm64 -> lib-mac-aarch64")
    void macOSArmUsesLibMacAarch64() {
        assertEquals(PlatformResolver.DIR_MACOS_ARM, PlatformResolver.directoryFor("Mac OS X", "aarch64"));
        assertEquals(PlatformResolver.DIR_MACOS_ARM, PlatformResolver.directoryFor("Mac OS X", "arm64"));
    }

    /**
     * Проверяет отказ для неподдерживаемой операционной системы.
     */
    @Test
    @DisplayName("Неподдерживаемая ОС -> null")
    void unknownOsIsRejected() {
        assertNull(PlatformResolver.directoryFor("FreeBSD", "amd64"));
        assertNull(PlatformResolver.directoryFor("SunOS", "sparc"));
    }

    /**
     * Проверяет отказ для неподдерживаемой архитектуры.
     */
    @Test
    @DisplayName("Неподдерживаемая архитектура -> null")
    void unknownArchIsRejected() {
        assertNull(PlatformResolver.directoryFor("Linux", "ppc64le"));
        assertNull(PlatformResolver.directoryFor("Linux", "aarch64"));
        assertNull(PlatformResolver.directoryFor("Mac OS X", "ppc"));
    }

    /**
     * Проверяет устойчивость к пустым и {@code null}-значениям свойств.
     */
    @Test
    @DisplayName("Пустые свойства ОС -> null без исключения")
    void blankPropertiesAreRejected() {
        assertNull(PlatformResolver.directoryFor(null, null));
        assertNull(PlatformResolver.directoryFor("", ""));
        assertNull(PlatformResolver.directoryFor("Linux", null));
    }

    /**
     * Проверяет минимальную версию Java.
     */
    @Test
    @DisplayName("Java 17 отклоняется, Java 21 и новее принимаются")
    void javaVersionIsChecked() {
        assertFalse(PlatformResolver.isJavaSupported(17));
        assertFalse(PlatformResolver.isJavaSupported(20));
        assertTrue(PlatformResolver.isJavaSupported(21));
        assertTrue(PlatformResolver.isJavaSupported(22));
        assertEquals(21, PlatformResolver.MIN_JAVA_FEATURE);
    }

    /**
     * Проверяет выбор режима запуска.
     */
    @Test
    @DisplayName("JavaFX в class-path -> запуск в том же процессе")
    void launchModeDependsOnJavaFx() {
        assertEquals(LaunchMode.IN_PROCESS, PlatformResolver.modeFor(true));
        assertEquals(LaunchMode.IN_PROCESS, LaunchMode.select(true));
        assertEquals(LaunchMode.CHILD_PROCESS, PlatformResolver.modeFor(false));
    }

    /**
     * Проверяет структуру команды дочерней JVM.
     */
    @Test
    @DisplayName("Команда содержит module-path, add-modules и класс AppMain")
    void childCommandHasJavaFxModulePath() {
        List<String> command = PlatformResolver.childCommand(JAVA, JAR, LIB, JAVAFX, List.of());
        assertEquals(JAVA, command.get(0));
        assertEquals("--module-path", command.get(1));
        assertEquals(JAVAFX, command.get(2));
        assertEquals("--add-modules", command.get(3));
        assertEquals(PlatformResolver.JAVAFX_MODULES, command.get(4));
        assertEquals("-cp", command.get(5));
        assertEquals(PlatformResolver.APP_MAIN_CLASS, command.get(7));
        assertEquals(8, command.size());
    }

    /**
     * Проверяет разделитель путей в значении class-path.
     */
    @Test
    @DisplayName("Class-path собирается через File.pathSeparator")
    void classPathUsesSystemSeparator() {
        List<String> command = PlatformResolver.childCommand(JAVA, JAR, LIB, JAVAFX, List.of());
        String classPath = command.get(6);
        assertTrue(classPath.startsWith(JAR + File.pathSeparator),
                "ожидался разделитель " + File.pathSeparator + ", получено " + classPath);
        assertTrue(classPath.endsWith(File.separator + "*"), "ожидался шаблон lib/*, получено " + classPath);
    }

    /**
     * Проверяет сохранение путей с пробелами и кириллицей.
     */
    @Test
    @DisplayName("Пути с пробелами и кириллицей не теряются")
    void pathsWithSpacesAndCyrillicSurvive() {
        String jar = "/home/Иван Петров/EnderChest 1.0.2/EnderChest-1.0.2.jar";
        String javaFx = "/home/Иван Петров/EnderChest 1.0.2/lib-linux";
        List<String> command = PlatformResolver.childCommand(JAVA, jar, LIB, javaFx, List.of());
        assertEquals(javaFx, command.get(2));
        assertTrue(command.get(6).contains(jar), "путь к JAR должен остаться без изменений");
    }

    /**
     * Проверяет передачу аргументов приложения.
     */
    @Test
    @DisplayName("Аргументы приложения добавляются в конец команды")
    void applicationArgumentsAreAppended() {
        List<String> command = PlatformResolver.childCommand(JAVA, JAR, LIB, JAVAFX,
                List.of("--demo", "-Dsecurevault.database.path=/tmp/vault.db"));
        assertEquals(10, command.size());
        assertEquals("--demo", command.get(8));
        assertEquals("-Dsecurevault.database.path=/tmp/vault.db", command.get(9));
    }

    /**
     * Проверяет, что описание платформы содержит ОС и архитектуру.
     */
    @Test
    @DisplayName("Описание платформы содержит ОС и архитектуру")
    void platformDescriptionIsInformative() {
        String text = PlatformResolver.describePlatform("Linux", "amd64");
        assertTrue(text.contains("Linux"), text);
        assertTrue(text.contains("amd64"), text);
    }
}
