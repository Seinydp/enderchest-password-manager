package ru.securevault.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import ru.securevault.exception.AuthenticationException;
import ru.securevault.exception.CryptoException;
import ru.securevault.exception.EntityNotFoundException;
import ru.securevault.exception.ValidationException;
import ru.securevault.model.StorageMode;
import ru.securevault.model.VaultEntry;
import ru.securevault.model.VaultEntryDraft;
import ru.securevault.support.TestEnvironment;

class VaultServiceTest {

    private static final String SECRET = "Top!Secret-42";

    private TestEnvironment environment;
    private Session session;
    private VaultService vault;

    @BeforeEach
    void setUp(@TempDir Path tempDir) {
        environment = TestEnvironment.create(tempDir);
        session = environment.register("alice");
        vault = environment.vaultService(session);
    }

    @Test
    @DisplayName("Создание: запись сохраняется во всех шести режимах")
    void createsEntryInEveryMode() {
        for (StorageMode mode : StorageMode.values()) {
            VaultEntry entry = vault.create(draft("Сервис " + mode.getCode(), mode));
            assertTrue(entry.getId() > 0, "идентификатор должен быть присвоен");
            assertEquals(mode, entry.getStorageMode());
            assertEquals(session.getUserId(), entry.getUserId());
            assertEquals(entry.getCreatedAt(), entry.getUpdatedAt());
            if (mode != StorageMode.PLAIN) {
                assertNotEquals(SECRET, entry.getPasswordData(),
                        "пароль не должен храниться в открытом виде: " + mode);
            }
        }
        assertEquals(StorageMode.values().length, vault.count());
    }

    @Test
    @DisplayName("Создание: обратимые режимы восстанавливают пароль, хеши — нет")
    void revealsPasswordOnlyForReversibleModes() {
        for (StorageMode mode : StorageMode.values()) {
            VaultEntry entry = vault.create(draft(mode.getCode(), mode));
            Optional<String> revealed = vault.revealPassword(entry.getId());
            if (mode.isReversible()) {
                assertEquals(Optional.of(SECRET), revealed, "режим " + mode);
            } else {
                assertEquals(Optional.empty(), revealed, "режим " + mode);
            }
        }
    }

    @Test
    @DisplayName("Создание: поля нормализуются, пустые URL и комментарий становятся null")
    void normalizesFields() {
        VaultEntryDraft draft = new VaultEntryDraft("  GitHub  ", " alice ", SECRET, "   ", "  ",
                StorageMode.AES_GCM);
        VaultEntry entry = vault.create(draft);
        assertEquals("GitHub", entry.getServiceName());
        assertEquals("alice", entry.getLogin());
        assertNull(entry.getWebsiteUrl());
        assertNull(entry.getNotes());
        assertTrue(entry.getSalt() != null || entry.getNonce() != null);
    }

    @Test
    @DisplayName("Создание: некорректные данные отклоняются и не сохраняются")
    void rejectsInvalidDraft() {
        assertThrows(ValidationException.class, () -> vault.create(
                new VaultEntryDraft("", "", SECRET, null, null, StorageMode.AES_GCM)));
        assertThrows(ValidationException.class, () -> vault.create(
                new VaultEntryDraft("GitHub", "alice", "", null, null, StorageMode.AES_GCM)));
        assertEquals(0, vault.count());
    }

    @Test
    @DisplayName("Редактирование: поля обновляются, пароль сохраняется при пустом вводе")
    void updatesDetailsKeepingPassword() {
        VaultEntry created = vault.create(draft("GitHub", StorageMode.AES_GCM));
        String protectedPassword = created.getPasswordData();

        VaultEntry updated = vault.update(created.getId(), new VaultEntryDraft(
                "GitHub Enterprise", "alice@work", null, "https://github.example.com", "рабочий",
                StorageMode.AES_GCM));

        assertEquals("GitHub Enterprise", updated.getServiceName());
        assertEquals("alice@work", updated.getLogin());
        assertEquals("https://github.example.com", updated.getWebsiteUrl());
        assertEquals("рабочий", updated.getNotes());
        assertEquals(protectedPassword, updated.getPasswordData());
        assertEquals(Optional.of(SECRET), vault.revealPassword(updated.getId()));
        assertTrue(updated.getUpdatedAt().isAfter(created.getUpdatedAt())
                || updated.getUpdatedAt().equals(created.getUpdatedAt()));
    }

