package ru.securevault.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import ru.securevault.model.StorageMode;
import ru.securevault.model.User;
import ru.securevault.model.VaultEntry;
import ru.securevault.support.TestEnvironment;

class VaultRepositoryTest {

    private TestEnvironment environment;
    private VaultRepository repository;
    private long userId;
    private long otherUserId;

    @BeforeEach
    void setUp(@TempDir Path tempDir) {
        environment = TestEnvironment.create(tempDir);
        repository = environment.getVaultRepository();
        User alice = environment.getUserRepository().save("alice", "hash", "salt");
        User bob = environment.getUserRepository().save("bob", "hash", "salt");
        userId = alice.id();
        otherUserId = bob.id();
    }

    @Test
    @DisplayName("Записи: сохранение присваивает идентификатор и сохраняет все поля")
    void savesEntry() {
        VaultEntry saved = repository.save(entry(userId, "GitHub"));
        assertTrue(saved.getId() > 0);
        assertEquals(saved, repository.findById(saved.getId(), userId).orElseThrow());
        assertEquals(1, repository.countByUserId(userId));
    }

    @Test
    @DisplayName("Записи: выборка пользователя отсортирована по названию сервиса")
    void listsEntriesOrderedByService() {
        repository.save(entry(userId, "Zulip"));
        repository.save(entry(userId, "GitHub"));
        repository.save(entry(otherUserId, "Mail"));

        List<VaultEntry> entries = repository.findAllByUserId(userId);
        assertEquals(2, entries.size());
        assertEquals("GitHub", entries.get(0).getServiceName());
        assertEquals("Zulip", entries.get(1).getServiceName());
        assertEquals(3, repository.countByUserId(userId) + repository.countByUserId(otherUserId));
    }

    @Test
    @DisplayName("Записи: чужая запись недоступна по идентификатору")
    void doesNotReturnForeignEntry() {
        VaultEntry saved = repository.save(entry(userId, "GitHub"));
        assertTrue(repository.findById(saved.getId(), otherUserId).isEmpty());
    }

    @Test
    @DisplayName("Записи: обновление изменяет поля и возвращает признак успеха")
    void updatesEntry() {
        VaultEntry saved = repository.save(entry(userId, "GitHub"));
        VaultEntry changed = saved.withDetails("GitLab", "alice@work", "https://gitlab.com", "новый")
                .withUpdatedAt(Instant.now().plusSeconds(1));
        assertTrue(repository.update(changed));
        VaultEntry loaded = repository.findById(saved.getId(), userId).orElseThrow();
        assertEquals("GitLab", loaded.getServiceName());
        assertEquals("alice@work", loaded.getLogin());
        assertEquals("новый", loaded.getNotes());
    }

    @Test
    @DisplayName("Записи: обновление чужой записи невозможно")
    void cannotUpdateForeignEntry() {
        VaultEntry saved = repository.save(entry(userId, "GitHub"));
        VaultEntry foreign = new VaultEntry(saved.getId(), otherUserId, "Hacked", "bob", "data",
                null, null, StorageMode.PLAIN, null, null, saved.getCreatedAt(), saved.getUpdatedAt());
        assertFalse(repository.update(foreign));
        assertEquals("GitHub", repository.findById(saved.getId(), userId).orElseThrow().getServiceName());
        assertTrue(repository.findById(saved.getId(), otherUserId).isEmpty());
    }

    @Test
    @DisplayName("Записи: удаление ограничено владельцем")
    void deleteIsScopedToOwner() {
        VaultEntry saved = repository.save(entry(userId, "GitHub"));
        assertFalse(repository.deleteById(saved.getId(), otherUserId));
        assertTrue(repository.deleteById(saved.getId(), userId));
        assertTrue(repository.findById(saved.getId(), userId).isEmpty());
    }

    @Test
    @DisplayName("Записи: ограничение CHECK запрещает неизвестный режим")
    void rejectsUnknownStorageMode() throws Exception {
        try (Connection connection = environment.getDatabaseManager().getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "INSERT INTO vault_entries (user_id, service_name, login, password_data, storage_mode,"
                             + " created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?)")) {
            statement.setLong(1, userId);
            statement.setString(2, "Broken");
            statement.setString(3, "alice");
            statement.setString(4, "data");
            statement.setString(5, "UNKNOWN");
            statement.setString(6, Instant.now().toString());
            statement.setString(7, Instant.now().toString());
            SQLException exception = assertThrows(SQLException.class, statement::executeUpdate);
            assertTrue(exception.getMessage().contains("CHECK"));
        }
    }

    @Test
    @DisplayName("Записи: внешний ключ не позволяет привязать запись к несуществующему пользователю")
    void rejectsUnknownUser() throws Exception {
        try (Connection connection = environment.getDatabaseManager().getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "INSERT INTO vault_entries (user_id, service_name, login, password_data, storage_mode,"
                             + " created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?)")) {
            statement.setLong(1, 999_999L);
            statement.setString(2, "Ghost");
            statement.setString(3, "ghost");
            statement.setString(4, "data");
            statement.setString(5, "PLAIN");
            statement.setString(6, Instant.now().toString());
            statement.setString(7, Instant.now().toString());
            SQLException exception = assertThrows(SQLException.class, statement::executeUpdate);
            assertTrue(exception.getMessage().contains("FOREIGN KEY"));
        }
    }

    @Test
    @DisplayName("Записи: пустое название сервиса запрещено ограничением")
    void rejectsEmptyServiceName() throws Exception {
        try (Connection connection = environment.getDatabaseManager().getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "INSERT INTO vault_entries (user_id, service_name, login, password_data, storage_mode,"
                             + " created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?)")) {
            statement.setLong(1, userId);
            statement.setString(2, "   ");
            statement.setString(3, "alice");
            statement.setString(4, "data");
            statement.setString(5, "PLAIN");
            statement.setString(6, Instant.now().toString());
            statement.setString(7, Instant.now().toString());
            assertThrows(SQLException.class, statement::executeUpdate);
        }
    }

    @Test
    @DisplayName("Записи: пакетное обновление в транзакции")
    void updatesEntriesInBatch() {
        VaultEntry first = repository.save(entry(userId, "First"));
        VaultEntry second = repository.save(entry(userId, "Second"));
        int updated = environment.getDatabaseManager().inTransaction(connection ->
                repository.updateAll(connection, List.of(
                        first.withDetails("First-updated", "alice", null, null),
                        second.withDetails("Second-updated", "alice", null, null))));
        assertEquals(2, updated);
        assertEquals("First-updated", repository.findById(first.getId(), userId).orElseThrow().getServiceName());
        assertEquals("Second-updated", repository.findById(second.getId(), userId).orElseThrow().getServiceName());
    }

    @Test
    @DisplayName("Записи: транзакция откатывается при ошибке")
    void rollsBackTransaction() throws Exception {
        VaultEntry saved = repository.save(entry(userId, "GitHub"));
        assertThrows(IllegalStateException.class, () -> environment.getDatabaseManager().inTransaction(connection -> {
            try (Statement statement = connection.createStatement()) {
                statement.executeUpdate("UPDATE vault_entries SET service_name = 'Changed'");
            }
            throw new IllegalStateException("сбой после изменения");
        }));
        assertEquals("GitHub", repository.findById(saved.getId(), userId).orElseThrow().getServiceName());
    }

    private static VaultEntry entry(long userId, String serviceName) {
        Instant now = Instant.now();
        return new VaultEntry(0L, userId, serviceName, "alice", "encrypted",
                "https://example.com", "комментарий", StorageMode.AES_GCM,
                null, "bm9uY2U=", now, now);
    }
}
