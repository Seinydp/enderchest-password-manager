package ru.securevault.crypto;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.Objects;
import java.util.Optional;

import ru.securevault.config.AppConfig;
import ru.securevault.exception.CryptoException;
import ru.securevault.model.StorageMode;

/**
 * Единая точка входа ко всем криптографическим стратегиям проекта.
 *
 * <p>Сервис инкапсулирует выбор алгоритма по {@link StorageMode}, работу с
 * солью и nonce, а также проверку подлинности данных. Слой бизнес-логики не
 * работает с JCA напрямую и не знает деталей представления шифротекста.</p>
 *
 * <p>Ключ шифрования хранилища выводится из мастер-пароля функцией PBKDF2 с
 * индивидуальной случайной солью пользователя и меткой назначения
 * {@code SecureVault-KEK-v1} (см. {@link KeyDerivation}). В базе данных ключ
 * не хранится ни в каком виде: он существует только в памяти в течение сессии.</p>
 */
public final class CryptoService {

    /** Метка назначения для вывода ключа шифрования хранилища. */
    public static final String KEY_PURPOSE = "SecureVault-KEK-v1";

    /** Метка назначения для вывода ключа учебного шифра Фейстеля. */
    public static final String FEISTEL_PURPOSE = "SecureVault-Feistel-Key-v1";

    private final AppConfig config;
    private final PasswordHasher masterPasswordHasher;
    private final PasswordHasher entryPasswordHasher;
    private final AesGcmCrypto aesGcm;
    private final FeistelCipher feistel;
    private final Md5Hasher md5Hasher = new Md5Hasher();
    private final SecureRandom secureRandom = new SecureRandom();

    /**
     * @param config настройки приложения с параметрами алгоритмов
     */
    public CryptoService(AppConfig config) {
        this.config = Objects.requireNonNull(config, "config не должен быть null");
        this.masterPasswordHasher = new PasswordHasher(config.getMasterPbkdf2Iterations(),
                config.getPbkdf2KeyLengthBits());
        this.entryPasswordHasher = new PasswordHasher(config.getEntryPbkdf2Iterations(),
                config.getPbkdf2KeyLengthBits());
        this.aesGcm = new AesGcmCrypto(config.getAesNonceLengthBytes(), config.getAesTagLengthBits());
        this.feistel = new FeistelCipher(config.getFeistelRounds());
    }

    /**
     * Генерирует случайную соль стандартной длины.
     *
     * @return соль из {@link AppConfig#getSaltLengthBytes()} случайных байт
     */
    public byte[] generateSalt() {
        return generateSalt(config.getSaltLengthBytes());
    }

    /**
     * Хеширует мастер-пароль для хранения в базе данных.
     *
     * @param password мастер-пароль
     * @param salt     индивидуальная соль пользователя
     * @return PBKDF2-хеш в Base64
     */
    public String hashMasterPassword(char[] password, byte[] salt) {
        return masterPasswordHasher.hash(password, salt);
    }

    /**
     * Проверяет мастер-пароль по сохранённому хешу.
     *
     * @param password     введённый мастер-пароль
     * @param salt         сохранённая соль
     * @param expectedHash сохранённый хеш в Base64
     * @return {@code true}, если пароль верен
     */
    public boolean verifyMasterPassword(char[] password, byte[] salt, String expectedHash) {
        return masterPasswordHasher.verify(password, salt, expectedHash);
    }

    /**
     * Выводит ключ шифрования хранилища из мастер-пароля.
     *
     * @param password мастер-пароль
     * @param salt     индивидуальная соль пользователя
     * @return 256-битный ключ
     */
    public byte[] deriveMasterKey(char[] password, byte[] salt) {
        return KeyDerivation.deriveKey(password, salt, KEY_PURPOSE,
                config.getMasterPbkdf2Iterations(), config.getAesKeyLengthBits());
    }

