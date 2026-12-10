package ru.securevault.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import ru.securevault.exception.AuthenticationException;
import ru.securevault.exception.EntityNotFoundException;
import ru.securevault.model.StorageMode;
import ru.securevault.model.User;
import ru.securevault.model.VaultEntry;
import ru.securevault.model.VaultEntryDraft;
import ru.securevault.service.Session;
import ru.securevault.service.VaultService;
import ru.securevault.support.TestEnvironment;

/**
 * Сквозной сценарий работы приложения: регистрация, наполнение хранилища всеми
 * режимами, поиск, изоляция пользователей и смена мастер-пароля.
 */
class SecureVaultFlowTest {

    @Test
    @DisplayName("Сквозной сценарий: от регистрации до восстановления секретов после смены пароля")
    void fullUserJourney(@TempDir Path tempDir) {
        TestEnvironment environment = TestEnvironment.create(tempDir);
        char[] password = "Test!Master1".toCharArray();

        Session alice = environment.getAuthService().register("alice", password, password);
        VaultService aliceVault = environment.vaultService(alice);
        User storedUser = environment.getUserRepository().findByUsername("alice").orElseThrow();
        assertNotEquals("Test!Master1", storedUser.passwordHash());
        assertFalse(storedUser.passwordHash().contains("Test!Master1"));

        // Порядок обхода важен: запись GitHub должна получить обратимый режим,
        // иначе проверка ниже станет зависеть от порядка ключей в Map.of.
        Map<String, String> secrets = new LinkedHashMap<>();
        secrets.put("GitHub", "GitHub!Secret-1");
        secrets.put("Bank", "Bank!Secret-2");
        secrets.put("Mail", "Mail!Secret-3");

        StorageMode[] modes = StorageMode.values();
        int index = 0;
        for (Map.Entry<String, String> secret : secrets.entrySet()) {
            aliceVault.create(new VaultEntryDraft(secret.getKey(), "alice",
                    secret.getValue(), "https://example.com", "заметка", modes[index % modes.length]));
            index++;
        }
        for (StorageMode mode : StorageMode.values()) {
            aliceVault.create(new VaultEntryDraft("Сервис " + mode.getCode(), "alice",
                    "Mode!Secret-9", null, null, mode));
        }
        long total = aliceVault.count();
        assertEquals(secrets.size() + modes.length, total);

        List<VaultEntry> found = aliceVault.search("github", null);
        assertEquals(1, found.size());
        VaultEntry github = found.getFirst();
        assertEquals("GitHub!Secret-1", aliceVault.revealPassword(github.getId()).orElseThrow());

        VaultEntry hashed = aliceVault.search(null, StorageMode.PBKDF2).getFirst();
        assertEquals(Optional.empty(), aliceVault.revealPassword(hashed.getId()));
        assertTrue(aliceVault.verifyPassword(hashed.getId(), "Mode!Secret-9"));
        assertFalse(aliceVault.verifyPassword(hashed.getId(), "Mode!Secret-8"));

        Session bob = environment.getAuthService().register("bob", password, password);
        VaultService bobVault = environment.vaultService(bob);
        assertEquals(0, bobVault.count());
        assertThrows(EntityNotFoundException.class, () -> bobVault.revealPassword(github.getId()));
        assertThrows(EntityNotFoundException.class, () -> bobVault.delete(github.getId()));

        Session reopened = environment.getAuthService().login("alice", password);
        assertEquals(total, environment.vaultService(reopened).count());
        assertEquals("GitHub!Secret-1",
                environment.vaultService(reopened).revealPassword(github.getId()).orElseThrow());

        environment.getAuthService().changeMasterPassword(reopened, password,
                "New!Master2".toCharArray(), "New!Master2".toCharArray());
        assertFalse(reopened.isActive());
        assertThrows(AuthenticationException.class, () -> environment.vaultService(reopened).findAll());

        assertThrows(AuthenticationException.class,
                () -> environment.getAuthService().login("alice", password));
        Session afterChange = environment.getAuthService().login("alice", "New!Master2".toCharArray());
        VaultService afterChangeVault = environment.vaultService(afterChange);
        assertEquals(total, afterChangeVault.count());
        for (VaultEntry entry : afterChangeVault.findAll()) {
            if (entry.getStorageMode().isReversible()) {
                Optional<String> secret = afterChangeVault.revealPassword(entry.getId());
                assertTrue(secret.isPresent(), "секрет должен восстанавливаться: " + entry.getStorageMode());
            }
        }
        assertEquals("GitHub!Secret-1",
                afterChangeVault.revealPassword(github.getId()).orElseThrow());
    }
}
