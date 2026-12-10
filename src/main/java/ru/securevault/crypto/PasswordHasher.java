package ru.securevault.crypto;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.spec.InvalidKeySpecException;
import java.util.Base64;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

import ru.securevault.exception.CryptoException;

/**
 * Хеширование и вывод ключей по алгоритму PBKDF2-HMAC-SHA256.
 *
 * <p>PBKDF2 намеренно медленный: число итераций делает перебор пароля дорогим.
 * В проекте алгоритм используется дважды:</p>
 * <ul>
 *     <li>для хранения хеша мастер-пароля (проверка при входе);</li>
 *     <li>для вывода 256-битного ключа шифрования хранилища и для режима
 *         хранения «PBKDF2 с солью».</li>
 * </ul>
 *
 * <p>Пароль передаётся как {@code char[]}, чтобы его можно было обнулить после
 * использования и не держать в неизменяемых строках.</p>
 */
public final class PasswordHasher {

    private static final String ALGORITHM = "PBKDF2WithHmacSHA256";

    private final int iterations;
    private final int keyLengthBits;

    /**
     * @param iterations    число итераций PBKDF2 (должно быть положительным)
     * @param keyLengthBits длина результата в битах (например, 256)
     */
    public PasswordHasher(int iterations, int keyLengthBits) {
        if (iterations <= 0) {
            throw new IllegalArgumentException("Число итераций должно быть положительным");
        }
        if (keyLengthBits <= 0) {
            throw new IllegalArgumentException("Длина ключа должна быть положительной");
        }
        this.iterations = iterations;
        this.keyLengthBits = keyLengthBits;
    }

    /**
     * Вычисляет PBKDF2-хеш и кодирует его в Base64.
     *
     * @param password пароль
     * @param salt     случайная соль
     * @return хеш в Base64
     * @throws CryptoException если параметры некорректны или алгоритм недоступен
     */
    public String hash(char[] password, byte[] salt) {
        return Base64.getEncoder().encodeToString(derive(password, salt));
    }

    /**
     * Выводит сырой ключ PBKDF2.
     *
     * @param password пароль
     * @param salt     случайная соль
     * @return ключ заданной длины
     * @throws CryptoException если параметры некорректны или алгоритм недоступен
     */
    public byte[] derive(char[] password, byte[] salt) {
        if (password == null || password.length == 0) {
            throw new CryptoException("Пароль не должен быть пустым");
        }
        if (salt == null || salt.length == 0) {
            throw new CryptoException("Соль не должна быть пустой");
        }
        PBEKeySpec spec = new PBEKeySpec(password, salt, iterations, keyLengthBits);
        try {
            SecretKeyFactory factory = SecretKeyFactory.getInstance(ALGORITHM);
            return factory.generateSecret(spec).getEncoded();
        } catch (NoSuchAlgorithmException exception) {
            throw new CryptoException("Алгоритм " + ALGORITHM + " недоступен в провайдере JCA", exception);
        } catch (InvalidKeySpecException exception) {
            throw new CryptoException("Некорректные параметры PBKDF2", exception);
        } finally {
            spec.clearPassword();
        }
    }

    /**
     * Проверяет пароль по сохранённому Base64-хешу.
     *
     * @param password       проверяемый пароль
     * @param salt           соль, использованная при хешировании
     * @param expectedBase64 сохранённый хеш
     * @return {@code true}, если пароль подходит
     * @throws CryptoException если сохранённый хеш повреждён
     */
    public boolean verify(char[] password, byte[] salt, String expectedBase64) {
        if (password == null || salt == null || expectedBase64 == null) {
            return false;
        }
        byte[] expected;
        try {
            expected = Base64.getDecoder().decode(expectedBase64.trim());
        } catch (IllegalArgumentException exception) {
            throw new CryptoException("Сохранённый хеш пароля повреждён", exception);
        }
        byte[] actual = derive(password, salt);
        return MessageDigest.isEqual(expected, actual);
    }

    /**
     * @return число итераций PBKDF2
     */
    public int getIterations() {
        return iterations;
    }

    /**
     * @return длина результата в битах
     */
    public int getKeyLengthBits() {
        return keyLengthBits;
    }
}