    /**
     * Защищает секрет выбранным способом.
     *
     * @param secret    пароль в открытом виде
     * @param mode      режим хранения
     * @param masterKey ключ сессии (нужен для Фейстеля и AES-GCM)
     * @param userId    идентификатор владельца (входит в ассоциированные данные AES)
     * @return защищённое представление для сохранения в базе данных
     */
    public ProtectedValue protect(String secret, StorageMode mode, byte[] masterKey, long userId) {
        if (secret == null) {
            throw new CryptoException("Нельзя защитить null-значение");
        }
        if (mode == null) {
            throw new CryptoException("Режим хранения не задан");
        }
        return switch (mode) {
            case PLAIN -> new ProtectedValue(secret, null, null);
            case BASE64 -> new ProtectedValue(Base64Encoder.encode(secret), null, null);
            case MD5 -> protectWithMd5(secret);
            case PBKDF2 -> protectWithPbkdf2(secret);
            case FEISTEL -> protectWithFeistel(secret, requireKey(masterKey));
            case AES_GCM -> protectWithAes(secret, requireKey(masterKey), userId);
        };
    }

    /**
     * Восстанавливает секрет, если режим обратим.
     *
     * @param value     защищённое представление из базы данных
     * @param mode      режим хранения
     * @param masterKey ключ сессии
     * @param userId    идентификатор владельца
     * @return открытый пароль либо пустой {@link Optional} для необратимых режимов
     */
    public Optional<String> reveal(ProtectedValue value, StorageMode mode, byte[] masterKey, long userId) {
        Objects.requireNonNull(value, "value не должен быть null");
        Objects.requireNonNull(mode, "mode не должен быть null");
        return switch (mode) {
            case PLAIN -> Optional.of(value.data());
            case BASE64 -> Optional.of(Base64Encoder.decode(value.data()));
            case MD5, PBKDF2 -> Optional.empty();
            case FEISTEL -> Optional.of(revealFeistel(value, requireKey(masterKey)));
            case AES_GCM -> Optional.of(revealAes(value, requireKey(masterKey), userId));
        };
    }

    /**
     * Проверяет, соответствует ли введённое значение сохранённому.
     *
     * <p>Для необратимых режимов сравниваются хеши, для обратимых — результат
     * расшифрования. Метод позволяет реализовать «проверку пароля» там, где
     * показать исходный секрет невозможно.</p>
     *
     * @param candidate введённое пользователем значение
     * @param value     защищённое представление из базы данных
     * @param mode      режим хранения
     * @param masterKey ключ сессии (может быть {@code null} для хеш-режимов)
     * @param userId    идентификатор владельца
     * @return {@code true}, если значение совпадает
     */
    public boolean verifySecret(String candidate,
                                ProtectedValue value,
                                StorageMode mode,
                                byte[] masterKey,
                                long userId) {
        if (candidate == null) {
            return false;
        }
        return switch (mode) {
            case MD5 -> md5Hasher.verify(candidate, decodeSalt(value.salt()), value.data());
            case PBKDF2 -> entryPasswordHasher.verify(candidate.toCharArray(), decodeSalt(value.salt()), value.data());
            case PLAIN, BASE64, FEISTEL, AES_GCM ->
                    reveal(value, mode, masterKey, userId).map(candidate::equals).orElse(false);
        };
    }

    /**
     * Перешифровывает значение старым ключом и защищает новым.
     *
     * <p>Используется при смене мастер-пароля. Режимы, не зависящие от ключа
     * (открытый текст, Base64, хеши), возвращаются без изменений.</p>
     *
     * @param value   текущее защищённое представление
     * @param mode    режим хранения
     * @param oldKey  прежний ключ сессии
     * @param newKey  новый ключ сессии
     * @param userId  идентификатор владельца
     * @return значение, защищённое новым ключом
     */
    public ProtectedValue reprotect(ProtectedValue value,
                                    StorageMode mode,
                                    byte[] oldKey,
                                    byte[] newKey,
                                    long userId) {
        if (mode != StorageMode.FEISTEL && mode != StorageMode.AES_GCM) {
            return value;
        }
        String plainSecret = reveal(value, mode, oldKey, userId)
                .orElseThrow(() -> new CryptoException("Не удалось восстановить секрет для перешифрования"));
        return protect(plainSecret, mode, newKey, userId);
    }

