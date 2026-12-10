package ru.securevault.crypto;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;

import ru.securevault.exception.CryptoException;

/**
 * Учебный блочный шифр на основе сети Фейстеля.
 *
 * <p>Реализация демонстрирует классическую схему: 64-битный блок делится на две
 * 32-битные половины, за 16 раундов правая половина проходит через функцию
 * раунда и складывается по XOR с левой. Функция раунда не обязана быть
 * обратимой — обратимость обеспечивается самой структурой сети, за счёт чего
 * расшифрование выполняется теми же раундами в обратном порядке.</p>
 *
 * <p>Для произвольной длины данных используется режим CBC с PKCS#7-дополнением:
 * каждый блок складывается по XOR с предыдущим шифроблоком. Начальный вектор
 * детерминированно выводится из ключа через SHA-256 — для учебного примера
 * этого достаточно, но в промышленной системе IV должен быть случайным.</p>
 *
 * <p><strong>Ограничение:</strong> алгоритм не является промышленным стандартом
 * и не должен применяться для реальной защиты данных — для этого в проекте
 * есть {@link AesGcmCrypto}.</p>
 */
public final class FeistelCipher {

    /** Размер блока в байтах (64 бита). */
    public static final int BLOCK_SIZE_BYTES = 8;

    private static final int HALF_SIZE_BYTES = BLOCK_SIZE_BYTES / 2;
    private static final int MIN_ROUNDS = 4;

    private final int rounds;

    /**
     * @param rounds число раундов сети Фейстеля (чётное, не меньше 4)
     */
    public FeistelCipher(int rounds) {
        if (rounds < MIN_ROUNDS || rounds % 2 != 0) {
            throw new IllegalArgumentException("Число раундов должно быть чётным и не меньше " + MIN_ROUNDS);
        }
        this.rounds = rounds;
    }

    /**
     * Шифрует данные.
     *
     * @param key       ключ длиной не менее 8 байт
     * @param plainText открытые данные произвольной длины
     * @return шифротекст, длина которого кратна 8 байтам
     * @throws CryptoException при некорректном ключе
     */
    public byte[] encrypt(byte[] key, byte[] plainText) {
        validateKey(key);
        if (plainText == null) {
            throw new CryptoException("Нельзя зашифровать null-значение");
        }
        int[] roundKeys = expandKey(key);
        byte[] padded = pad(plainText);
        byte[] result = new byte[padded.length];
        byte[] previous = initialVector(key);
        byte[] block = new byte[BLOCK_SIZE_BYTES];
        for (int offset = 0; offset < padded.length; offset += BLOCK_SIZE_BYTES) {
            System.arraycopy(padded, offset, block, 0, BLOCK_SIZE_BYTES);
            xorInPlace(block, previous);
            encryptBlock(block, roundKeys);
            System.arraycopy(block, 0, result, offset, BLOCK_SIZE_BYTES);
            previous = Arrays.copyOfRange(result, offset, offset + BLOCK_SIZE_BYTES);
        }
        return result;
    }

    /**
     * Расшифровывает данные, зашифрованные методом {@link #encrypt(byte[], byte[])}.
     *
     * @param key        ключ той же длины, что при шифровании
     * @param cipherText шифротекст, длина которого кратна 8 байтам
     * @return открытые данные
     * @throws CryptoException если данные повреждены или ключ неверен
     */
    public byte[] decrypt(byte[] key, byte[] cipherText) {
        validateKey(key);
        if (cipherText == null || cipherText.length == 0 || cipherText.length % BLOCK_SIZE_BYTES != 0) {
            throw new CryptoException("Длина шифротекста не кратна размеру блока");
        }
        int[] roundKeys = expandKey(key);
        byte[] result = new byte[cipherText.length];
        byte[] previous = initialVector(key);
        byte[] block = new byte[BLOCK_SIZE_BYTES];
        for (int offset = 0; offset < cipherText.length; offset += BLOCK_SIZE_BYTES) {
            System.arraycopy(cipherText, offset, block, 0, BLOCK_SIZE_BYTES);
            byte[] current = Arrays.copyOf(block, BLOCK_SIZE_BYTES);
            decryptBlock(block, roundKeys);
            xorInPlace(block, previous);
            System.arraycopy(block, 0, result, offset, BLOCK_SIZE_BYTES);
            previous = current;
        }
        return unpad(result);
    }

