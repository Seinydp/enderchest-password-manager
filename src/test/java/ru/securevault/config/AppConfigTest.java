package ru.securevault.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import ru.securevault.exception.ConfigurationException;

class AppConfigTest {

    @Test
    @DisplayName("Конфигурация: значения по умолчанию соответствуют документации")
    void loadsDocumentedDefaults() {
        AppConfig config = AppConfig.load();
        assertEquals("EnderChest", config.getAppName());
        assertEquals(210_000, config.getMasterPbkdf2Iterations());
        assertEquals(120_000, config.getEntryPbkdf2Iterations());
        assertEquals(256, config.getPbkdf2KeyLengthBits());
        assertEquals(16, config.getSaltLengthBytes());
        assertEquals(256, config.getAesKeyLengthBits());
        assertEquals(12, config.getAesNonceLengthBytes());
        assertEquals(128, config.getAesTagLengthBits());
        assertEquals(16, config.getFeistelRounds());
        assertEquals(10, config.getMinMasterPasswordLength());
        assertEquals(3, config.getMinUsernameLength());
        assertEquals(32, config.getMaxUsernameLength());
        assertTrue(config.getDatabasePath().isAbsolute());
        assertEquals("securevault.db", config.getDatabasePath().getFileName().toString());
        assertNotNull(config.getLogDirectory());
    }

    @Test
    @DisplayName("Конфигурация: свойства переопределяют значения по умолчанию")
    void readsOverrides() {
        Properties properties = new Properties();
        properties.setProperty("security.pbkdf2.master.iterations", "5000");
        properties.setProperty("security.password.min.length", "14");
        properties.setProperty("app.version", "2.0.0");
        AppConfig config = AppConfig.fromProperties(properties);
        assertEquals(5_000, config.getMasterPbkdf2Iterations());
        assertEquals(14, config.getMinMasterPasswordLength());
        assertEquals("2.0.0", config.getAppVersion());
    }

    @Test
    @DisplayName("Конфигурация: нецелое значение отклоняется")
    void rejectsNonNumericValue() {
        Properties properties = new Properties();
        properties.setProperty("security.pbkdf2.master.iterations", "много");
        assertThrows(ConfigurationException.class, () -> AppConfig.fromProperties(properties));
    }

    @Test
    @DisplayName("Конфигурация: некорректная длина ключа AES отклоняется")
    void rejectsInvalidAesKeyLength() {
        Properties properties = new Properties();
        properties.setProperty("security.aes.key.length.bits", "200");
        assertThrows(ConfigurationException.class, () -> AppConfig.fromProperties(properties));
    }

    @Test
    @DisplayName("Конфигурация: нечётное число раундов Фейстеля отклоняется")
    void rejectsOddFeistelRounds() {
        Properties properties = new Properties();
        properties.setProperty("security.feistel.rounds", "15");
        assertThrows(ConfigurationException.class, () -> AppConfig.fromProperties(properties));
    }

    @Test
    @DisplayName("Конфигурация: противоречивые границы логина отклоняются")
    void rejectsInvalidUsernameBounds() {
        Properties properties = new Properties();
        properties.setProperty("security.username.min.length", "40");
        properties.setProperty("security.username.max.length", "10");
        assertThrows(ConfigurationException.class, () -> AppConfig.fromProperties(properties));
    }

    @Test
    @DisplayName("Конфигурация: рабочие каталоги создаются")
    void preparesDirectories(@TempDir Path tempDir) {
        Properties properties = new Properties();
        properties.setProperty("database.path", tempDir.resolve("db/securevault.db").toString());
        properties.setProperty("logging.directory", tempDir.resolve("logs").toString());
        AppConfig config = AppConfig.fromProperties(properties);
        config.prepareDirectories();
        assertTrue(Files.isDirectory(tempDir.resolve("db")));
        assertTrue(Files.isDirectory(tempDir.resolve("logs")));
    }

    @Test
    @DisplayName("Конфигурация: символ ~ раскрывается в домашний каталог")
    void expandsHomeDirectory() {
        Properties properties = new Properties();
        properties.setProperty("database.path", "~/.securevault-test/securevault.db");
        AppConfig config = AppConfig.fromProperties(properties);
        assertTrue(config.getDatabasePath().startsWith(Path.of(System.getProperty("user.home"))));
    }
}
