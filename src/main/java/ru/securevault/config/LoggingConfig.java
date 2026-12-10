package ru.securevault.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.appender.ConsoleAppender;
import org.apache.logging.log4j.core.config.Configuration;
import org.apache.logging.log4j.core.config.builder.api.AppenderComponentBuilder;
import org.apache.logging.log4j.core.config.builder.api.ConfigurationBuilder;
import org.apache.logging.log4j.core.config.builder.api.ConfigurationBuilderFactory;
import org.apache.logging.log4j.core.config.builder.api.LayoutComponentBuilder;
import org.apache.logging.log4j.core.config.builder.api.RootLoggerComponentBuilder;
import org.apache.logging.log4j.core.config.builder.impl.BuiltConfiguration;

import ru.securevault.exception.ConfigurationException;

/**
 * Настройка Log4j2 при старте приложения.
 *
 * <p>Конфигурация создаётся программно, чтобы каталог журналов можно было
 * задать через {@link AppConfig} (в том числе временный каталог в тестах).
 * Уровень корневого логгера — {@code INFO}: сообщения {@code WARN} и
 * {@code ERROR} проходят всегда, отладочные — отключены.</p>
 *
 * <p>Вывод дублируется в консоль и в файл {@code securevault.log};
 * при достижении 10 МБ файл ротируется. Секреты (пароли, ключи, шифротекст)
 * в журнал не пишутся — это обеспечивается методами {@code toString}
 * моделей и дисциплиной логирования.</p>
 */
public final class LoggingConfig {

    private static final Logger LOG = LogManager.getLogger(LoggingConfig.class);

    private static final String PATTERN = "%d{yyyy-MM-dd HH:mm:ss.SSS} %-5level [%t] %c{1.} - %msg%n";
    private static final String LOG_FILE_NAME = "securevault.log";

    /**
     * Закрытый конструктор: класс утилитный, экземпляры не создаются.
     */
    private LoggingConfig() {
    }

    /**
     * Инициализирует журналирование в консоль и файл.
     *
     * <p>Метод только собирает конфигурацию из небольших вспомогательных
     * методов: каталог журналов, общий layout, два аппендера и корневой
     * логгер. Так каждый шаг настройки остаётся коротким и проверяемым.</p>
     *
     * @param config настройки приложения (используется каталог журналов)
     * @throws ConfigurationException если каталог журналов недоступен
     */
    public static void initialize(AppConfig config) {
        Path logDirectory = config.getLogDirectory();
        ensureLogDirectory(logDirectory);
        Path logFile = logDirectory.resolve(LOG_FILE_NAME);
        Path archivePattern = logDirectory.resolve("securevault-%d{yyyy-MM-dd}-%i.log.gz");

        ConfigurationBuilder<BuiltConfiguration> builder = ConfigurationBuilderFactory.newConfigurationBuilder();
        builder.setStatusLevel(Level.ERROR);
        builder.setConfigurationName("EnderChest");

        LayoutComponentBuilder layout = createLayout(builder);
        builder.add(createConsoleAppender(builder, layout));
        builder.add(createFileAppender(builder, layout, logFile, archivePattern));
        builder.add(createRootLogger(builder));

        Configuration configuration = builder.build();
        LoggerContext context = (LoggerContext) LogManager.getContext(false);
        context.start(configuration);
        LOG.info("Журналирование запущено. Файл: {}", logFile);
    }

    /**
     * Создаёт каталог журналов, если его ещё нет.
     *
     * @param logDirectory каталог для файлов журнала
     * @throws ConfigurationException если каталог создать не удалось
     */
    private static void ensureLogDirectory(Path logDirectory) {
        try {
            Files.createDirectories(logDirectory);
        } catch (IOException exception) {
            throw new ConfigurationException(
                    "Не удалось создать каталог журналов " + logDirectory, exception);
        }
    }

    /**
     * Создаёт общий layout для всех аппендеров.
     *
     * @param builder строящаяся конфигурация Log4j2
     * @return компонент форматирования строки журнала
     */
    private static LayoutComponentBuilder createLayout(ConfigurationBuilder<BuiltConfiguration> builder) {
        return builder.newLayout("PatternLayout").addAttribute("pattern", PATTERN);
    }

    /**
     * Создаёт консольный аппендер, который печатает журнал в стандартный вывод.
     *
     * @param builder строящаяся конфигурация Log4j2
     * @param layout  компонент форматирования строки журнала
     * @return описание консольного аппендера
     */
    private static AppenderComponentBuilder createConsoleAppender(ConfigurationBuilder<BuiltConfiguration> builder,
                                                                 LayoutComponentBuilder layout) {
        AppenderComponentBuilder console = builder.newAppender("Console", "CONSOLE")
                .addAttribute("target", ConsoleAppender.Target.SYSTEM_OUT);
        console.add(layout);
        return console;
    }

    /**
     * Создаёт файловый аппендер с ротацией по достижении 10 МБ.
     *
     * @param builder        строящаяся конфигурация Log4j2
     * @param layout         компонент форматирования строки журнала
     * @param logFile        путь к текущему файлу журнала
     * @param archivePattern шаблон имён архивных файлов
     * @return описание файлового аппендера
     */
    private static AppenderComponentBuilder createFileAppender(ConfigurationBuilder<BuiltConfiguration> builder,
                                                               LayoutComponentBuilder layout,
                                                               Path logFile,
                                                               Path archivePattern) {
        AppenderComponentBuilder file = builder.newAppender("File", "RollingFile")
                .addAttribute("fileName", logFile.toString())
                .addAttribute("filePattern", archivePattern.toString())
                .addAttribute("append", true)
                .addAttribute("immediateFlush", true);
        file.add(layout);
        file.addComponent(builder.newComponent("SizeBasedTriggeringPolicy").addAttribute("size", "10 MB"));
        return file;
    }

    /**
     * Создаёт корневой логгер уровня {@code INFO} с двумя аппендерами.
     *
     * @param builder строящаяся конфигурация Log4j2
     * @return описание корневого логгера
     */
    private static RootLoggerComponentBuilder createRootLogger(ConfigurationBuilder<BuiltConfiguration> builder) {
        return builder.newRootLogger(Level.INFO)
                .add(builder.newAppenderRef("Console"))
                .add(builder.newAppenderRef("File"));
    }

    /**
     * Возвращает путь к файлу журнала.
     *
     * @param config настройки приложения
     * @return путь к {@code securevault.log}
     */
    public static Path getLogFile(AppConfig config) {
        return config.getLogDirectory().resolve(LOG_FILE_NAME);
    }

    /**
     * Завершает работу Log4j2 (используется в тестах и при закрытии приложения).
     */
    public static void shutdown() {
        if (LogManager.getContext(false) instanceof LoggerContext context) {
            context.stop();
        }
    }
}
