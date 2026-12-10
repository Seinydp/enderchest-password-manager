package ru.securevault.crypto;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ru.securevault.exception.CryptoException;

class AesGcmCryptoTest {

    private static final byte[] KEY = "0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8);
    private static final byte[] AAD = "SecureVault|v1|AES_GCM|uid=1".getBytes(StandardCharsets.UTF_8);

    private final AesGcmCrypto crypto = new AesGcmCrypto(12, 128);

    @Test
    @DisplayName("AES-GCM: шифрование и расшифрование возвращают исходные данные")
    void roundTripRestoresPlainText() {
        byte[] plain = "Пароль с кириллицей и эмодзи 🔐".getBytes(StandardCharsets.UTF_8);
        AesGcmCrypto.EncryptedPayload payload = crypto.encrypt(KEY, plain, AAD);
        assertArrayEquals(plain, crypto.decrypt(KEY, payload.nonce(), payload.cipherText(), AAD));
    }

    @Test
    @DisplayName("AES-GCM: каждый nonce случаен, шифротексты различаются")
    void nonceIsRandomForEveryEncryption() {
        byte[] plain = "same secret".getBytes(StandardCharsets.UTF_8);
        AesGcmCrypto.EncryptedPayload first = crypto.encrypt(KEY, plain, AAD);
        AesGcmCrypto.EncryptedPayload second = crypto.encrypt(KEY, plain, AAD);
        assertNotEquals(Arrays.toString(first.nonce()), Arrays.toString(second.nonce()));
        assertEquals(12, first.nonce().length);
        assertNotEquals(Arrays.toString(first.cipherText()), Arrays.toString(second.cipherText()));
    }

    @Test
    @DisplayName("AES-GCM: шифротекст содержит 16-байтный тег аутентификации")
    void cipherTextContainsAuthenticationTag() {
        byte[] plain = "1234567890".getBytes(StandardCharsets.UTF_8);
        AesGcmCrypto.EncryptedPayload payload = crypto.encrypt(KEY, plain, AAD);
        assertEquals(plain.length + 16, payload.cipherText().length);
    }

    @Test
    @DisplayName("AES-GCM: неверный ключ обнаруживается")
    void wrongKeyIsRejected() {
        byte[] plain = "secret".getBytes(StandardCharsets.UTF_8);
        AesGcmCrypto.EncryptedPayload payload = crypto.encrypt(KEY, plain, AAD);
        byte[] wrongKey = "fedcba9876543210fedcba9876543210".getBytes(StandardCharsets.UTF_8);
        assertThrows(CryptoException.class,
                () -> crypto.decrypt(wrongKey, payload.nonce(), payload.cipherText(), AAD));
    }

    @Test
    @DisplayName("AES-GCM: изменение шифротекста обнаруживается тегом")
    void tamperedCipherTextIsRejected() {
        byte[] plain = "secret".getBytes(StandardCharsets.UTF_8);
        AesGcmCrypto.EncryptedPayload payload = crypto.encrypt(KEY, plain, AAD);
        byte[] tampered = payload.cipherText().clone();
        tampered[0] ^= 0x01;
        assertThrows(CryptoException.class, () -> crypto.decrypt(KEY, payload.nonce(), tampered, AAD));
    }

    @Test
    @DisplayName("AES-GCM: изменение nonce обнаруживается")
    void tamperedNonceIsRejected() {
        byte[] plain = "secret".getBytes(StandardCharsets.UTF_8);
        AesGcmCrypto.EncryptedPayload payload = crypto.encrypt(KEY, plain, AAD);
        byte[] tamperedNonce = payload.nonce().clone();
        tamperedNonce[0] ^= 0x01;
        assertThrows(CryptoException.class,
                () -> crypto.decrypt(KEY, tamperedNonce, payload.cipherText(), AAD));
    }

    @Test
    @DisplayName("AES-GCM: изменение ассоциированных данных обнаруживается")
    void tamperedAssociatedDataIsRejected() {
        byte[] plain = "secret".getBytes(StandardCharsets.UTF_8);
        AesGcmCrypto.EncryptedPayload payload = crypto.encrypt(KEY, plain, AAD);
        byte[] otherAad = "SecureVault|v1|AES_GCM|uid=2".getBytes(StandardCharsets.UTF_8);
        assertThrows(CryptoException.class,
                () -> crypto.decrypt(KEY, payload.nonce(), payload.cipherText(), otherAad));
    }

    @Test
    @DisplayName("AES-GCM: некорректный ключ и nonce отклоняются")
    void rejectsInvalidKeyAndNonce() {
        byte[] plain = "secret".getBytes(StandardCharsets.UTF_8);
        AesGcmCrypto.EncryptedPayload payload = crypto.encrypt(KEY, plain, AAD);
        assertThrows(CryptoException.class,
                () -> crypto.decrypt(new byte[15], payload.nonce(), payload.cipherText(), AAD));
        assertThrows(CryptoException.class,
                () -> crypto.decrypt(KEY, new byte[8], payload.cipherText(), AAD));
        assertThrows(CryptoException.class, () -> crypto.encrypt(new byte[15], plain, AAD));
        assertThrows(CryptoException.class, () -> crypto.decrypt(KEY, payload.nonce(), new byte[4], AAD));
    }

    @Test
    @DisplayName("AES-GCM: пустые данные корректно шифруются")
    void encryptsEmptyPayload() {
        AesGcmCrypto.EncryptedPayload payload = crypto.encrypt(KEY, new byte[0], AAD);
        assertEquals(16, payload.cipherText().length);
        assertEquals(0, crypto.decrypt(KEY, payload.nonce(), payload.cipherText(), AAD).length);
    }

    @Test
    @DisplayName("AES-GCM: параметры конструктора проверяются")
    void validatesConstructorArguments() {
        assertThrows(IllegalArgumentException.class, () -> new AesGcmCrypto(4, 128));
        assertThrows(IllegalArgumentException.class, () -> new AesGcmCrypto(12, 64));
    }
}
