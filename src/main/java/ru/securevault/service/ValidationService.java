package ru.securevault.service;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

import ru.securevault.config.AppConfig;
import ru.securevault.exception.ValidationException;
import ru.securevault.model.VaultEntryDraft;

/**
 * Проверка пользовательского ввода.
 *
 * <p>Сервис собирает все нарушения сразу и выбрасывает одно исключение со
 * списком сообщений — интерфейс показывает их пользователю одним блоком.
 * Правила вынесены из контроллеров, поэтому одинаково применяются и в
 * графическом интерфейсе, и в тестах.</p>
 */
public final class ValidationService {

    private static final Pattern USERNAME_PATTERN = Pattern.compile("^[\\p{L}\\p{N}._-]+$");
    private static final Pattern URL_PATTERN = Pattern.compile("^https?://\\S+$", Pattern.CASE_INSENSITIVE);
    private static final Pattern SPECIAL_CHARACTER = Pattern.compile("[^\\p{L}\\p{N}]");

    /** Наиболее распространённые слабые пароли, которые запрещены к использованию. */
    private static final Set<String> WEAK_PASSWORDS = Set.of(
            "password", "password1", "password123", "qwerty", "qwerty123",
            "1234567890", "12345678", "admin", "admin123", "letmein", "masterpassword");

    private static final int MAX_SERVICE_NAME_LENGTH = 120;
    private static final int MAX_LOGIN_LENGTH = 200;
    private static final int MAX_PASSWORD_LENGTH = 512;
    private static final int MAX_URL_LENGTH = 500;
    private static final int MAX_NOTES_LENGTH = 2000;

    private final AppConfig config;

    /**
     * @param config настройки с минимальной длиной логина и мастер-пароля
     */
    public ValidationService(AppConfig config) {
        this.config = Objects.requireNonNull(config, "config не должен быть null");
    }

    /**
     * Проверяет логин при регистрации.
     *
     * @param username логин
     * @throws ValidationException если логин не соответствует правилам
     */
    public void validateUsername(String username) {
        throwIfAny(usernameViolations(username));
    }

    /**
     * Проверяет данные регистрации: логин, мастер-пароль и его подтверждение.
     *
     * @param username     логин
     * @param password     мастер-пароль
     * @param confirmation подтверждение мастер-пароля
     * @throws ValidationException если есть нарушения
     */
    public void validateRegistration(String username, char[] password, char[] confirmation) {
        List<String> violations = new ArrayList<>(usernameViolations(username));
        violations.addAll(masterPasswordViolations(password, confirmation, username));
        throwIfAny(violations);
    }

    /**
     * Проверяет мастер-пароль и его подтверждение.
     *
     * @param password     мастер-пароль
     * @param confirmation подтверждение
     * @throws ValidationException если пароль слишком простой или не совпадает
     */
    public void validateMasterPassword(char[] password, char[] confirmation) {
        throwIfAny(masterPasswordViolations(password, confirmation, null));
    }

    /**
     * Проверяет данные записи хранилища.
     *
     * <p>Каждое поле проверяется отдельным методом, который только добавляет
     * сообщения в общий список: так правила остаются короткими и не дублируются
     * между созданием и редактированием записи.</p>
     *
     * @param draft            данные формы
     * @param passwordRequired {@code true}, если пароль обязателен (создание записи)
     * @throws ValidationException если есть нарушения
     */
    public void validateEntry(VaultEntryDraft draft, boolean passwordRequired) {
        Objects.requireNonNull(draft, "draft не должен быть null");
        List<String> violations = new ArrayList<>();
        collectServiceNameViolations(draft, violations);
        collectLoginViolations(draft, violations);
        collectPasswordViolations(draft, passwordRequired, violations);
        collectUrlViolations(draft, violations);
        collectNotesViolations(draft, violations);
        throwIfAny(violations);
    }

    /**
     * Проверяет название сервиса: обязательность и максимальную длину.
     *
     * @param draft      данные формы
     * @param violations список, куда добавляются сообщения
     */
    private static void collectServiceNameViolations(VaultEntryDraft draft, List<String> violations) {
        String serviceName = trimToEmpty(draft.serviceName());
        if (serviceName.isEmpty()) {
            violations.add("Укажите название сервиса.");
        } else if (serviceName.length() > MAX_SERVICE_NAME_LENGTH) {
            violations.add("Название сервиса не должно превышать " + MAX_SERVICE_NAME_LENGTH + " символов.");
        }
    }

    /**
     * Проверяет логин на сервисе: обязательность и максимальную длину.
     *
     * @param draft      данные формы
     * @param violations список, куда добавляются сообщения
     */
    private static void collectLoginViolations(VaultEntryDraft draft, List<String> violations) {
        String login = trimToEmpty(draft.login());
        if (login.isEmpty()) {
            violations.add("Укажите логин.");
        } else if (login.length() > MAX_LOGIN_LENGTH) {
            violations.add("Логин не должен превышать " + MAX_LOGIN_LENGTH + " символов.");
        }
    }