    /**
     * @return число итераций PBKDF2 для мастер-пароля (для окна настроек)
     */
    public int getMasterIterations() {
        return masterPasswordHasher.getIterations();
    }

    /**
     * @return число итераций PBKDF2 для режима хранения секретов
     */
    public int getEntryIterations() {
        return entryPasswordHasher.getIterations();
    }

    /**
     * @return длина тега аутентификации AES-GCM в битах
     */
    public int getGcmTagBits() {
        return aesGcm.getTagLengthBits();
    }

    /**
     * @return длина nonce AES-GCM в байтах
     */
    public int getNonceLengthBytes() {
        return aesGcm.getNonceLengthBytes();
    }

    /**
     * @return число раундов учебного шифра Фейстеля
     */
    public int getFeistelRounds() {
        return feistel.getRounds();
    }

    /**
     * Хеширует секрет через MD5 со случайной солью.
     *
     * @param secret пароль в открытом виде
     * @return хеш и соль в Base64; nonce не используется
     */

    private ProtectedValue protectWithMd5(String secret) {
        byte[] salt = generateSalt(config.getMd5SaltLengthBytes());
        return new ProtectedValue(md5Hasher.hash(secret, salt), Base64.getEncoder().encodeToString(salt), null);
    }

    /**
     * Хеширует секрет через PBKDF2-HMAC-SHA256 со случайной солью.
     *
     * <p>Массив символов пароля затирается в {@code finally}, чтобы открытый
     * секрет не оставался в памяти дольше необходимого.</p>
     *
     * @param secret пароль в открытом виде
     * @return хеш и соль в Base64; nonce не используется
     */

    private ProtectedValue protectWithPbkdf2(String secret) {
        byte[] salt = generateSalt(config.getSaltLengthBytes());
        char[] characters = secret.toCharArray();
        try {
            String hash = entryPasswordHasher.hash(characters, salt);
            return new ProtectedValue(hash, Base64.getEncoder().encodeToString(salt), null);
        } finally {
            Arrays.fill(characters, '\0');
        }
    }

    /**
     * Шифрует секрет учебным шифром Фейстеля.
     *
     * <p>Ключ записи выводится из мастер-ключа и случайной соли, поэтому у каждой
     * записи свой ключ. После работы ключ затирается.</p>
     *
     * @param secret    пароль в открытом виде
     * @param masterKey ключ сессии
     * @return шифротекст и соль в Base64
     */

    private ProtectedValue protectWithFeistel(String secret, byte[] masterKey) {
        byte[] salt = generateSalt(config.getSaltLengthBytes());
        byte[] key = KeyDerivation.deriveKeyFromKey(masterKey, salt, FEISTEL_PURPOSE, 16);
        try {
            byte[] cipherText = feistel.encrypt(key, secret.getBytes(StandardCharsets.UTF_8));
            return new ProtectedValue(Base64.getEncoder().encodeToString(cipherText),
                    Base64.getEncoder().encodeToString(salt), null);
        } finally {
            Arrays.fill(key, (byte) 0);
        }
    }

    /**
     * Расшифровывает секрет, защищённый шифром Фейстеля.
     *
     * @param value     защищённое представление из базы данных
     * @param masterKey ключ сессии
     * @return открытый пароль
     * @throws CryptoException если шифротекст повреждён или ключ не подходит
     */

    private String revealFeistel(ProtectedValue value, byte[] masterKey) {
        byte[] salt = decodeSalt(value.salt());
        byte[] key = KeyDerivation.deriveKeyFromKey(masterKey, salt, FEISTEL_PURPOSE, 16);
        try {
            byte[] cipherText = Base64Encoder.decodeToBytes(value.data());
            return new String(feistel.decrypt(key, cipherText), StandardCharsets.UTF_8);
        } finally {
            Arrays.fill(key, (byte) 0);
        }
    }

