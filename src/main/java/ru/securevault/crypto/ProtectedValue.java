package ru.securevault.crypto;

/**
 * Защищённое представление секрета, которое сохраняется в базе данных.
 *
 * @param data  основной результат: шифротекст, хеш, Base64-строка или открытый текст
 * @param salt  соль в Base64 либо {@code null}, если режим её не использует
 * @param nonce nonce в Base64 либо {@code null}, если режим его не использует
 */
public record ProtectedValue(String data, String salt, String nonce) {

    /**
     * @return {@code true}, если у значения есть соль
     */
    public boolean hasSalt() {
        return salt != null && !salt.isEmpty();
    }

    /**
     * @return {@code true}, если у значения есть nonce
     */
    public boolean hasNonce() {
        return nonce != null && !nonce.isEmpty();
    }

    /**
     * Не выводит {@code data}: даже шифротекст не должен попадать в журнал.
     *
     * @return описание без содержимого
     */
    @Override
    public String toString() {
        return "ProtectedValue{length=" + (data == null ? 0 : data.length())
                + ", salt=" + hasSalt() + ", nonce=" + hasNonce() + '}';
    }
}
