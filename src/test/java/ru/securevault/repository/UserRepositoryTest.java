package ru.securevault.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import ru.securevault.database.DatabaseManager;
import ru.securevault.exception.DuplicateUsernameException;
import ru.securevault.model.User;
import ru.securevault.support.TestEnvironment;

class UserRepositoryTest {

    private UserRepository repository;

    @BeforeEach
    void setUp(@TempDir Path tempDir) {
        TestEnvironment environment = TestEnvironment.create(tempDir);
        repository = environment.getUserRepository();
    }

    @Test
    @DisplayName("Пользователи: сохранение и поиск по логину")
    void savesAndFindsUser() {
        User saved = repository.save("alice", "hash-value", "salt-value");
        assertTrue(saved.id() > 0);

        Optional<User> found = repository.findByUsername("alice");
        assertTrue(found.isPresent());
        assertEquals(saved, found.orElseThrow());
        assertEquals(saved, repository.findById(saved.id()).orElseThrow());
    }

    @Test
    @DisplayName("Пользователи: поиск не зависит от регистра")
    void findsUserIgnoringCase() {
        repository.save("Alice", "hash-value", "salt-value");
        assertTrue(repository.findByUsername("alice").isPresent());
        assertTrue(repository.findByUsername("ALICE").isPresent());
        assertTrue(repository.existsByUsername("aLiCe"));
    }

    @Test
    @DisplayName("Пользователи: отсутствующий логин возвращает пустой Optional")
    void returnsEmptyForUnknownUser() {
        assertTrue(repository.findByUsername("ghost").isEmpty());
        assertTrue(repository.findById(42L).isEmpty());
        assertFalse(repository.existsByUsername("ghost"));
    }

    @Test
    @DisplayName("Пользователи: повторная регистрация отклоняется базой данных")
    void rejectsDuplicateUsername() {
        repository.save("alice", "hash-value", "salt-value");
        assertThrows(DuplicateUsernameException.class,
                () -> repository.save("alice", "other-hash", "other-salt"));
        assertThrows(DuplicateUsernameException.class,
                () -> repository.save("ALICE", "other-hash", "other-salt"));
    }

    @Test
    @DisplayName("Пользователи: обновление хеша и соли")
    void updatesCredentials() {
        User saved = repository.save("alice", "hash-value", "salt-value");
        repository.updateCredentials(saved.id(), "new-hash", "new-salt");
        User updated = repository.findById(saved.id()).orElseThrow();
        assertEquals("new-hash", updated.passwordHash());
        assertEquals("new-salt", updated.passwordSalt());
        assertNotEquals(saved.passwordHash(), updated.passwordHash());
        assertEquals(saved.createdAt(), updated.createdAt());
    }

    @Test
    @DisplayName("Пользователи: временная метка сохраняется в базе данных")
    void storesCreationTimestamp() {
        User saved = repository.save("alice", "hash-value", "salt-value");
        User loaded = repository.findByUsername("alice").orElseThrow();
        assertEquals(saved.createdAt(), loaded.createdAt());
    }

    @Test
    @DisplayName("Пользователи: база данных создаётся в указанном файле")
    void usesConfiguredDatabaseFile(@TempDir Path tempDir) {
        Path databaseFile = tempDir.resolve("custom.db");
        DatabaseManager manager = new DatabaseManager(databaseFile);
        manager.initialize();
        UserRepository customRepository = new UserRepository(manager);
        customRepository.save("bob", "hash", "salt");
        assertTrue(java.nio.file.Files.exists(databaseFile));
        assertEquals(databaseFile.toAbsolutePath().normalize(), manager.getDatabaseFile());
    }
}
