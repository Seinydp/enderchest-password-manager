package ru.securevault.crypto;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Optional;
import java.util.Properties;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ru.securevault.config.AppConfig;
import ru.securevault.exception.CryptoException;
import ru.securevault.model.StorageMode;

class CryptoServiceTest {

    private static final char[] MASTER_PASSWORD = "Master!Pass1".toCharArray();
    private static final long USER_ID = 7L;

    private CryptoService cryptoService;
    private byte[] salt;
    private byte[] masterKey;

    @BeforeEach
    void setUp() {
        Properties properties = new Properties();
        properties.setProperty("security.pbkdf2.master.iterations", "800");
        properties.setProperty("security.pbkdf2.entry.iterations", "800");
        AppConfig config = AppConfig.fromProperties(properties);
        cryptoService = new CryptoService(config);
        salt = cryptoService.generateSalt();
        masterKey = cryptoService.deriveMasterKey(MASTER_PASSWORD, salt);
    }

    @Test
    @DisplayName("Сервис: соль случайна и имеет заданную длину")
    void generatesRandomSalt() {
        assertEquals(16, salt.length);
        assertFalse(java.util.Arrays.equals(salt, cryptoService.generateSalt()));
    }

    @Test
    @DisplayName("Сервис: мастер-пароль проверяется по хешу, исходный пароль не хранится")
    void hashesAndVerifiesMasterPassword() {
        String hash = cryptoService.hashMasterPassword(MASTER_PASSWORD, salt);
        assertFalse(hash.contains("Master!Pass1"));
        assertTrue(cryptoService.verifyMasterPassword(MASTER_PASSWORD, salt, hash));
        assertFalse(cryptoService.verifyMasterPassword("Wrong!Pass1".toCharArray(), salt, hash));
    }

    @Test
    @DisplayName("Сервис: ключ хранилища детерминирован для пароля и соли")
    void derivesDeterministicMasterKey() {
        assertArrayEquals(masterKey, cryptoService.deriveMasterKey(MASTER_PASSWORD, salt));
        assertEquals(32, masterKey.length);
    }

    @Test
    @DisplayName("Открытый текст: значение сохраняется как есть")
    void protectsPlainText() {
        ProtectedValue value = cryptoService.protect("secret", StorageMode.PLAIN, masterKey, USER_ID);
        assertEquals("secret", value.data());
        assertNull(value.salt());
        assertNull(value.nonce());
        assertEquals(Optional.of("secret"), cryptoService.reveal(value, StorageMode.PLAIN, masterKey, USER_ID));
    }

    @Test
    @DisplayName("Base64: значение кодируется и обратимо декодируется")
    void protectsBase64() {
        ProtectedValue value = cryptoService.protect("secret", StorageMode.BASE64, masterKey, USER_ID);
        assertEquals(Base64.getEncoder().encodeToString("secret".getBytes(StandardCharsets.UTF_8)), value.data());
        assertEquals(Optional.of("secret"), cryptoService.reveal(value, StorageMode.BASE64, masterKey, USER_ID));
    }

    @Test
    @DisplayName("MD5: значение необратимо, но проверяется")
    void protectsWithMd5() {
        ProtectedValue value = cryptoService.protect("secret", StorageMode.MD5, masterKey, USER_ID);
        assertFalse(value.data().contains("secret"));
        assertTrue(value.hasSalt());
        assertNull(value.nonce());
        assertEquals(Optional.empty(), cryptoService.reveal(value, StorageMode.MD5, masterKey, USER_ID));
        assertTrue(cryptoService.verifySecret("secret", value, StorageMode.MD5, masterKey, USER_ID));
        assertFalse(cryptoService.verifySecret("other", value, StorageMode.MD5, masterKey, USER_ID));
    }

    @Test
    @DisplayName("PBKDF2: значение необратимо, соль уникальна для каждой записи")
    void protectsWithPbkdf2() {
        ProtectedValue first = cryptoService.protect("secret", StorageMode.PBKDF2, masterKey, USER_ID);
        ProtectedValue second = cryptoService.protect("secret", StorageMode.PBKDF2, masterKey, USER_ID);
        assertEquals(Optional.empty(), cryptoService.reveal(first, StorageMode.PBKDF2, masterKey, USER_ID));
        assertNotEquals(first.data(), second.data());
        assertNotEquals(first.salt(), second.salt());
        assertTrue(cryptoService.verifySecret("secret", first, StorageMode.PBKDF2, masterKey, USER_ID));
        assertFalse(cryptoService.verifySecret("Secret", first, StorageMode.PBKDF2, masterKey, USER_ID));
    }

