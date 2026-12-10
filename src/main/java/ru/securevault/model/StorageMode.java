package ru.securevault.model;

import java.util.Arrays;

/**
 * Режим хранения секрета в хранилище.
 *
 * <p>Перечисление является единственным источником истины о свойствах алгоритма:
 * обратимости, рекомендациях и пользовательском описании. Слой представления
 * строит по нему списки выбора и подсказки, а слой бизнес-логики — выбирает
 * нужную криптографическую стратегию.</p>
 */
public enum StorageMode {

    /** Пароль хранится как есть — без какой-либо защиты. */
    PLAIN("PLAIN", "Открытый текст", "Открытый текст", true, false,
            "Пароль хранится в базе данных в открытом виде. Режим не защищает данные "
                    + "и предназначен только для демонстрации."),

    /** Обратимое кодирование Base64 (не шифрование). */
    BASE64("BASE64", "Base64 (кодирование)", "Base64", true, false,
            "Base64 — это кодирование, а не шифрование: любой, у кого есть доступ к базе, "
                    + "восстановит пароль одной командой."),

    /** Необратимое хеширование MD5 со случайной солью. */
    MD5("MD5", "MD5 + соль (необратимый хеш)", "MD5 + соль", false, false,
            "MD5 — устаревший необратимый хеш. Исходный пароль восстановить невозможно; "
                    + "можно только проверить введённый вариант. Не используется для мастер-пароля."),

    /** Учебный блочный шифр Фейстеля. */
    FEISTEL("FEISTEL", "Шифр Фейстеля (учебный)", "Фейстель", true, false,
            "Учебная сеть Фейстеля (64-битный блок, 16 раундов, режим CBC). "
                    + "Показывает принцип построения блочных шифров, но не является промышленным стандартом."),

    /** Необратимое хеширование PBKDF2-HMAC-SHA256 со случайной солью. */
    PBKDF2("PBKDF2", "PBKDF2 + соль (необратимый хеш)", "PBKDF2 + соль", false, false,
            "PBKDF2-HMAC-SHA256 со случайной солью и большим числом итераций. "
                    + "Восстановление невозможно, доступна только проверка пароля."),

    /** Основной рекомендуемый режим: AES-256-GCM с аутентификацией. */
    AES_GCM("AES_GCM", "AES-256-GCM (рекомендуется)", "AES-256-GCM", true, true,
            "Основной рекомендуемый режим: AES-256-GCM со случайным nonce и проверкой "
                    + "подлинности данных. Изменение шифротекста обнаруживается при расшифровании.");

    private final String code;
    private final String displayName;
    private final String shortName;
    private final boolean reversible;
    private final boolean recommended;
    private final String description;

    /**
     * Создаёт элемент перечисления с полным набором свойств режима.
     *
     * @param code         код режима для базы данных
     * @param displayName  полное название для интерфейса
     * @param shortName    короткое название для ячейки и фильтра
     * @param reversible   можно ли восстановить исходный пароль
     * @param recommended  является ли режим рекомендуемым
     * @param description  пояснение к режиму
     */
    StorageMode(String code, String displayName, String shortName,
                boolean reversible, boolean recommended, String description) {
        this.code = code;
        this.displayName = displayName;
        this.shortName = shortName;
        this.reversible = reversible;
        this.recommended = recommended;
        this.description = description;
    }

    /**
     * Возвращает режим по коду, который хранится в базе данных.
     *
     * @param code код режима (например, {@code AES_GCM})
     * @return соответствующий режим
     * @throws IllegalArgumentException если код неизвестен
     */
    public static StorageMode fromCode(String code) {
        return Arrays.stream(values())
                .filter(mode -> mode.code.equalsIgnoreCase(code == null ? "" : code.trim()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Неизвестный режим хранения: " + code));
    }

    /**
     * @return код режима для хранения в базе данных
     */
    public String getCode() {
        return code;
    }

    /**
     * @return название режима для отображения в интерфейсе
     */
    public String getDisplayName() {
        return displayName;
    }

    /**
     * @return короткое название режима для таблицы и списка фильтра
     */
    public String getShortName() {
        return shortName;
    }

    /**
     * @return {@code true}, если исходный пароль можно восстановить
     */
    public boolean isReversible() {
        return reversible;
    }

    /**
     * @return {@code true} для рекомендуемого режима хранения
     */
    public boolean isRecommended() {
        return recommended;
    }

    /**
     * @return пояснение к режиму для интерфейса и документации
     */
    public String getDescription() {
        return description;
    }

    /**
     * @return название режима — используется JavaFX ComboBox для отображения
     */
    @Override
    public String toString() {
        return displayName;
    }
}
