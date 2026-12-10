package ru.securevault.crypto;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ru.securevault.exception.CryptoException;

class FeistelCipherTest {

    private static final byte[] KEY = "0123456789abcdef".getBytes(StandardCharsets.UTF_8);

    private final FeistelCipher cipher = new FeistelCipher(16);

    @Test
    @DisplayName("Фейстель: шифрование и расшифрование возвращают исходные данные")
    void roundTripRestoresData() {
        for (String sample : new String[]{"", "a", "1234567", "12345678", "123456789",
                "Пароль с кириллицей и символом 🔐", "x".repeat(500)}) {
            byte[] plain = sample.getBytes(StandardCharsets.UTF_8);
            byte[] encrypted = cipher.encrypt(KEY, plain);
            assertEquals(0, encrypted.length % FeistelCipher.BLOCK_SIZE_BYTES,
                    "длина шифротекста должна быть кратна размеру блока");
            assertArrayEquals(plain, cipher.decrypt(KEY, encrypted), "данные должны восстановиться");
        }
    }

    @Test
    @DisplayName("Фейстель: шифротекст не содержит открытый текст")
    void cipherTextDiffersFromPlainText() {
        String plain = "SuperSecret123";
        byte[] encrypted = cipher.encrypt(KEY, plain.getBytes(StandardCharsets.UTF_8));
        assertFalse(new String(encrypted, StandardCharsets.ISO_8859_1).contains(plain));
    }

    @Test
    @DisplayName("Фейстель: дополнение PKCS#7 добавляет целый блок")
    void paddingAddsWholeBlock() {
        assertEquals(8, cipher.encrypt(KEY, new byte[0]).length);
        assertEquals(16, cipher.encrypt(KEY, new byte[8]).length);
        assertEquals(16, cipher.encrypt(KEY, "12345678".getBytes(StandardCharsets.UTF_8)).length);
        assertEquals(24, cipher.encrypt(KEY, "1234567890123456".getBytes(StandardCharsets.UTF_8)).length);
    }

    @Test
    @DisplayName("Фейстель: одинаковые данные и ключ дают одинаковый шифротекст (CBC с IV из ключа)")
    void encryptionIsDeterministic() {
        byte[] first = cipher.encrypt(KEY, "payload".getBytes(StandardCharsets.UTF_8));
        byte[] second = cipher.encrypt(KEY, "payload".getBytes(StandardCharsets.UTF_8));
        assertArrayEquals(first, second);
    }

    @Test
    @DisplayName("Фейстель: неверный ключ не восстанавливает данные")
    void wrongKeyDoesNotRestoreData() {
        byte[] plain = "секрет".getBytes(StandardCharsets.UTF_8);
        byte[] encrypted = cipher.encrypt(KEY, plain);
        byte[] wrongKey = "fedcba9876543210".getBytes(StandardCharsets.UTF_8);
        boolean broken;
        try {
            byte[] restored = cipher.decrypt(wrongKey, encrypted);
            broken = !Arrays.equals(plain, restored);
        } catch (CryptoException exception) {
            broken = true;
        }
        assertTrue(broken, "неверный ключ не должен возвращать исходные данные");
    }

    @Test
    @DisplayName("Фейстель: изменение байта шифротекста ломает расшифрование")
    void tamperingIsDetected() {
        byte[] encrypted = cipher.encrypt(KEY, "важный пароль".getBytes(StandardCharsets.UTF_8));
        byte[] tampered = encrypted.clone();
        tampered[0] ^= 0x01;
        boolean broken;
        try {
            byte[] restored = cipher.decrypt(KEY, tampered);
            broken = !Arrays.equals("важный пароль".getBytes(StandardCharsets.UTF_8), restored);
        } catch (CryptoException exception) {
            broken = true;
        }
        assertTrue(broken, "повреждённый шифротекст не должен расшифровываться в исходные данные");
    }

    @Test
    @DisplayName("Фейстель: неверная длина шифротекста отклоняется")
    void rejectsInvalidCipherTextLength() {
        assertThrows(CryptoException.class, () -> cipher.decrypt(KEY, new byte[7]));
        assertThrows(CryptoException.class, () -> cipher.decrypt(KEY, new byte[0]));
        assertThrows(CryptoException.class, () -> cipher.decrypt(KEY, null));
    }

    @Test
    @DisplayName("Фейстель: короткий ключ и некорректное число раундов отклоняются")
    void rejectsInvalidConfiguration() {
        assertThrows(CryptoException.class, () -> cipher.encrypt(new byte[4], new byte[8]));
        assertThrows(IllegalArgumentException.class, () -> new FeistelCipher(15));
        assertThrows(IllegalArgumentException.class, () -> new FeistelCipher(2));
    }

    @Test
    @DisplayName("Фейстель: число раундов доступно для отчёта")
    void exposesRounds() {
        assertEquals(16, cipher.getRounds());
    }
}