    /**
     * @return число раундов
     */
    public int getRounds() {
        return rounds;
    }

    /**
     * Шифрует один 64-битный блок прямыми раундами сети Фейстеля.
     *
     * <p>Перед записью результата половины меняются местами: это финальная
     * перестановка, которая делает структуру сети симметричной.</p>
     *
     * @param block     блок из 8 байт, шифруется на месте
     * @param roundKeys раундовые ключи
     */

    private void encryptBlock(byte[] block, int[] roundKeys) {
        int left = readInt(block, 0);
        int right = readInt(block, HALF_SIZE_BYTES);
        for (int round = 0; round < rounds; round++) {
            int newLeft = right;
            int newRight = left ^ roundFunction(right, roundKeys[round]);
            left = newLeft;
            right = newRight;
        }
        // Финальная перестановка половин.
        writeInt(block, 0, right);
        writeInt(block, HALF_SIZE_BYTES, left);
    }

    /**
     * Расшифровывает один 64-битный блок обратными раундами.
     *
     * <p>Используются те же раундовые ключи в обратном порядке — именно это
     * свойство и делает сеть Фейстеля обратимой без обращения функции раунда.</p>
     *
     * @param block     блок из 8 байт, расшифровывается на месте
     * @param roundKeys раундовые ключи
     */

    private void decryptBlock(byte[] block, int[] roundKeys) {
        int left = readInt(block, 0);
        int right = readInt(block, HALF_SIZE_BYTES);
        // Восстанавливаем состояние после последнего раунда.
        int currentLeft = right;
        int currentRight = left;
        for (int round = rounds - 1; round >= 0; round--) {
            int newRight = currentLeft;
            int newLeft = currentRight ^ roundFunction(currentLeft, roundKeys[round]);
            currentLeft = newLeft;
            currentRight = newRight;
        }
        writeInt(block, 0, currentLeft);
        writeInt(block, HALF_SIZE_BYTES, currentRight);
    }

    /**
     * Функция раунда: нелинейно перемешивает половину блока с раундовым ключом.
     *
     * <p>Обратимость не требуется: результат используется только в XOR. Умножение
     * на константу и вращения дают хорошее перемешивание битов для учебного примера.</p>
     *
     * @param half     правая половина блока
     * @param roundKey ключ текущего раунда
     * @return перемешанное 32-битное значение
     */

    private static int roundFunction(int half, int roundKey) {
        int mixed = half ^ roundKey;
        mixed = Integer.rotateLeft(mixed * 0x9E3779B1, 5);
        mixed ^= Integer.rotateRight(mixed, 13);
        return mixed;
    }

    /**
     * Разворачивает ключ в набор раундовых ключей.
     *
     * <p>Ключ хешируется SHA-256, после чего из дайджеста выбираются 4-байтные
     * фрагменты со сдвигом на номер раунда и складываются с константой.</p>
     *
     * @param key исходный ключ
     * @return по одному 32-битному ключу на раунд
     */

    private int[] expandKey(byte[] key) {
        byte[] digest = sha256(key);
        int[] roundKeys = new int[rounds];
        for (int round = 0; round < rounds; round++) {
            int offset = (round * 4) % (digest.length - 4);
            roundKeys[round] = readInt(digest, offset) ^ (round * 0x9E3779B9);
        }
        return roundKeys;
    }