    @Test
    @DisplayName("Редактирование: новый пароль и режим применяются вместе")
    void updatesPasswordAndMode() {
        VaultEntry created = vault.create(draft("GitHub", StorageMode.AES_GCM));
        VaultEntry updated = vault.update(created.getId(), new VaultEntryDraft(
                "GitHub", "alice", "N3w!Secret-42", null, null, StorageMode.PLAIN));
        assertEquals(StorageMode.PLAIN, updated.getStorageMode());
        assertEquals("N3w!Secret-42", updated.getPasswordData());
        assertEquals(Optional.of("N3w!Secret-42"), vault.revealPassword(updated.getId()));
    }

    @Test
    @DisplayName("Редактирование: смена режима без пароля запрещена")
    void rejectsModeChangeWithoutPassword() {
        VaultEntry created = vault.create(draft("GitHub", StorageMode.AES_GCM));
        assertThrows(ValidationException.class, () -> vault.update(created.getId(),
                new VaultEntryDraft("GitHub", "alice", null, null, null, StorageMode.MD5)));
        assertEquals(StorageMode.AES_GCM, vault.findAll().getFirst().getStorageMode());
    }

    @Test
    @DisplayName("Редактирование: несуществующая запись отклоняется")
    void rejectsUpdateOfMissingEntry() {
        assertThrows(EntityNotFoundException.class, () -> vault.update(999L,
                new VaultEntryDraft("GitHub", "alice", SECRET, null, null, StorageMode.AES_GCM)));
    }

    @Test
    @DisplayName("Удаление: запись исчезает из хранилища")
    void deletesEntry() {
        VaultEntry created = vault.create(draft("GitHub", StorageMode.AES_GCM));
        vault.delete(created.getId());
        assertEquals(0, vault.count());
        assertThrows(EntityNotFoundException.class, () -> vault.revealPassword(created.getId()));
    }

    @Test
    @DisplayName("Удаление: несуществующая запись отклоняется")
    void rejectsDeleteOfMissingEntry() {
        assertThrows(EntityNotFoundException.class, () -> vault.delete(12345L));
    }

    @Test
    @DisplayName("Поиск: по сервису, логину, URL и комментарию без учёта регистра")
    void searchesByAllTextFields() {
        vault.create(new VaultEntryDraft("GitHub", "alice@example.com", SECRET,
                "https://github.com", "рабочий аккаунт", StorageMode.AES_GCM));
        vault.create(new VaultEntryDraft("Почта", "bob@mail.ru", SECRET,
                "https://mail.ru", "личная", StorageMode.PBKDF2));

        assertEquals(1, vault.search("git", null).size());
        assertEquals(1, vault.search("EXAMPLE", null).size());
        assertEquals(1, vault.search("mail.ru", null).size());
        assertEquals(1, vault.search("РАБОЧИЙ", null).size());
        assertEquals(0, vault.search("нет-такого", null).size());
        assertEquals(2, vault.search("", null).size());
        assertEquals(2, vault.search(null, null).size());
    }

    @Test
    @DisplayName("Фильтрация: по режиму хранения")
    void filtersByStorageMode() {
        vault.create(draft("A", StorageMode.AES_GCM));
        vault.create(draft("B", StorageMode.PBKDF2));
        vault.create(draft("C", StorageMode.AES_GCM));

        List<VaultEntry> aes = vault.search(null, StorageMode.AES_GCM);
        assertEquals(2, aes.size());
        assertTrue(aes.stream().allMatch(entry -> entry.getStorageMode() == StorageMode.AES_GCM));
        assertEquals(1, vault.search(null, StorageMode.PBKDF2).size());
        assertEquals(0, vault.search(null, StorageMode.MD5).size());
    }

