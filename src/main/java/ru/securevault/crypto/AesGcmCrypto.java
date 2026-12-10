package ru.securevault.crypto;

import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Objects;

import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import ru.securevault.exception.CryptoException;

/**
 * Шифрование AES-256-GCM с аутентификацией данных.
 *
 * <p>GCM — режим аутентифицированного шифрования: помимо конфиденциальности он
 * вычисляет тег, который обнаруживает любое изменение шифротекста, nonce или
 * ассоциированных данных. Поэтому подмена байтов в базе данных приводит к
 * ошибке расшифрования, а не к «мусору» на выходе.</p>
 *
 * <p>Для каждой операции шифрования генерируется новый случайный nonce
 * (по умолчанию 12 байт — рекомендованная длина для GCM). Повторное
 * использование nonce с тем же ключом недопустимо и исключено генератором.</p>
 */
public final class AesGcmCrypto {

    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int MIN_KEY_BYTES = 16;

    private final int nonceLengthBytes;
    private final int tagLengthBits;
    private final SecureRandom secureRandom = new SecureRandom();

    /**
     * @param nonceLengthBytes длина случайного nonce в байтах (обычно 12)
     * @param tagLengthBits    длина тега аутентификации в битах (обычно 128)
     */
    public AesGcmCrypto(int nonceLengthBytes, int tagLengthBits) {
        if (nonceLengthBytes < 8 || nonceLengthBytes > 32) {
            throw new IllegalArgumentException("Длина nonce должна быть от 8 до 32 байт");
        }
        if (tagLengthBits != 96 && tagLengthBits != 104 && tagLengthBits != 112
                && tagLengthBits != 120 && tagLengthBits != 128) {
            throw new IllegalArgumentException("Длина тега GCM должна быть 96..128 бит");
        }
        this.nonceLengthBytes = nonceLengthBytes;
        this.tagLengthBits = tagLengthBits;
    }

    /**
     * Шифрует данные и возвращает nonce вместе с шифротекстом.
     *
     * @param key            ключ AES длиной 16, 24 или 32 байта
     * @param plainText      открытые данные
     * @param associatedData ассоциированные данные или {@code null}
     * @return nonce и шифротекст (включая тег)
     * @throws CryptoException при некорректном ключе или ошибке шифрования
     */
    public EncryptedPayload encrypt(byte[] key, byte[] plainText, byte[] associatedData) {
        validateKey(key);
        Objects.requireNonNull(plainText, "plainText не должен быть null");
        byte[] nonce = new byte[nonceLengthBytes];
        secureRandom.nextBytes(nonce);
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(tagLengthBits, nonce));
            if (associatedData != null && associatedData.length > 0) {
                cipher.updateAAD(associatedData);
            }
            return new EncryptedPayload(nonce, cipher.doFinal(plainText));
        } catch (GeneralSecurityException exception) {
            throw new CryptoException("Не удалось зашифровать данные AES-GCM", exception);
        }
    }

    /**
     * Расшифровывает данные и проверяет тег аутентификации.
     *
     * @param key            ключ AES
     * @param nonce          nonce, использованный при шифровании
     * @param cipherText     шифротекст вместе с тегом
     * @param associatedData те же ассоциированные данные, что при шифровании
     * @return открытые данные
     * @throws CryptoException если ключ неверен или данные повреждены
     */
    public byte[] decrypt(byte[] key, byte[] nonce, byte[] cipherText, byte[] associatedData) {
        validateKey(key);
        if (nonce == null || nonce.length != nonceLengthBytes) {
            throw new CryptoException("Некорректная длина nonce для AES-GCM");
        }
        if (cipherText == null || cipherText.length < tagLengthBits / 8) {
            throw new CryptoException("Шифротекст короче тега аутентификации — данные повреждены");
        }
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(tagLengthBits, nonce));
            if (associatedData != null && associatedData.length > 0) {
                cipher.updateAAD(associatedData);
            }
            return cipher.doFinal(cipherText);
        } catch (AEADBadTagException exception) {
            throw new CryptoException("Данные повреждены или ключ неверен: проверка подлинности GCM не пройдена",
                    exception);
        } catch (GeneralSecurityException exception) {
            throw new CryptoException("Не удалось расшифровать данные AES-GCM", exception);
        }
    }

    /**
     * Проверяет, что ключ пригоден для AES.
     *
     * @param key ключ, возможно {@code null}
     * @throws CryptoException если длина ключа не 16, 24 или 32 байта
     */
    private static void validateKey(byte[] key) {
        if (key == null || key.length < MIN_KEY_BYTES
                || (key.length != 16 && key.length != 24 && key.length != 32)) {
            throw new CryptoException("Ключ AES должен иметь длину 16, 24 или 32 байта");
        }
    }

    /**
     * @return длина nonce в байтах
     */
    public int getNonceLengthBytes() {
        return nonceLengthBytes;
    }

    /**
     * @return длина тега аутентификации в битах
     */
    public int getTagLengthBits() {
        return tagLengthBits;
    }

    /**
     * Результат шифрования.
     *
     * @param nonce      случайный nonce
     * @param cipherText шифротекст с тегом аутентификации
     */
    public record EncryptedPayload(byte[] nonce, byte[] cipherText) {
    }
}