    /**
     * Проверяет длину пароля и его обязательность.
     *
     * @param draft            данные формы
     * @param passwordRequired {@code true}, если пароль обязателен
     * @param violations       список, куда добавляются сообщения
     */
    private static void collectPasswordViolations(VaultEntryDraft draft,
                                                  boolean passwordRequired,
                                                  List<String> violations) {
        if (draft.hasPassword() && draft.password().length() > MAX_PASSWORD_LENGTH) {
            violations.add("Пароль не должен превышать " + MAX_PASSWORD_LENGTH + " символов.");
        } else if (passwordRequired && !draft.hasPassword()) {
            violations.add("Введите пароль.");
        }
    }

    /**
     * Проверяет адрес сайта: схему, отсутствие пробелов и длину.
     *
     * @param draft      данные формы
     * @param violations список, куда добавляются сообщения
     */
    private static void collectUrlViolations(VaultEntryDraft draft, List<String> violations) {
        String url = trimToEmpty(draft.websiteUrl());
        if (!url.isEmpty() && (url.length() > MAX_URL_LENGTH || !URL_PATTERN.matcher(url).matches())) {
            violations.add("Адрес сайта должен начинаться с http:// или https:// и не содержать пробелов.");
        }
    }

    /**
     * Проверяет длину комментария.
     *
     * @param draft      данные формы
     * @param violations список, куда добавляются сообщения
     */
    private static void collectNotesViolations(VaultEntryDraft draft, List<String> violations) {
        if (draft.notes() != null && draft.notes().length() > MAX_NOTES_LENGTH) {
            violations.add("Комментарий не должен превышать " + MAX_NOTES_LENGTH + " символов.");
        }
    }

    /**
     * Оценивает стойкость пароля по шкале от 0 до 4 (для индикатора в интерфейсе).
     *
     * @param password пароль
     * @return 0 — пустой, 1 — слабый, 4 — стойкий
     */
    public int evaluateStrength(String password) {
        if (password == null || password.isEmpty()) {
            return 0;
        }
        int score = 0;
        if (password.length() >= config.getMinMasterPasswordLength()) {
            score++;
        }
        if (password.chars().anyMatch(Character::isUpperCase)
                && password.chars().anyMatch(Character::isLowerCase)) {
            score++;
        }
        if (password.chars().anyMatch(Character::isDigit)) {
            score++;
        }
        if (SPECIAL_CHARACTER.matcher(password).find()) {
            score++;
        }
        return Math.min(score, 4);
    }

    /**
     * Проверяет логин при регистрации и возвращает список нарушений.
     *
     * @param username логин из формы
     * @return список сообщений; пустой, если логин корректен
     */
    private List<String> usernameViolations(String username) {
        List<String> violations = new ArrayList<>();
        String value = trimToEmpty(username);
        if (value.isEmpty()) {
            violations.add("Введите логин.");
            return violations;
        }
        if (value.length() < config.getMinUsernameLength() || value.length() > config.getMaxUsernameLength()) {
            violations.add("Логин должен содержать от " + config.getMinUsernameLength()
                    + " до " + config.getMaxUsernameLength() + " символов.");
        }
        if (!USERNAME_PATTERN.matcher(value).matches()) {
            violations.add("Логин может содержать только буквы, цифры, точку, дефис и подчёркивание.");
        }
        return violations;
    }

    /**
     * Собирает нарушения политики мастер-пароля.
     *
     * <p>Метод только вызывает проверки отдельных правил (длина, набор классов
     * символов, распространённость, совпадение с логином, подтверждение), чтобы
     * каждое правило можно было прочитать отдельно.</p>
     *
     * @param password     мастер-пароль
     * @param confirmation подтверждение пароля (может быть {@code null})
     * @param username     логин для проверки совпадения (может быть {@code null})
     * @return список сообщений; пустой, если пароль удовлетворяет политике
     */
    private List<String> masterPasswordViolations(char[] password, char[] confirmation, String username) {
        List<String> violations = new ArrayList<>();
        if (password == null || password.length == 0) {
            violations.add("Введите мастер-пароль.");
            return violations;
        }
        collectLengthViolations(password, violations);
        collectCharacterClassViolations(password, violations);
        collectWeaknessViolations(password, username, violations);
        if (confirmation != null && !java.util.Arrays.equals(password, confirmation)) {
            violations.add("Пароли не совпадают.");
        }
        return violations;
    }

    /**
     * Проверяет минимальную длину мастер-пароля.
     *
     * @param password   мастер-пароль
     * @param violations список, куда добавляется сообщение
     */
    private void collectLengthViolations(char[] password, List<String> violations) {
        if (password.length < config.getMinMasterPasswordLength()) {
            violations.add("Мастер-пароль должен содержать не менее "
                    + config.getMinMasterPasswordLength() + " символов.");
        }
    }

