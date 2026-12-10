package ru.securevault.crypto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ru.securevault.exception.CryptoException;

class Md5HasherTest {

    private static final byte[] SALT = "0123456789abcdef".getBytes(StandardCharsets.UTF_8);

    private final Md5Hasher hasher = new Md5Hasher();

    @Test
    @DisplayName("MD5: результат — 32 шестнадцатеричных символа по формуле MD5(salt||password)")
    void producesDocumentedDigest() throws Exception {
        String hash = hasher.hash("secret", SALT);
        assertEquals(32, hash.length());
        assertTrue(hash.matches("[0-9a-f]{32}"));

        MessageDigest reference = MessageDigest.getInstance("MD5");
        reference.update(SALT);
        reference.update("secret".getBytes(StandardCharsets.UTF_8));
        assertEquals(HexFormat.of().formatHex(reference.digest()), hash);
    }

    @Test
    @DisplayName("MD5: соль меняет хеш одного и того же пароля")
    void saltChangesDigest() {
        byte[] otherSalt = "fedcba9876543210".getBytes(StandardCharsets.UTF_8);
        assertNotEquals(hasher.hash("secret", SALT), hasher.hash("secret", otherSalt));
    }

    @Test
    @DisplayName("MD5: хеш детерминирован при одинаковой соли")
    void digestIsDeterministic() {
        assertEquals(hasher.hash("secret", SALT), hasher.hash("secret", SALT));
    }

    @Test
    @DisplayName("MD5: проверка верного и неверного пароля")
    void verifiesPassword() {
        String hash = hasher.hash("Правильный!Пароль", SALT);
        assertTrue(hasher.verify("Правильный!Пароль", SALT, hash));
        assertFalse(hasher.verify("неправильный", SALT, hash));
        assertFalse(hasher.verify("Правильный!Пароль", "другая-соль".getBytes(StandardCharsets.UTF_8), hash));
    }

    @Test
    @DisplayName("MD5: повреждённый хеш обнаруживается")
    void rejectsCorruptedHash() {
        assertThrows(CryptoException.class, () -> hasher.verify("secret", SALT, "не-хеш"));
    }

    @Test
    @DisplayName("MD5: пустая соль и null недопустимы")
    void rejectsInvalidArguments() {
        assertThrows(CryptoException.class, () -> hasher.hash("secret", new byte[0]));
        assertThrows(CryptoException.class, () -> hasher.hash(null, SALT));
        assertThrows(CryptoException.class, () -> hasher.hash("secret", null));
    }

    @Test
    @DisplayName("MD5: необратим — в результате нет исходного пароля")
    void isIrreversible() {
        String hash = hasher.hash("my-secret-password", SALT);
        assertFalse(hash.contains("my-secret-password"));
    }
}
