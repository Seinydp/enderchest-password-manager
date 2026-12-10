package ru.securevault.database;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Версионированные миграции схемы базы данных.
 *
 * <p>Текущая версия схемы хранится в служебном заголовке SQLite
 * ({@code PRAGMA user_version}). Каждая миграция применяется ровно один раз и
 * в одной транзакции: при ошибке схема откатывается к предыдущей версии.</p>
 */
public final class DatabaseMigrator {

    private static final Logger LOG = LogManager.getLogger(DatabaseMigrator.class);

    private static final List<Migration> MIGRATIONS = List.of(
            new Migration(1, "Начальная схема: пользователи и записи хранилища", List.of(
                    """
                    CREATE TABLE IF NOT EXISTS users (
                        id            INTEGER PRIMARY KEY AUTOINCREMENT,
                        username      TEXT    NOT NULL COLLATE NOCASE UNIQUE,
                        password_hash TEXT    NOT NULL,
                        password_salt TEXT    NOT NULL,
                        created_at    TEXT    NOT NULL
                    )
                    """,
                    """
                    CREATE TABLE IF NOT EXISTS vault_entries (
                        id            INTEGER PRIMARY KEY AUTOINCREMENT,
                        user_id       INTEGER NOT NULL,
                        service_name  TEXT    NOT NULL,
                        login         TEXT    NOT NULL,
                        password_data TEXT    NOT NULL,
                        website_url   TEXT,
                        notes         TEXT,
                        storage_mode  TEXT    NOT NULL,
                        salt          TEXT,
                        nonce         TEXT,
                        created_at    TEXT    NOT NULL,
                        updated_at    TEXT    NOT NULL,
                        CONSTRAINT fk_vault_user FOREIGN KEY (user_id)
                            REFERENCES users (id) ON DELETE CASCADE,
                        CONSTRAINT ck_vault_storage_mode CHECK (storage_mode IN
                            ('PLAIN', 'BASE64', 'MD5', 'FEISTEL', 'PBKDF2', 'AES_GCM')),
                        CONSTRAINT ck_vault_service_name CHECK (length(trim(service_name)) > 0)
                    )
                    """,
                    "CREATE INDEX IF NOT EXISTS idx_vault_entries_user_id ON vault_entries (user_id)",
                    "CREATE INDEX IF NOT EXISTS idx_vault_entries_user_service "
                            + "ON vault_entries (user_id, service_name COLLATE NOCASE)"
            ))
    );

    /**
     * Закрытый конструктор: класс утилитный, экземпляры не создаются.
     */

    private DatabaseMigrator() {
    }

    /**
     * Применяет все недостающие миграции к базе данных.
     *
     * @param connection соединение с базой данных
     * @throws SQLException если миграция не удалась (изменения откатываются)
     */
    public static void migrate(Connection connection) throws SQLException {
        int currentVersion = readVersion(connection);
        for (Migration migration : MIGRATIONS) {
            if (migration.version() <= currentVersion) {
                continue;
            }
            apply(connection, migration);
        }
    }

    /**
     * @param connection соединение с базой данных
     * @return текущая версия схемы
     * @throws SQLException если версию прочитать не удалось
     */
    public static int readVersion(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery("PRAGMA user_version")) {
            return resultSet.next() ? resultSet.getInt(1) : 0;
        }
    }

    /**
     * @return список известных миграций
     */
    public static List<Migration> getMigrations() {
        return MIGRATIONS;
    }

    /**
     * Применяет одну миграцию в отдельной транзакции.
     *
     * <p>Номер версии схемы записывается последним — только после успешного
     * выполнения всех инструкций, поэтому повторный запуск продолжит с того
     * места, где произошёл сбой.</p>
     *
     * @param connection соединение с базой данных
     * @param migration  применяемая миграция
     * @throws SQLException если инструкция не выполнилась (изменения откатываются)
     */
    private static void apply(Connection connection, Migration migration) throws SQLException {
        boolean autoCommit = connection.getAutoCommit();
        connection.setAutoCommit(false);
        try (Statement statement = connection.createStatement()) {
            for (String sql : migration.statements()) {
                statement.execute(sql);
            }
            statement.execute("PRAGMA user_version = " + migration.version());
            connection.commit();
            LOG.info("Применена миграция схемы v{}: {}", migration.version(), migration.description());
        } catch (SQLException exception) {
            connection.rollback();
            LOG.error("Миграция v{} не применена", migration.version(), exception);
            throw exception;
        } finally {
            connection.setAutoCommit(autoCommit);
        }
    }

    /**
     * Описание одной миграции.
     *
     * @param version      номер версии схемы
     * @param description  человекочитаемое описание
     * @param statements   SQL-инструкции миграции
     */
    public record Migration(int version, String description, List<String> statements) {
    }
}
