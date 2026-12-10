package ru.securevault.database;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import ru.securevault.support.TestEnvironment;

class DatabaseMigratorTest {

    private TestEnvironment environment;

    @BeforeEach
    void setUp(@TempDir Path tempDir) {
        environment = TestEnvironment.create(tempDir);
    }

    @Test
    @DisplayName("Миграции: схема версии 1 применяется при первом запуске")
    void appliesInitialSchema() throws Exception {
        try (Connection connection = environment.getDatabaseManager().getConnection()) {
            assertEquals(1, DatabaseMigrator.readVersion(connection));
            assertTrue(tableExists(connection, "users"));
            assertTrue(tableExists(connection, "vault_entries"));
        }
    }

    @Test
    @DisplayName("Миграции: повторная инициализация не ломает схему и данные")
    void initializationIsIdempotent() throws Exception {
        environment.getUserRepository().save("alice", "hash", "salt");
        environment.getDatabaseManager().initialize();
        environment.getDatabaseManager().initialize();
        try (Connection connection = environment.getDatabaseManager().getConnection()) {
            assertEquals(1, DatabaseMigrator.readVersion(connection));
            try (Statement statement = connection.createStatement();
                 ResultSet resultSet = statement.executeQuery("SELECT COUNT(*) FROM users")) {
                assertTrue(resultSet.next());
                assertEquals(1, resultSet.getLong(1));
            }
        }
    }

    @Test
    @DisplayName("Миграции: индексы для изоляции и поиска созданы")
    void createsIndexes() throws Exception {
        try (Connection connection = environment.getDatabaseManager().getConnection();
             Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery(
                     "SELECT name FROM sqlite_master WHERE type = 'index' AND tbl_name = 'vault_entries'")) {
            List<String> indexes = new java.util.ArrayList<>();
            while (resultSet.next()) {
                indexes.add(resultSet.getString("name"));
            }
            assertTrue(indexes.contains("idx_vault_entries_user_id"));
            assertTrue(indexes.contains("idx_vault_entries_user_service"));
        }
    }

    @Test
    @DisplayName("Миграции: внешние ключи включены для каждого соединения")
    void enablesForeignKeys() throws Exception {
        try (Connection connection = environment.getDatabaseManager().getConnection();
             Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery("PRAGMA foreign_keys")) {
            assertTrue(resultSet.next());
            assertEquals(1, resultSet.getInt(1));
        }
    }

    @Test
    @DisplayName("Миграции: список версий возрастает и начинается с 1")
    void migrationsAreOrdered() {
        List<DatabaseMigrator.Migration> migrations = DatabaseMigrator.getMigrations();
        assertEquals(1, migrations.size());
        assertEquals(1, migrations.getFirst().version());
        assertTrue(migrations.getFirst().statements().size() >= 4);
    }

    private static boolean tableExists(Connection connection, String table) throws Exception {
        try (var statement = connection.prepareStatement(
                "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ?")) {
            statement.setString(1, table);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next();
            }
        }
    }
}
