package ru.securevault.crypto;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;

import ru.securevault.exception.CryptoException;

/**
 * Вывод ключей и «разделение доменов» для одной и той же соли.
 *
 * <p>Мастер-пароль пользователя порождает два разных секрета: хеш для проверки
 * при входе и ключ шифрования хранилища. Использовать одну и ту же соль
 * напрямую для двух целей нежелательно, поэтому соль перед выводом ключа
 * пропускается через SHA-256 вместе с меткой назначения
 * ({@code purpose}). Это стандартный приём domain separation: даже при
 * совпадении соли производные значения не пересекаются.</p>
 */
public final class KeyDerivation {

    /**
     * Закрытый конструктор: класс утилитный, экземпляры не создаются.
     */
    private KeyDerivation() {
    }

    /**
     * Строит соль, привязанную к назначению ключа.
     *
     * @param salt    исходная случайная соль пользователя
     * @param purpose текстовая метка назначения, например {@code SecureVault-KEK-v1}
     * @return SHA-256(salt || purpose)
     */
    public static byte[] domainSeparatedSalt(byte[] salt, String purpose) {
        if (salt == null || salt.length == 0) {
            throw new CryptoException("Соль не должна быть пустой");
        }
        if (purpose == null || purpose.isBlank()) {
            throw new CryptoException("Метка назначения ключа не должна быть пустой");
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(salt);
            digest.update(purpose.getBytes(StandardCharsets.UTF_8));
            return digest.digest();
        } catch (NoSuchAlgorithmException exception) {
            throw new CryptoException("Алгоритм SHA-256 недоступен в провайдере JCA", exception);
        }
    }

    /**
     * Выводит ключ из пароля через PBKDF2 с солью, привязанной к назначению.
     *
     * @param password      мастер-пароль
     * @param salt          случайная соль пользователя
     * @param purpose       метка назначения ключа
     * @param iterations    число итераций PBKDF2
     * @param keyLengthBits длина ключа в битах
     * @return производный ключ
     */
    public static byte[] deriveKey(char[] password,
                                   byte[] salt,
                                   String purpose,
                                   int iterations,
                                   int keyLengthBits) {
        byte[] purposeSalt = domainSeparatedSalt(salt, purpose);
        try {
            return new PasswordHasher(iterations, keyLengthBits).derive(password, purposeSalt);
        } finally {
            Arrays.fill(purposeSalt, (byte) 0);
        }
    }

    /**
     * Выводит вспомогательный ключ из уже полученного мастер-ключа.
     *
     * <p>Используется для учебного шифра Фейстеля, которому нужен отдельный
     * 128-битный ключ на каждую запись. Ключ получается как
     * {@code SHA-256(masterKey || salt || purpose)} и обрезается до нужной длины.</p>
     *
     * @param masterKey     мастер-ключ сессии
     * @param salt          соль записи
     * @param purpose       метка назначения
     * @param keyLengthBytes требуемая длина ключа в байтах
     * @return производный ключ
     */
    public static byte[] deriveKeyFromKey(byte[] masterKey,
                                          byte[] salt,
                                          String purpose,
                                          int keyLengthBytes) {
        if (masterKey == null || masterKey.length == 0) {
            throw new CryptoException("Мастер-ключ не должен быть пустым");
        }
        if (keyLengthBytes <= 0) {
            throw new CryptoException("Длина ключа должна быть положительной");
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(masterKey);
            digest.update(salt == null ? new byte[0] : salt);
            digest.update(purpose.getBytes(StandardCharsets.UTF_8));
            byte[] full = digest.digest();
            return Arrays.copyOf(full, keyLengthBytes);
        } catch (NoSuchAlgorithmException exception) {
            throw new CryptoException("Алгоритм SHA-256 недоступен в провайдере JCA", exception);
        }
    }
}
