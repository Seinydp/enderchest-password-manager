package ru.securevault.crypto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ru.securevault.exception.CryptoException;

class Base64EncoderTest {

    @Test
    @DisplayName("Base64: кодирование и декодирование ASCII")
    void encodesAndDecodesAscii() {
        assertEquals("aGVsbG8=", Base64Encoder.encode("hello"));
        assertEquals("hello", Base64Encoder.decode("aGVsbG8="));
    }

    @Test
    @DisplayName("Base64: кириллица и эмодзи сохраняются без потерь")
    void preservesUnicode() {
        String secret = "Пароль-秘密-🔐";
        String encoded = Base64Encoder.encode(secret);
        assertNotEquals(secret, encoded);
        assertEquals(secret, Base64Encoder.decode(encoded));
    }

    @Test
    @DisplayName("Base64: пустая строка кодируется в пустую строку")
    void handlesEmptyString() {
        assertEquals("", Base64Encoder.encode(""));
        assertEquals("", Base64Encoder.decode(""));
    }

    @Test
    @DisplayName("Base64: бинарные данные проходят без изменений")
    void handlesBinaryData() {
        byte[] data = {0, 1, 2, 3, (byte) 0xFF, (byte) 0x80};
        byte[] decoded = Base64Encoder.decodeToBytes(Base64Encoder.encode(data));
        assertEquals(data.length, decoded.length);
        for (int index = 0; index < data.length; index++) {
            assertEquals(data[index], decoded[index]);
        }
    }

    @Test
    @DisplayName("Base64: повреждённая строка приводит к CryptoException")
    void rejectsMalformedInput() {
        assertThrows(CryptoException.class, () -> Base64Encoder.decode("не-base64!!"));
    }

    @Test
    @DisplayName("Base64: null недопустим")
    void rejectsNull() {
        assertThrows(CryptoException.class, () -> Base64Encoder.encode((String) null));
        assertThrows(CryptoException.class, () -> Base64Encoder.decode(null));
    }
}