    /**
     * Выводит начальный вектор CBC из ключа.
     *
     * <p>Детерминированный IV выбран для учебного примера: он не требует хранить
     * дополнительное поле в базе. В промышленной системе IV должен быть случайным.</p>
     *
     * @param key ключ шифрования
     * @return первые 8 байт SHA-256(key || метка)
     */

    private static byte[] initialVector(byte[] key) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(key);
            digest.update("SecureVault-Feistel-IV".getBytes(StandardCharsets.UTF_8));
            return Arrays.copyOf(digest.digest(), BLOCK_SIZE_BYTES);
        } catch (NoSuchAlgorithmException exception) {
            throw new CryptoException("Алгоритм SHA-256 недоступен в провайдере JCA", exception);
        }
    }

    /**
     * Считает SHA-256 от переданных данных.
     *
     * @param data исходные байты
     * @return 32 байта дайджеста
     * @throws CryptoException если алгоритм недоступен в провайдере JCA
     */

    private static byte[] sha256(byte[] data) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(data);
        } catch (NoSuchAlgorithmException exception) {
            throw new CryptoException("Алгоритм SHA-256 недоступен в провайдере JCA", exception);
        }
    }

    /**
     * Дополняет данные по PKCS#7 до кратности размеру блока.
     *
     * @param data открытые данные
     * @return данные, длина которых кратна 8 байтам
     */

    private static byte[] pad(byte[] data) {
        int padding = BLOCK_SIZE_BYTES - (data.length % BLOCK_SIZE_BYTES);
        byte[] padded = Arrays.copyOf(data, data.length + padding);
        Arrays.fill(padded, data.length, padded.length, (byte) padding);
        return padded;
    }

    /**
     * Снимает дополнение PKCS#7 и проверяет его корректность.
     *
     * @param data расшифрованные данные
     * @return данные без дополнения
     * @throws CryptoException если дополнение повреждено (неверный ключ или порча данных)
     */

    private static byte[] unpad(byte[] data) {
        int padding = data[data.length - 1] & 0xFF;
        if (padding < 1 || padding > BLOCK_SIZE_BYTES || padding > data.length) {
            throw new CryptoException("Данные повреждены: некорректное дополнение");
        }
        for (int index = data.length - padding; index < data.length; index++) {
            if ((data[index] & 0xFF) != padding) {
                throw new CryptoException("Данные повреждены: некорректное дополнение");
            }
        }
        return Arrays.copyOf(data, data.length - padding);
    }

    /**
     * Складывает два массива одинаковой длины по XOR.
     *
     * @param target массив, который изменяется на месте
     * @param mask   маска той же длины
     */

    private static void xorInPlace(byte[] target, byte[] mask) {
        for (int index = 0; index < target.length; index++) {
            target[index] ^= mask[index];
        }
    }

    /**
     * Проверяет длину ключа шифра Фейстеля.
     *
     * @param key ключ, возможно {@code null}
     * @throws CryptoException если ключ короче 8 байт
     */

    private static void validateKey(byte[] key) {
        if (key == null || key.length < 8) {
            throw new CryptoException("Ключ Фейстеля должен быть не короче 8 байт");
        }
    }

    /**
     * Читает 32-битное число в порядке big-endian.
     *
     * @param data   массив с данными
     * @param offset позиция начала числа
     * @return прочитанное значение
     */

    private static int readInt(byte[] data, int offset) {
        return ((data[offset] & 0xFF) << 24)
                | ((data[offset + 1] & 0xFF) << 16)
                | ((data[offset + 2] & 0xFF) << 8)
                | (data[offset + 3] & 0xFF);
    }

    /**
     * Записывает 32-битное число в порядке big-endian.
     *
     * @param data   массив, куда пишется значение
     * @param offset позиция записи
     * @param value  записываемое значение
     */
    private static void writeInt(byte[] data, int offset, int value) {
        data[offset] = (byte) (value >>> 24);
        data[offset + 1] = (byte) (value >>> 16);
        data[offset + 2] = (byte) (value >>> 8);
        data[offset + 3] = (byte) value;
    }
}
