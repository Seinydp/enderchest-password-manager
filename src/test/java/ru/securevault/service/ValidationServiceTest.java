package ru.securevault.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Properties;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import ru.securevault.config.AppConfig;
import ru.securevault.exception.ValidationException;
import ru.securevault.model.StorageMode;
import ru.securevault.model.VaultEntryDraft;

class ValidationServiceTest {

    private ValidationService validationService;

    @BeforeEach
    void setUp() {
        Properties properties = new Properties();
        properties.setProperty("security.password.min.length", "10");
        validationService = new ValidationService(AppConfig.fromProperties(properties));
    }

    @Test
    @DisplayName("Валидация: корректный логин принимается")
    void acceptsValidUsername() {
        assertDoesNotThrow(() -> validationService.validateUsername("alice_01"));
        assertDoesNotThrow(() -> validationService.validateUsername("Иван-Петров"));
    }

    @Test
    @DisplayName("Валидация: пустой и короткий логин отклоняются")
    void rejectsInvalidUsername() {
        assertViolation(() -> validationService.validateUsername(""), "Введите логин");
        assertViolation(() -> validationService.validateUsername("  "), "Введите логин");
        assertViolation(() -> validationService.validateUsername("ab"), "от 3");
        assertViolation(() -> validationService.validateUsername("a".repeat(33)), "до 32");
        assertViolation(() -> validationService.validateUsername("bad name"), "только буквы");
        assertViolation(() -> validationService.validateUsername("bad!name"), "только буквы");
    }

    @Test
    @DisplayName("Валидация: стойкий мастер-пароль принимается")
    void acceptsStrongPassword() {
        char[] password = "Str0ng!Password".toCharArray();
        assertDoesNotThrow(() -> validationService.validateMasterPassword(password, password));
        assertDoesNotThrow(() -> validationService.validateRegistration("alice", password, password));
    }

    @Test
    @DisplayName("Валидация: слишком короткий пароль отклоняется со всеми нарушениями сразу")
    void rejectsShortPassword() {
        char[] password = "Ab1!".toCharArray();
        ValidationException exception = assertThrows(ValidationException.class,
                () -> validationService.validateMasterPassword(password, password));
        assertTrue(exception.getViolations().stream().anyMatch(text -> text.contains("не менее 10")));
    }

    @Test
    @DisplayName("Валидация: отсутствие класса символов фиксируется отдельным сообщением")
    void rejectsPasswordWithoutRequiredClasses() {
        char[] noUpper = "lowercase1!".toCharArray();
        assertViolation(() -> validationService.validateMasterPassword(noUpper, noUpper), "заглавную букву");

        char[] noLower = "UPPERCASE1!".toCharArray();
        assertViolation(() -> validationService.validateMasterPassword(noLower, noLower), "строчную букву");

        char[] noDigit = "NoDigits!!".toCharArray();
        assertViolation(() -> validationService.validateMasterPassword(noDigit, noDigit), "цифру");

        char[] noSpecial = "NoSpecial123".toCharArray();
        assertViolation(() -> validationService.validateMasterPassword(noSpecial, noSpecial), "специальный символ");
    }

    @Test
    @DisplayName("Валидация: распространённый пароль запрещён")
    void rejectsCommonPassword() {
        char[] password = "Password123".toCharArray();
        assertViolation(() -> validationService.validateMasterPassword(password, password), "распространён");
    }

    @Test
    @DisplayName("Валидация: пароль, совпадающий с логином, запрещён")
    void rejectsPasswordEqualToUsername() {
        char[] password = "Alice!Pass1".toCharArray();
        assertViolation(() -> validationService.validateRegistration("Alice!Pass1", password, password),
                "совпадать с логином");
    }

    @Test
    @DisplayName("Валидация: несовпадение подтверждения пароля")
    void rejectsPasswordMismatch() {
        assertViolation(() -> validationService.validateMasterPassword(
                "Str0ng!Password".toCharArray(), "Str0ng!Passworx".toCharArray()), "не совпадают");
    }

    @Test
    @DisplayName("Валидация: корректная запись хранилища принимается")
    void acceptsValidEntry() {
        assertDoesNotThrow(() -> validationService.validateEntry(validDraft(), true));
    }

    @Test
    @DisplayName("Валидация: пустые поля записи отклоняются")
    void rejectsEmptyEntryFields() {
        VaultEntryDraft draft = new VaultEntryDraft("  ", "", "", null, null, StorageMode.AES_GCM);
        ValidationException exception = assertThrows(ValidationException.class,
                () -> validationService.validateEntry(draft, true));
        List<String> violations = exception.getViolations();
        assertTrue(violations.stream().anyMatch(text -> text.contains("название сервиса")));
        assertTrue(violations.stream().anyMatch(text -> text.contains("Укажите логин")));
        assertTrue(violations.stream().anyMatch(text -> text.contains("Введите пароль")));
    }

    @Test
    @DisplayName("Валидация: некорректный URL и длинный комментарий отклоняются")
    void rejectsInvalidUrlAndNotes() {
        VaultEntryDraft badUrl = new VaultEntryDraft("GitHub", "alice", "secret",
                "github.com", null, StorageMode.AES_GCM);
        assertViolation(() -> validationService.validateEntry(badUrl, true), "http://");

        VaultEntryDraft longNotes = new VaultEntryDraft("GitHub", "alice", "secret",
                null, "x".repeat(2001), StorageMode.AES_GCM);
        assertViolation(() -> validationService.validateEntry(longNotes, true), "Комментарий");
    }

    @Test
    @DisplayName("Валидация: пустой URL допустим, режим хранения обязателен на уровне модели")
    void acceptsEmptyUrlButRequiresMode() {
        VaultEntryDraft draft = new VaultEntryDraft("GitHub", "alice", "secret", "  ", "", StorageMode.AES_GCM);
        assertDoesNotThrow(() -> validationService.validateEntry(draft, true));

        assertThrows(NullPointerException.class,
                () -> new VaultEntryDraft("GitHub", "alice", "secret", null, null, null));
    }

    @Test
    @DisplayName("Валидация: при редактировании пароль можно не вводить")
    void allowsMissingPasswordOnEdit() {
        VaultEntryDraft draft = new VaultEntryDraft("GitHub", "alice", null, null, null, StorageMode.AES_GCM);
        assertDoesNotThrow(() -> validationService.validateEntry(draft, false));
    }

    @Test
    @DisplayName("Валидация: оценка стойкости пароля")
    void evaluatesPasswordStrength() {
        assertEquals(0, validationService.evaluateStrength(""));
        assertEquals(0, validationService.evaluateStrength(null));
        assertEquals(0, validationService.evaluateStrength("short"));
        assertEquals(1, validationService.evaluateStrength("Short"));
        assertEquals(4, validationService.evaluateStrength("Str0ng!Password"));
    }

    @Test
    @DisplayName("Валидация: описание политики пароля не пустое")
    void describesPolicy() {
        assertTrue(validationService.describePasswordPolicy().contains("10"));
    }

    private static VaultEntryDraft validDraft() {
        return new VaultEntryDraft("GitHub", "alice", "s3cret", "https://github.com", "рабочий аккаунт",
                StorageMode.AES_GCM);
    }

    private static void assertViolation(Executable executable, String expectedFragment) {
        ValidationException exception = assertThrows(ValidationException.class, executable);
        assertTrue(exception.getViolations().stream().anyMatch(text -> text.contains(expectedFragment)),
                () -> "ожидалось сообщение, содержащее «" + expectedFragment + "», получено: "
                        + exception.getViolations());
    }
}
