package ru.securevault.crypto;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import ru.securevault.exception.CryptoException;

/**
 * Необратимое хеширование MD5 со случайной солью.
 *
 * <p>MD5 — устаревший алгоритм: он быстрый и уязвим к перебору и коллизиям,
 * поэтому применяется в проекте <em>только</em> как учебная демонстрация
 * необратимого хеширования. Для защиты мастер-пароля MD5 не используется.</p>
 *
 * <p>Формула: {@code MD5(salt || password)}, результат — 32 шестнадцатеричных
 * символа. Соль хранится рядом с хешем и делает невозможным использование
 * предвычисленных радужных таблиц. Исходный пароль восстановить нельзя,
 * поэтому режим поддерживает только проверку введённого значения.</p>
 */
public final class Md5Hasher {

    /**
     * Хеширует пароль с солью.
     *
     * @param plainText пароль в открытом виде
     * @param salt      случайная соль
     * @return хеш в нижнем шестнадцатеричном регистре
     * @throws CryptoException если алгоритм MD5 недоступен в JCA
     */
    public String hash(String plainText, byte[] salt) {
        if (plainText == null) {
            throw new CryptoException("Нельзя хешировать null-значение");
        }
        if (salt == null || salt.length == 0) {
            throw new CryptoException("Для MD5 требуется непустая соль");
        }
        return HexFormat.of().formatHex(digest(plainText, salt));
    }

    /**
     * Проверяет, соответствует ли пароль сохранённому хешу.
     *
     * <p>Сравнение выполняется в постоянном времени
     * ({@link MessageDigest#isEqual}), чтобы не давать возможности для
     * атак по времени.</p>
     *
     * @param plainText    проверяемый пароль
     * @param salt         соль, сохранённая рядом с хешем
     * @param expectedHash ожидаемый хеш в шестнадцатеричном виде
     * @return {@code true}, если пароль подходит
     */
    public boolean verify(String plainText, byte[] salt, String expectedHash) {
        if (plainText == null || expectedHash == null || salt == null) {
            return false;
        }
        byte[] actual;
        byte[] expected;
        try {
            actual = digest(plainText, salt);
            expected = HexFormat.of().parseHex(expectedHash.trim());
        } catch (IllegalArgumentException exception) {
            throw new CryptoException("Сохранённый MD5-хеш повреждён", exception);
        }
        return MessageDigest.isEqual(actual, expected);
    }

    /**
     * Считает сырой MD5-дайджест от {@code salt || password}.
     *
     * <p>Метод скрыт внутри класса: снаружи доступны только {@link #hash(String, byte[])}
     * и {@link #verify(String, byte[], String)}, чтобы никто не получил
     * необработанный дайджест без шестнадцатеричного представления.</p>
     *
     * @param plainText пароль в открытом виде
     * @param salt      соль
     * @return 16 байт дайджеста MD5
     * @throws CryptoException если алгоритм MD5 недоступен в JCA
     */

    private static byte[] digest(String plainText, byte[] salt) {
        try {
            MessageDigest digest = MessageDigest.getInstance("MD5");
            digest.update(salt);
            digest.update(plainText.getBytes(StandardCharsets.UTF_8));
            return digest.digest();
        } catch (NoSuchAlgorithmException exception) {
            throw new CryptoException("Алгоритм MD5 недоступен в провайдере JCA", exception);
        }
    }
}
