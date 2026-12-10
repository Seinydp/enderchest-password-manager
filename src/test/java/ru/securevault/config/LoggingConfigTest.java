package ru.securevault.config;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LoggingConfigTest {

    @Test
    @DisplayName("Логирование: сообщения INFO и WARN попадают в файл журнала")
    void writesMessagesToLogFile(@TempDir Path tempDir) throws Exception {
        Properties properties = new Properties();
        properties.setProperty("logging.directory", tempDir.toString());
        properties.setProperty("database.path", tempDir.resolve("securevault.db").toString());
        AppConfig config = AppConfig.fromProperties(properties);

        LoggingConfig.initialize(config);
        Logger logger = LogManager.getLogger(LoggingConfigTest.class);
        logger.info("контрольная запись журнала");
        logger.warn("предупреждение журнала");
        logger.error("ошибка журнала");
        LoggingConfig.shutdown();

        Path logFile = LoggingConfig.getLogFile(config);
        assertTrue(Files.exists(logFile), "файл журнала должен быть создан");
        String content = Files.readString(logFile, StandardCharsets.UTF_8);
        assertTrue(content.contains("контрольная запись журнала"));
        assertTrue(content.contains("WARN"));
        assertTrue(content.contains("ERROR"));
    }

    @Test
    @DisplayName("Логирование: путь к файлу строится от каталога настроек")
    void resolvesLogFile(@TempDir Path tempDir) {
        Properties properties = new Properties();
        properties.setProperty("logging.directory", tempDir.toString());
        AppConfig config = AppConfig.fromProperties(properties);
        assertTrue(LoggingConfig.getLogFile(config).startsWith(tempDir));
        assertTrue(LoggingConfig.getLogFile(config).toString().endsWith("securevault.log"));
    }
}
