package ru.securevault.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class StorageModeTest {

    @Test
    @DisplayName("Режимы: все шесть стратегий доступны по коду из базы данных")
    void resolvesAllCodes() {
        for (StorageMode mode : StorageMode.values()) {
            assertEquals(mode, StorageMode.fromCode(mode.getCode()));
            assertEquals(mode, StorageMode.fromCode(" " + mode.getCode().toLowerCase() + " "));
        }
        assertEquals(6, StorageMode.values().length);
    }

    @Test
    @DisplayName("Режимы: неизвестный код отклоняется")
    void rejectsUnknownCode() {
        assertThrows(IllegalArgumentException.class, () -> StorageMode.fromCode("ROT13"));
        assertThrows(IllegalArgumentException.class, () -> StorageMode.fromCode(null));
    }

    @Test
    @DisplayName("Режимы: обратимость соответствует алгоритму")
    void exposesReversibility() {
        assertTrue(StorageMode.PLAIN.isReversible());
        assertTrue(StorageMode.BASE64.isReversible());
        assertFalse(StorageMode.MD5.isReversible());
        assertTrue(StorageMode.FEISTEL.isReversible());
        assertFalse(StorageMode.PBKDF2.isReversible());
        assertTrue(StorageMode.AES_GCM.isReversible());
    }

    @Test
    @DisplayName("Режимы: рекомендуется только AES-GCM")
    void recommendsOnlyAes() {
        for (StorageMode mode : StorageMode.values()) {
            assertEquals(mode == StorageMode.AES_GCM, mode.isRecommended(), mode.name());
        }
    }

    @Test
    @DisplayName("Режимы: у каждого есть название и пояснение")
    void providesDisplayData() {
        for (StorageMode mode : StorageMode.values()) {
            assertFalse(mode.getDisplayName().isBlank());
            assertFalse(mode.getShortName().isBlank());
            assertTrue(mode.getShortName().length() <= mode.getDisplayName().length(), mode.name());
            assertFalse(mode.getDescription().isBlank());
            assertEquals(mode.getDisplayName(), mode.toString());
        }
    }

    @Test
    @DisplayName("Запись: toString не раскрывает сохранённый секрет")
    void toStringDoesNotLeakSecret() {
        Instant now = Instant.now();
        VaultEntry entry = new VaultEntry(1L, 2L, "GitHub", "alice", "ENCRYPTED-DATA",
                "https://github.com", "notes", StorageMode.AES_GCM, null, "bm9uY2U=", now, now);
        String text = entry.toString();
        assertFalse(text.contains("ENCRYPTED-DATA"));
        assertTrue(text.contains("GitHub"));
        assertTrue(text.contains("AES_GCM"));
    }

    @Test
    @DisplayName("Запись: методы with... создают независимые копии")
    void createsModifiedCopies() {
        Instant now = Instant.now();
        VaultEntry entry = new VaultEntry(1L, 2L, "GitHub", "alice", "data",
                null, null, StorageMode.AES_GCM, "salt", "nonce", now, now);

        VaultEntry renamed = entry.withDetails("GitLab", "bob", "https://gitlab.com", "notes");
        assertEquals("GitHub", entry.getServiceName());
        assertEquals("GitLab", renamed.getServiceName());
        assertEquals(1L, renamed.getId());

        VaultEntry reprotected = entry.withProtectedData(StorageMode.MD5, "hash", "new-salt", null);
        assertEquals(StorageMode.MD5, reprotected.getStorageMode());
        assertEquals("hash", reprotected.getPasswordData());
        assertFalse(reprotected.getStorageMode() == entry.getStorageMode());

        VaultEntry touched = entry.withUpdatedAt(now.plusSeconds(5));
        assertNotEquals(entry.getUpdatedAt(), touched.getUpdatedAt());
        assertEquals(entry.getCreatedAt(), touched.getCreatedAt());
        assertEquals(entry.withId(9L).getId(), 9L);
    }

    @Test
    @DisplayName("Черновик: пароль маскируется в toString")
    void draftMasksPassword() {
        VaultEntryDraft draft = new VaultEntryDraft("GitHub", "alice", "SuperSecret!1",
                null, null, StorageMode.AES_GCM);
        assertFalse(draft.toString().contains("SuperSecret!1"));
        assertTrue(draft.hasPassword());

        VaultEntryDraft withoutPassword = new VaultEntryDraft("GitHub", "alice", null,
                null, null, StorageMode.AES_GCM);
        assertFalse(withoutPassword.hasPassword());
        assertTrue(withoutPassword.toString().contains("password=null"));
    }

    @Test
    @DisplayName("Запись: обязательные поля проверяются")
    void rejectsNullFields() {
        Instant now = Instant.now();
        assertThrows(NullPointerException.class, () -> new VaultEntry(1L, 1L, null, "alice", "data",
                null, null, StorageMode.AES_GCM, null, null, now, now));
        assertThrows(NullPointerException.class, () -> new VaultEntry(1L, 1L, "GitHub", "alice", "data",
                null, null, null, null, null, now, now));
    }
}
