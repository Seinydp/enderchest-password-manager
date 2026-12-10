package ru.securevault.config;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Objects;
import java.util.Properties;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import ru.securevault.exception.ConfigurationException;

/**
 * Настройки приложения, загружаемые из ресурса {@code /config/application.properties}.
 *
 * <p>Класс неизменяем: значения читаются один раз при старте приложения и далее
 * передаются компонентам явно (constructor injection). Это упрощает тестирование —
 * тесты создают конфигурацию через {@link #fromProperties(Properties)} и не зависят
 * от файла ресурсов.</p>
 *
 * <p>Путь к базе данных можно переопределить системным свойством
 * {@code securevault.database.path} — это используется при запуске из консоли
 * и в сценариях резервного копирования.</p>
 */
public final class AppConfig {

    private static final Logger LOG = LogManager.getLogger(AppConfig.class);

    private static final String RESOURCE = "/config/application.properties";
    private static final String DATABASE_PATH_OVERRIDE = "securevault.database.path";

    private final String appName;
    private final String appVersion;
    private final Path databasePath;
    private final Path logDirectory;
    private final int masterPbkdf2Iterations;
    private final int entryPbkdf2Iterations;
    private final int pbkdf2KeyLengthBits;
    private final int saltLengthBytes;
    private final int aesKeyLengthBits;
    private final int aesNonceLengthBytes;
    private final int aesTagLengthBits;
    private final int md5SaltLengthBytes;
    private final int feistelRounds;
    private final int minMasterPasswordLength;
    private final int minUsernameLength;
    private final int maxUsernameLength;
    private final int clipboardClearSeconds;

    /**
     * Создаёт конфигурацию из набора свойств и сразу проверяет значения.
     *
     * <p>Значения по умолчанию совпадают с {@code application.properties},
     * поэтому неполный набор свойств (например, в тесте) остаётся валидным.</p>
     *
     * @param properties свойства приложения; отсутствующие ключи берутся по умолчанию
     * @throws ConfigurationException если какое-то значение некорректно
     */

    private AppConfig(Properties properties) {
        this.appName = properties.getProperty("app.name", "SecureVault").trim();
        this.appVersion = properties.getProperty("app.version", "1.0.0").trim();
        this.databasePath = resolvePath(properties.getProperty("database.path", "~/.securevault/securevault.db"));
        this.logDirectory = resolvePath(properties.getProperty("logging.directory", "~/.securevault/logs"));
        this.masterPbkdf2Iterations = readInt(properties, "security.pbkdf2.master.iterations", 210_000);
        this.entryPbkdf2Iterations = readInt(properties, "security.pbkdf2.entry.iterations", 120_000);
        this.pbkdf2KeyLengthBits = readInt(properties, "security.pbkdf2.key.length.bits", 256);
        this.saltLengthBytes = readInt(properties, "security.salt.length.bytes", 16);
        this.aesKeyLengthBits = readInt(properties, "security.aes.key.length.bits", 256);
        this.aesNonceLengthBytes = readInt(properties, "security.aes.nonce.length.bytes", 12);
        this.aesTagLengthBits = readInt(properties, "security.aes.tag.length.bits", 128);
        this.md5SaltLengthBytes = readInt(properties, "security.md5.salt.length.bytes", 16);
        this.feistelRounds = readInt(properties, "security.feistel.rounds", 16);
        this.minMasterPasswordLength = readInt(properties, "security.password.min.length", 10);
        this.minUsernameLength = readInt(properties, "security.username.min.length", 3);
        this.maxUsernameLength = readInt(properties, "security.username.max.length", 32);
        this.clipboardClearSeconds = readInt(properties, "security.clipboard.clear.seconds", 30);
        validate();
    }

    /**
     * Загружает конфигурацию из ресурса приложения.
     *
     * @return готовая конфигурация со значениями по умолчанию из ресурса
     * @throws ConfigurationException если ресурс отсутствует или не читается
     */
    public static AppConfig load() {
        Properties properties = new Properties();
        try (InputStream stream = AppConfig.class.getResourceAsStream(RESOURCE)) {
            if (stream == null) {
                throw new ConfigurationException("Не найден файл конфигурации " + RESOURCE);
            }
            properties.load(stream);
        } catch (IOException exception) {
            throw new ConfigurationException("Не удалось прочитать " + RESOURCE, exception);
        }

        String override = System.getProperty(DATABASE_PATH_OVERRIDE);
        if (override != null && !override.isBlank()) {
            properties.setProperty("database.path", override.trim());
            LOG.info("Путь к базе данных переопределён системным свойством {}: {}",
                    DATABASE_PATH_OVERRIDE, override.trim());
        }
        return new AppConfig(properties);
    }

    /**
     * Создаёт конфигурацию из произвольного набора свойств (используется в тестах).
     *
     * @param properties набор свойств; отсутствующие ключи получают значения по умолчанию
     * @return конфигурация на основе переданных свойств
     */
    public static AppConfig fromProperties(Properties properties) {
        Objects.requireNonNull(properties, "properties не должен быть null");
        return new AppConfig(properties);
    }

    /**
     * Проверяет, что все числовые параметры положительны и совместимы между собой.
     *
     * <p>Проверяются длина ключа AES, соотношение минимальной и максимальной длины
     * логина и чётность числа раундов Фейстеля: такие ошибки конфигурации лучше
     * обнаружить при старте, чем во время работы.</p>
     *
     * @throws ConfigurationException если параметры противоречат друг другу
     */

