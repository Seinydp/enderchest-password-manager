package ru.securevault.crypto;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import ru.securevault.exception.CryptoException;

/**
 * Обратимое кодирование Base64.
 *
 * <p><strong>Base64 — это кодирование, а не шифрование.</strong> Оно не содержит
 * ключа и не защищает данные: любой, кто получил доступ к базе, декодирует
 * значение обратно в пароль. Класс существует в проекте как наглядная
 * демонстрация разницы между кодированием и криптографией и используется
 * внутри других алгоритмов для представления бинарных данных строками.</p>
 */
public final class Base64Encoder {

    /**
     * Закрытый конструктор: класс утилитный, экземпляры не создаются.
     */

    private Base64Encoder() {
    }

    /**
     * Кодирует строку UTF-8 в Base64.
     *
     * @param plainText исходная строка
     * @return Base64-представление
     * @throws CryptoException если строка равна {@code null}
     */
    public static String encode(String plainText) {
        if (plainText == null) {
            throw new CryptoException("Нельзя закодировать null-значение");
        }
        return encode(plainText.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Кодирует массив байт в Base64.
     *
     * @param data исходные данные
     * @return Base64-представление
     */
    public static String encode(byte[] data) {
        if (data == null) {
            throw new CryptoException("Нельзя закодировать null-значение");
        }
        return Base64.getEncoder().encodeToString(data);
    }

    /**
     * Декодирует Base64 в строку UTF-8.
     *
     * @param encoded Base64-строка
     * @return исходная строка
     * @throws CryptoException если строка повреждена или не является Base64
     */
    public static String decode(String encoded) {
        return new String(decodeToBytes(encoded), StandardCharsets.UTF_8);
    }

    /**
     * Декодирует Base64 в массив байт.
     *
     * @param encoded Base64-строка
     * @return исходные данные
     * @throws CryptoException если строка повреждена или не является Base64
     */
    public static byte[] decodeToBytes(String encoded) {
        if (encoded == null) {
            throw new CryptoException("Нельзя декодировать null-значение");
        }
        try {
            return Base64.getDecoder().decode(encoded.trim());
        } catch (IllegalArgumentException exception) {
            throw new CryptoException("Значение не является корректной строкой Base64", exception);
        }
    }
}