    /**
     * Проверяет, что в пароле есть буквы обоих регистров, цифра и спецсимвол.
     *
     * @param password   мастер-пароль
     * @param violations список, куда добавляются сообщения
     */
    private static void collectCharacterClassViolations(char[] password, List<String> violations) {
        boolean hasUpper = false;
        boolean hasLower = false;
        boolean hasDigit = false;
        boolean hasSpecial = false;
        for (char character : password) {
            if (Character.isUpperCase(character)) {
                hasUpper = true;
            } else if (Character.isLowerCase(character)) {
                hasLower = true;
            } else if (Character.isDigit(character)) {
                hasDigit = true;
            } else {
                hasSpecial = true;
            }
        }
        if (!hasUpper) {
            violations.add("Добавьте в мастер-пароль заглавную букву.");
        }
        if (!hasLower) {
            violations.add("Добавьте в мастер-пароль строчную букву.");
        }
        if (!hasDigit) {
            violations.add("Добавьте в мастер-пароль цифру.");
        }
        if (!hasSpecial) {
            violations.add("Добавьте в мастер-пароль специальный символ.");
        }
    }

    /**
     * Проверяет, не является ли пароль распространённым или равным логину.
     *
     * @param password   мастер-пароль
     * @param username   логин (может быть {@code null})
     * @param violations список, куда добавляются сообщения
     */
    private static void collectWeaknessViolations(char[] password, String username, List<String> violations) {
        if (isWeakPassword(password)) {
            violations.add("Этот пароль слишком распространён — выберите другой.");
        }
        if (username != null && equalsIgnoreCase(password, username.trim())) {
            violations.add("Мастер-пароль не должен совпадать с логином.");
        }
    }

    /**
     * Проверяет, входит ли пароль в список распространённых.
     *
     * @param password мастер-пароль
     * @return {@code true}, если пароль слишком простой
     */
    private static boolean isWeakPassword(char[] password) {
        return WEAK_PASSWORDS.stream().anyMatch(weak -> equalsIgnoreCase(password, weak));
    }

    /**
     * Сравнивает массив символов со строкой без учёта регистра.
     *
     * <p>Массив символов используется для паролей, чтобы значение не превращалось
     * в неизменяемую строку и могло быть затерто после проверки.</p>
     *
     * @param value    массив символов пароля
     * @param expected строка для сравнения
     * @return {@code true}, если значения совпадают без учёта регистра
     */
    private static boolean equalsIgnoreCase(char[] value, String expected) {
        if (value.length != expected.length()) {
            return false;
        }
        for (int index = 0; index < value.length; index++) {
            if (Character.toLowerCase(value[index]) != Character.toLowerCase(expected.charAt(index))) {
                return false;
            }
        }
        return true;
    }

    /**
     * Обрезает пробелы и приводит строку к форме NFC.
     *
     * <p>Нормализация нужна, чтобы визуально одинаковые логины, набранные разными
     * способами (например, с диакритикой), считались одним и тем же значением.</p>
     *
     * @param value исходная строка, возможно {@code null}
     * @return очищенная строка; никогда не {@code null}
     */
    private static String trimToEmpty(String value) {
        return value == null ? "" : Normalizer.normalize(value, Normalizer.Form.NFC).trim();
    }

    /**
     * Выбрасывает исключение, если список нарушений не пуст.
     *
     * @param violations собранные сообщения
     * @throws ValidationException если есть хотя бы одно нарушение
     */
    private static void throwIfAny(List<String> violations) {
        if (!violations.isEmpty()) {
            throw new ValidationException(violations);
        }
    }

    /**
     * Приводит введённый логин к канонической форме: обрезка пробелов и NFC-нормализация.
     *
     * @param username исходное значение
     * @return нормализованный логин
     */
    public static String normalizeUsername(String username) {
        return trimToEmpty(username);
    }

    /**
     * Приводит адрес сайта к виду для хранения: пустая строка превращается в {@code null}.
     *
     * @param url исходное значение
     * @return очищенный адрес или {@code null}
     */
    public static String normalizeUrl(String url) {
        String value = trimToEmpty(url);
        return value.isEmpty() ? null : value;
    }

    /**
     * Приводит комментарий к виду для хранения.
     *
     * @param notes исходное значение
     * @return очищенный комментарий или {@code null}
     */
    public static String normalizeNotes(String notes) {
        String value = trimToEmpty(notes);
        return value.isEmpty() ? null : value;
    }

    /**
     * @return локализованное название правила минимальной длины
     */
    public String describePasswordPolicy() {
        return "Не короче " + config.getMinMasterPasswordLength()
                + " символов, заглавные и строчные буквы, цифра и специальный символ.";
    }

    /**
     * @return нижний регистр строки для поиска (защита от турецкого «I»)
     */
    public static String forSearch(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
    }
}
