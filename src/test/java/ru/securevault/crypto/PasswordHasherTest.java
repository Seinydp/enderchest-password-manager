package ru.securevault.crypto;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ru.securevault.exception.CryptoException;

class PasswordHasherTest {

    private static final byte[] SALT = "0123456789abcdef".getBytes(StandardCharsets.UTF_8);

    private final PasswordHasher hasher = new PasswordHasher(1_000, 256);

    @Test
    @DisplayName("PBKDF2: одинаковые пароль и соль дают одинаковый хеш")
    void hashIsDeterministic() {
        char[] password = "Master!Pass1".toCharArray();
        assertEquals(hasher.hash(password, SALT), hasher.hash(password, SALT));
    }

    @Test
    @DisplayName("PBKDF2: разные соли дают разные хеши")
    void differentSaltsProduceDifferentHashes() {
        char[] password = "Master!Pass1".toCharArray();
        byte[] otherSalt = "fedcba9876543210".getBytes(StandardCharsets.UTF_8);
        assertNotEquals(hasher.hash(password, SALT), hasher.hash(password, otherSalt));
    }

    @Test
    @DisplayName("PBKDF2: проверка верного и неверного пароля")
    void verifiesPassword() {
        char[] password = "Master!Pass1".toCharArray();
        String hash = hasher.hash(password, SALT);
        assertTrue(hasher.verify("Master!Pass1".toCharArray(), SALT, hash));
        assertFalse(hasher.verify("Master!Pass2".toCharArray(), SALT, hash));
        assertFalse(hasher.verify("Master!Pass1".toCharArray(),
                "другая соль!".getBytes(StandardCharsets.UTF_8), hash));
    }

    @Test
    @DisplayName("PBKDF2: длина производного ключа соответствует настройке")
    void derivesRequestedKeyLength() {
        byte[] key = hasher.derive("password".toCharArray(), SALT);
        assertEquals(32, key.length);
        assertEquals(1_000, hasher.getIterations());
        assertEquals(256, hasher.getKeyLengthBits());
    }

    @Test
    @DisplayName("PBKDF2: разные пароли дают разные ключи")
    void differentPasswordsProduceDifferentKeys() {
        byte[] first = hasher.derive("password-one".toCharArray(), SALT);
        byte[] second = hasher.derive("password-two".toCharArray(), SALT);
        assertFalse(Arrays.equals(first, second));
    }

    @Test
    @DisplayName("PBKDF2: повреждённый хеш и пустые аргументы отклоняются")
    void rejectsInvalidArguments() {
        assertThrows(CryptoException.class,
                () -> hasher.verify("password".toCharArray(), SALT, "###"));
        assertThrows(CryptoException.class, () -> hasher.hash(new char[0], SALT));
        assertThrows(CryptoException.class, () -> hasher.derive(null, SALT));
        assertThrows(CryptoException.class, () -> hasher.hash("password".toCharArray(), new byte[0]));
    }

    @Test
    @DisplayName("PBKDF2: недопустимые параметры конструктора отклоняются")
    void rejectsInvalidParameters() {
        assertThrows(IllegalArgumentException.class, () -> new PasswordHasher(0, 256));
        assertThrows(IllegalArgumentException.class, () -> new PasswordHasher(1000, 0));
    }

    @Test
    @DisplayName("PBKDF2: хеш не содержит исходный пароль")
    void hashDoesNotContainPassword() {
        String hash = hasher.hash("Very-Secret-Password".toCharArray(), SALT);
        assertFalse(hash.contains("Very-Secret-Password"));
        assertArrayEquals("0123456789abcdef".getBytes(StandardCharsets.UTF_8), SALT);
    }
}