    @Test
    @DisplayName("Изоляция: пользователь не видит и не может изменить чужие записи")
    void isolatesUsers() {
        VaultEntry aliceEntry = vault.create(draft("GitHub", StorageMode.AES_GCM));

        Session bobSession = environment.register("bob");
        VaultService bobVault = environment.vaultService(bobSession);

        assertTrue(bobVault.findAll().isEmpty());
        assertThrows(EntityNotFoundException.class, () -> bobVault.revealPassword(aliceEntry.getId()));
        assertThrows(EntityNotFoundException.class, () -> bobVault.delete(aliceEntry.getId()));
        assertThrows(EntityNotFoundException.class, () -> bobVault.update(aliceEntry.getId(),
                new VaultEntryDraft("Hacked", "bob", "x", null, null, StorageMode.PLAIN)));
        assertEquals(1, vault.count());
        assertEquals(0, bobVault.count());
        assertEquals(Optional.of(SECRET), vault.revealPassword(aliceEntry.getId()));
    }

    @Test
    @DisplayName("Изоляция: удаление пользователя каскадно удаляет его записи")
    void deletesEntriesWithUser() throws Exception {
        vault.create(draft("GitHub", StorageMode.AES_GCM));
        try (Connection connection = environment.getDatabaseManager().getConnection();
             PreparedStatement statement = connection.prepareStatement("DELETE FROM users WHERE id = ?")) {
            statement.setLong(1, session.getUserId());
            statement.executeUpdate();
        }
        try (Connection connection = environment.getDatabaseManager().getConnection();
             PreparedStatement statement = connection.prepareStatement("SELECT COUNT(*) FROM vault_entries");
             var resultSet = statement.executeQuery()) {
            assertTrue(resultSet.next());
            assertEquals(0, resultSet.getLong(1));
        }
    }

    @Test
    @DisplayName("Проверка пароля: работает для необратимых режимов")
    void verifiesPasswordForHashedModes() {
        VaultEntry md5Entry = vault.create(draft("MD5", StorageMode.MD5));
        VaultEntry pbkdf2Entry = vault.create(draft("PBKDF2", StorageMode.PBKDF2));
        assertTrue(vault.verifyPassword(md5Entry.getId(), SECRET));
        assertFalse(vault.verifyPassword(md5Entry.getId(), "другой"));
        assertTrue(vault.verifyPassword(pbkdf2Entry.getId(), SECRET));
        assertFalse(vault.verifyPassword(pbkdf2Entry.getId(), "Другой!Pass1"));
    }

    @Test
    @DisplayName("Повреждение: изменённый шифротекст AES-GCM не расшифровывается")
    void detectsCorruptedCipherText() throws Exception {
        VaultEntry entry = vault.create(draft("GitHub", StorageMode.AES_GCM));
        try (Connection connection = environment.getDatabaseManager().getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "UPDATE vault_entries SET password_data = ? WHERE id = ?")) {
            statement.setString(1, "AAAA" + entry.getPasswordData().substring(4));
            statement.setLong(2, entry.getId());
            statement.executeUpdate();
        }
        assertThrows(CryptoException.class, () -> vault.revealPassword(entry.getId()));
    }

    @Test
    @DisplayName("Повреждение: запись без nonce не расшифровывается")
    void detectsMissingNonce() throws Exception {
        VaultEntry entry = vault.create(draft("GitHub", StorageMode.AES_GCM));
        try (Connection connection = environment.getDatabaseManager().getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "UPDATE vault_entries SET nonce = NULL WHERE id = ?")) {
            statement.setLong(1, entry.getId());
            statement.executeUpdate();
        }
        assertThrows(CryptoException.class, () -> vault.revealPassword(entry.getId()));
    }

    @Test
    @DisplayName("Сессия: после выхода операции хранилища запрещены")
    void rejectsOperationsAfterLogout() {
        environment.getAuthService().logout(session);
        assertThrows(AuthenticationException.class, () -> vault.findAll());
        assertThrows(AuthenticationException.class, () -> vault.count());
    }

    private static VaultEntryDraft draft(String serviceName, StorageMode mode) {
        return new VaultEntryDraft(serviceName, "alice", SECRET, "https://example.com", "комментарий", mode);
    }
}