    /**
     * Шифрует секрет через AES-256-GCM со случайным nonce.
     *
     * @param secret    пароль в открытом виде
     * @param masterKey ключ сессии
     * @param userId    идентификатор владельца для ассоциированных данных
     * @return шифротекст и nonce в Base64
     */

    private ProtectedValue protectWithAes(String secret, byte[] masterKey, long userId) {
        AesGcmCrypto.EncryptedPayload payload = aesGcm.encrypt(masterKey,
                secret.getBytes(StandardCharsets.UTF_8), associatedData(userId));
        return new ProtectedValue(Base64.getEncoder().encodeToString(payload.cipherText()),
                null, Base64.getEncoder().encodeToString(payload.nonce()));
    }

    /**
     * Расшифровывает секрет, защищённый AES-256-GCM.
     *
     * <p>Проверка тега аутентификации выполняется внутри {@link AesGcmCrypto}:
     * при изменении шифротекста или ассоциированных данных расшифрование
     * завершится исключением.</p>
     *
     * @param value     защищённое представление из базы данных
     * @param masterKey ключ сессии
     * @param userId    идентификатор владельца для ассоциированных данных
     * @return открытый пароль
     * @throws CryptoException если тег не совпал или данные повреждены
     */

    private String revealAes(ProtectedValue value, byte[] masterKey, long userId) {
        byte[] nonce = decodeNonce(value.nonce());
        byte[] cipherText = Base64Encoder.decodeToBytes(value.data());
        byte[] plain = aesGcm.decrypt(masterKey, nonce, cipherText, associatedData(userId));
        try {
            return new String(plain, StandardCharsets.UTF_8);
        } finally {
            Arrays.fill(plain, (byte) 0);
        }
    }

    /**
     * Строит ассоциированные данные AES-GCM, привязывающие шифротекст к владельцу.
     *
     * <p>Благодаря этой строке запись, скопированная в чужое хранилище, не
     * расшифруется: идентификатор пользователя входит в проверяемые данные.</p>
     *
     * @param userId идентификатор владельца записи
     * @return байты ассоциированных данных
     */

    private static byte[] associatedData(long userId) {
        return ("SecureVault|v1|AES_GCM|uid=" + userId).getBytes(StandardCharsets.UTF_8);
    }

    /**
     * Генерирует соль заданной длины криптостойким генератором.
     *
     * @param length длина соли в байтах
     * @return массив случайных байт
     */

    private byte[] generateSalt(int length) {
        byte[] salt = new byte[length];
        secureRandom.nextBytes(salt);
        return salt;
    }

    /**
     * Проверяет, что в сессии есть ключ шифрования.
     *
     * @param masterKey ключ сессии, возможно {@code null}
     * @return тот же ключ, если он пригоден
     * @throws CryptoException если ключа нет — требуется повторный вход
     */

    private static byte[] requireKey(byte[] masterKey) {
        if (masterKey == null || masterKey.length == 0) {
            throw new CryptoException("Сессия не содержит ключа шифрования: требуется повторный вход");
        }
        return masterKey;
    }

    /**
     * Декодирует соль записи из Base64.
     *
     * @param base64Salt соль в Base64
     * @return байты соли
     * @throws CryptoException если соль отсутствует или повреждена
     */

    private static byte[] decodeSalt(String base64Salt) {
        if (base64Salt == null || base64Salt.isBlank()) {
            throw new CryptoException("В записи отсутствует соль — данные повреждены");
        }
        return Base64Encoder.decodeToBytes(base64Salt);
    }

    /**
     * Декодирует nonce записи из Base64.
     *
     * @param base64Nonce nonce в Base64
     * @return байты nonce
     * @throws CryptoException если nonce отсутствует или повреждён
     */
    private static byte[] decodeNonce(String base64Nonce) {
        if (base64Nonce == null || base64Nonce.isBlank()) {
            throw new CryptoException("В записи отсутствует nonce — данные повреждены");
        }
        return Base64Encoder.decodeToBytes(base64Nonce);
    }
}