    private void validate() {
        requirePositive(masterPbkdf2Iterations, "security.pbkdf2.master.iterations");
        requirePositive(entryPbkdf2Iterations, "security.pbkdf2.entry.iterations");
        requirePositive(pbkdf2KeyLengthBits, "security.pbkdf2.key.length.bits");
        requirePositive(saltLengthBytes, "security.salt.length.bytes");
        requirePositive(aesNonceLengthBytes, "security.aes.nonce.length.bytes");
        requirePositive(aesTagLengthBits, "security.aes.tag.length.bits");
        requirePositive(md5SaltLengthBytes, "security.md5.salt.length.bytes");
        requirePositive(feistelRounds, "security.feistel.rounds");
        requirePositive(minMasterPasswordLength, "security.password.min.length");
        requirePositive(minUsernameLength, "security.username.min.length");
        requirePositive(maxUsernameLength, "security.username.max.length");
        requirePositive(clipboardClearSeconds, "security.clipboard.clear.seconds");
        if (aesKeyLengthBits != 128 && aesKeyLengthBits != 192 && aesKeyLengthBits != 256) {
            throw new ConfigurationException("Длина ключа AES должна быть 128, 192 или 256 бит");
        }
        if (minUsernameLength > maxUsernameLength) {
            throw new ConfigurationException("Минимальная длина логина больше максимальной");
        }
        if (feistelRounds % 2 != 0 || feistelRounds < 4) {
            throw new ConfigurationException("Число раундов Фейстеля должно быть чётным и не меньше 4");
        }
    }

    /**
     * Проверяет, что числовой параметр больше нуля.
     *
     * @param value значение параметра
     * @param key   имя параметра для сообщения об ошибке
     * @throws ConfigurationException если значение не положительное
     */

    private static void requirePositive(int value, String key) {
        if (value <= 0) {
            throw new ConfigurationException("Параметр " + key + " должен быть положительным, получено " + value);
        }
    }

    /**
     * Читает целочисленный параметр, подставляя значение по умолчанию.
     *
     * @param properties   набор свойств
     * @param key          имя параметра
     * @param defaultValue значение, если параметр не задан или пуст
     * @return разобранное значение
     * @throws ConfigurationException если значение не является целым числом
     */

    private static int readInt(Properties properties, String key, int defaultValue) {
        String raw = properties.getProperty(key);
        if (raw == null || raw.isBlank()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException exception) {
            throw new ConfigurationException("Параметр " + key + " не является целым числом: " + raw, exception);
        }
    }

    /**
     * Преобразует путь из конфигурации в абсолютный, раскрывая {@code ~}.
     *
     * @param rawValue путь, возможно начинающийся с {@code ~}
     * @return абсолютный нормализованный путь
     */
    private static Path resolvePath(String rawValue) {
        String value = rawValue.trim();
        if (value.startsWith("~")) {
            String home = System.getProperty("user.home");
            value = home + value.substring(1);
        }
        return Paths.get(value).toAbsolutePath().normalize();
    }

    /**
     * Создаёт каталог журналов, если он ещё не существует.
     *
     * @throws ConfigurationException если каталог создать не удалось
     */
    public void prepareDirectories() {
        try {
            Files.createDirectories(logDirectory);
            Path databaseDirectory = databasePath.getParent();
            if (databaseDirectory != null) {
                Files.createDirectories(databaseDirectory);
            }
        } catch (IOException exception) {
            throw new ConfigurationException("Не удалось создать рабочие каталоги приложения", exception);
        }
    }

    /** @return отображаемое имя приложения */
    public String getAppName() {
        return appName;
    }

    /** @return версия приложения */
    public String getAppVersion() {
        return appVersion;
    }

    /** @return абсолютный путь к файлу базы данных SQLite */
    public Path getDatabasePath() {
        return databasePath;
    }

    /** @return абсолютный путь к каталогу журналов */
    public Path getLogDirectory() {
        return logDirectory;
    }

    /** @return число итераций PBKDF2 при хешировании мастер-пароля */
    public int getMasterPbkdf2Iterations() {
        return masterPbkdf2Iterations;
    }

    /** @return число итераций PBKDF2 для режима хранения секретов */
    public int getEntryPbkdf2Iterations() {
        return entryPbkdf2Iterations;
    }

    /** @return длина производного ключа PBKDF2 в битах */
    public int getPbkdf2KeyLengthBits() {
        return pbkdf2KeyLengthBits;
    }

    /** @return длина случайной соли в байтах */
    public int getSaltLengthBytes() {
        return saltLengthBytes;
    }

    /** @return длина ключа AES в битах */
    public int getAesKeyLengthBits() {
        return aesKeyLengthBits;
    }

    /** @return длина случайного nonce AES-GCM в байтах */
    public int getAesNonceLengthBytes() {
        return aesNonceLengthBytes;
    }

    /** @return длина тега аутентификации GCM в битах */
    public int getAesTagLengthBits() {
        return aesTagLengthBits;
    }

    /** @return длина соли MD5 в байтах */
    public int getMd5SaltLengthBytes() {
        return md5SaltLengthBytes;
    }

    /** @return число раундов учебного шифра Фейстеля */
    public int getFeistelRounds() {
        return feistelRounds;
    }

    /** @return минимальная длина мастер-пароля */
    public int getMinMasterPasswordLength() {
        return minMasterPasswordLength;
    }

    /** @return минимальная длина логина */
    public int getMinUsernameLength() {
        return minUsernameLength;
    }

    /** @return максимальная длина логина */
    public int getMaxUsernameLength() {
        return maxUsernameLength;
    }

    /** @return через сколько секунд очищается буфер обмена после копирования пароля */
    public int getClipboardClearSeconds() {
        return clipboardClearSeconds;
    }
}
