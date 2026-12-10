package ru.securevault.database;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Objects;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import ru.securevault.exception.DataAccessException;

/**
 * Управляет подключением к файлу SQLite и инициализацией схемы.
 *
 * <p>Соединения не пулируются: каждое обращение открывает новое подключение
 * к локальному файлу и закрывает его в блоке try-with-resources. Для SQLite это
 * самый простой и предсказуемый режим — приложение однопользовательское,
 * все операции выполняются из одного JavaFX-потока.</p>
 *
 * <p>Для каждой сессии включены внешние ключи ({@code PRAGMA foreign_keys = ON})
 * и ожидание блокировки файла, чтобы удаление пользователя каскадно удаляло
 * его записи.</p>
 */
public final class DatabaseManager {

    private static final Logger LOG = LogManager.getLogger(DatabaseManager.class);

    private final Path databaseFile;
    private final String jdbcUrl;

    /**
     * @param databaseFile путь к файлу базы данных; родительский каталог создаётся автоматически
     */
    public DatabaseManager(Path databaseFile) {
        this.databaseFile = Objects.requireNonNull(databaseFile, "databaseFile не должен быть null")
                .toAbsolutePath()
                .normalize();
        this.jdbcUrl = "jdbc:sqlite:" + this.databaseFile;
        createParentDirectory();
    }

    /**
     * Создаёт каталог для файла базы данных, если его ещё нет.
     *
     * <p>Вызывается из конструктора: так приложение может указать путь к базе
     * в несуществующем каталоге, и он будет создан до первого подключения.</p>
     *
     * @throws DataAccessException если каталог создать не удалось
     */

    private void createParentDirectory() {
        Path parent = databaseFile.getParent();
        if (parent == null) {
            return;
        }
        try {
            Files.createDirectories(parent);
        } catch (java.io.IOException exception) {
            throw new DataAccessException("Не удалось создать каталог базы данных " + parent, exception);
        }
    }

    /**
     * Применяет миграции схемы и создаёт таблицы при первом запуске.
     *
     * @throws DataAccessException если база данных недоступна или миграция не удалась
     */
    public void initialize() {
        try (Connection connection = getConnection()) {
            DatabaseMigrator.migrate(connection);
            LOG.info("База данных готова: {}", databaseFile);
        } catch (SQLException exception) {
            LOG.error("Не удалось инициализировать базу данных {}", databaseFile, exception);
            throw new DataAccessException("Не удалось инициализировать базу данных", exception);
        }
    }

    /**
     * Открывает новое соединение с включёнными внешними ключами.
     *
     * @return открытое соединение; закрывается вызывающим кодом
     * @throws SQLException если соединение не удалось установить
     */
    public Connection getConnection() throws SQLException {
        Connection connection = DriverManager.getConnection(jdbcUrl);
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA foreign_keys = ON");
            statement.execute("PRAGMA busy_timeout = 5000");
        } catch (SQLException exception) {
            connection.close();
            throw exception;
        }
        return connection;
    }

    /**
     * Выполняет набор операций в одной транзакции с откатом при любой ошибке.
     *
     * @param work действия над соединением
     * @param <T>  тип результата
     * @return результат выполнения
     * @throws DataAccessException при ошибке SQL или откате транзакции
     */
    public <T> T inTransaction(TransactionWork<T> work) {
        Objects.requireNonNull(work, "work не должен быть null");
        try (Connection connection = getConnection()) {
            connection.setAutoCommit(false);
            try {
                T result = work.execute(connection);
                connection.commit();
                return result;
            } catch (SQLException | RuntimeException exception) {
                rollbackQuietly(connection);
                throw exception;
            } finally {
                connection.setAutoCommit(true);
            }
        } catch (SQLException exception) {
            LOG.error("Транзакция базы данных завершилась ошибкой", exception);
            throw new DataAccessException("Ошибка выполнения транзакции", exception);
        }
    }

    /**
     * Откатывает транзакцию, не мешая исходной ошибке выйти наружу.
     *
     * <p>Если откат тоже завершился ошибкой, она только журналируется: важнее
     * сообщить пользователю о первопричине сбоя.</p>
     *
     * @param connection соединение, на котором выполняется откат
     */
    private static void rollbackQuietly(Connection connection) {
        try {
            connection.rollback();
        } catch (SQLException rollbackFailure) {
            LOG.error("Не удалось откатить транзакцию", rollbackFailure);
        }
    }

    /**
     * @return путь к файлу базы данных
     */
    public Path getDatabaseFile() {
        return databaseFile;
    }
}