    @Test
    @DisplayName("Фейстель: значение шифруется и расшифровывается ключом сессии")
    void protectsWithFeistel() {
        ProtectedValue value = cryptoService.protect("секрет", StorageMode.FEISTEL, masterKey, USER_ID);
        assertFalse(value.data().contains("секрет"));
        assertTrue(value.hasSalt());
        assertEquals(Optional.of("секрет"), cryptoService.reveal(value, StorageMode.FEISTEL, masterKey, USER_ID));
    }

    @Test
    @DisplayName("AES-GCM: значение шифруется, nonce уникален, расшифрование работает")
    void protectsWithAesGcm() {
        ProtectedValue first = cryptoService.protect("секрет", StorageMode.AES_GCM, masterKey, USER_ID);
        ProtectedValue second = cryptoService.protect("секрет", StorageMode.AES_GCM, masterKey, USER_ID);
        assertNull(first.salt());
        assertTrue(first.hasNonce());
        assertNotEquals(first.data(), second.data());
        assertNotEquals(first.nonce(), second.nonce());
        assertEquals(Optional.of("секрет"), cryptoService.reveal(first, StorageMode.AES_GCM, masterKey, USER_ID));
    }

    @Test
    @DisplayName("AES-GCM: чужой ключ и повреждённые данные отклоняются")
    void rejectsWrongKeyAndCorruptedData() {
        ProtectedValue value = cryptoService.protect("секрет", StorageMode.AES_GCM, masterKey, USER_ID);
        byte[] wrongKey = cryptoService.deriveMasterKey("Other!Pass1".toCharArray(), salt);
        assertThrows(CryptoException.class,
                () -> cryptoService.reveal(value, StorageMode.AES_GCM, wrongKey, USER_ID));

        byte[] cipherBytes = Base64.getDecoder().decode(value.data());
        cipherBytes[0] ^= 0x01;
        ProtectedValue corrupted = new ProtectedValue(Base64.getEncoder().encodeToString(cipherBytes),
                null, value.nonce());
        assertThrows(CryptoException.class,
                () -> cryptoService.reveal(corrupted, StorageMode.AES_GCM, masterKey, USER_ID));
    }

    @Test
    @DisplayName("AES-GCM: запись нельзя расшифровать от имени другого пользователя (AAD)")
    void associatedDataBindsEntryToUser() {
        ProtectedValue value = cryptoService.protect("секрет", StorageMode.AES_GCM, masterKey, USER_ID);
        assertThrows(CryptoException.class,
                () -> cryptoService.reveal(value, StorageMode.AES_GCM, masterKey, USER_ID + 1));
    }

    @Test
    @DisplayName("Сервис: отсутствие ключа у AES-режима приводит к понятной ошибке")
    void requiresMasterKeyForEncryption() {
        assertThrows(CryptoException.class,
                () -> cryptoService.protect("secret", StorageMode.AES_GCM, null, USER_ID));
        assertThrows(CryptoException.class,
                () -> cryptoService.protect("secret", StorageMode.FEISTEL, new byte[0], USER_ID));
    }

    @Test
    @DisplayName("Сервис: перешифрование сохраняет секрет и меняет шифротекст")
    void reprotectsWithNewKey() {
        byte[] newSalt = cryptoService.generateSalt();
        byte[] newKey = cryptoService.deriveMasterKey("NewMaster!2".toCharArray(), newSalt);
        for (StorageMode mode : new StorageMode[]{StorageMode.AES_GCM, StorageMode.FEISTEL}) {
            ProtectedValue current = cryptoService.protect("секрет", mode, masterKey, USER_ID);
            ProtectedValue updated = cryptoService.reprotect(current, mode, masterKey, newKey, USER_ID);
            assertNotEquals(current.data(), updated.data());
            assertEquals(Optional.of("секрет"), cryptoService.reveal(updated, mode, newKey, USER_ID));
        }
    }

    @Test
    @DisplayName("Сервис: хеш-режимы не зависят от мастер-ключа и не перешифровываются")
    void reprotectKeepsIrreversibleModes() {
        ProtectedValue md5 = cryptoService.protect("secret", StorageMode.MD5, masterKey, USER_ID);
        ProtectedValue same = cryptoService.reprotect(md5, StorageMode.MD5, masterKey, new byte[32], USER_ID);
        assertEquals(md5.data(), same.data());
    }
}
