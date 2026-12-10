package ru.securevault.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import ru.securevault.exception.AuthenticationException;
import ru.securevault.exception.DuplicateUsernameException;
import ru.securevault.exception.ValidationException;
import ru.securevault.model.StorageMode;
import ru.securevault.model.User;
import ru.securevault.model.VaultEntryDraft;
import ru.securevault.support.TestEnvironment;

class AuthServiceTest {

    private TestEnvironment environment;

    @BeforeEach
    void setUp(@TempDir Path tempDir) {
        environment = TestEnvironment.create(tempDir);
    }

    @Test
    @DisplayName("Регистрация: мастер-пароль не сохраняется в открытом виде")
    void registrationStoresOnlyHashAndSalt() {
        Session session = environment.register("alice");
        User user = environment.getUserRepository().findById(session.getUserId()).orElseThrow();

        assertEquals("alice", user.username());
        assertNotEquals("Test!Master1", user.passwordHash());
        assertFalse(user.passwordHash().contains("Test!Master1"));
        assertTrue(user.passwordSalt().length() > 10);
        assertTrue(session.isActive());
        assertEquals(32, session.getMasterKey().length);
    }

    @Test
    @DisplayName("Регистрация: повторный логин отклоняется, в том числе в другом регистре")
    void duplicateUsernameIsRejected() {
        environment.register("alice");
        assertThrows(DuplicateUsernameException.class,
                () -> environment.getAuthService().register("alice",
                        TestEnvironment.MASTER_PASSWORD, TestEnvironment.MASTER_PASSWORD));
        assertThrows(DuplicateUsernameException.class,
                () -> environment.getAuthService().register("ALICE",
                        TestEnvironment.MASTER_PASSWORD, TestEnvironment.MASTER_PASSWORD));
        assertEquals(1, countUsers());
    }

    @Test
    @DisplayName("Регистрация: слабый мастер-пароль отклоняется")
    void weakPasswordIsRejected() {
        char[] weak = "password".toCharArray();
        assertThrows(ValidationException.class,
                () -> environment.getAuthService().register("bob", weak, weak));
        assertEquals(0, countUsers());
    }

    @Test
    @DisplayName("Авторизация: верный пароль открывает сессию")
    void loginWithCorrectPasswordSucceeds() {
        environment.register("alice");
        Session session = environment.getAuthService().login("alice", "Test!Master1".toCharArray());
        assertTrue(session.isActive());
        assertEquals("alice", session.getUser().username());
    }

    @Test
    @DisplayName("Авторизация: логин без учёта регистра")
    void loginIgnoresUsernameCase() {
        environment.register("Alice");
        Session session = environment.getAuthService().login("alice", "Test!Master1".toCharArray());
        assertEquals("Alice", session.getUser().username());
    }

    @Test
    @DisplayName("Авторизация: неверный пароль отклоняется")
    void loginWithWrongPasswordFails() {
        environment.register("alice");
        assertThrows(AuthenticationException.class,
                () -> environment.getAuthService().login("alice", "Wrong!Master1".toCharArray()));
    }

    @Test
    @DisplayName("Авторизация: неизвестный логин и пустые данные отклоняются")
    void loginWithUnknownUserFails() {
        assertThrows(AuthenticationException.class,
                () -> environment.getAuthService().login("ghost", "Test!Master1".toCharArray()));
        assertThrows(AuthenticationException.class,
                () -> environment.getAuthService().login("", "Test!Master1".toCharArray()));
        assertThrows(AuthenticationException.class,
                () -> environment.getAuthService().login("ghost", new char[0]));
    }

    @Test
    @DisplayName("Выход: сессия закрывается, ключ больше не выдаётся")
    void logoutClosesSession() {
        Session session = environment.register("alice");
        environment.getAuthService().logout(session);
        assertFalse(session.isActive());
        assertThrows(AuthenticationException.class, session::getMasterKey);
    }

    @Test
    @DisplayName("Смена пароля: старый пароль перестаёт работать, новый работает")
    void changeMasterPasswordReplacesCredentials() {
        environment.register("alice");
        Session session = environment.getAuthService().login("alice", "Test!Master1".toCharArray());
        String oldHash = environment.getUserRepository().findById(session.getUserId())
                .orElseThrow().passwordHash();

        environment.getAuthService().changeMasterPassword(session,
                "Test!Master1".toCharArray(), "New!Master2".toCharArray(), "New!Master2".toCharArray());

        assertFalse(session.isActive());
        assertThrows(AuthenticationException.class,
                () -> environment.getAuthService().login("alice", "Test!Master1".toCharArray()));
        Session newSession = environment.getAuthService().login("alice", "New!Master2".toCharArray());
        assertTrue(newSession.isActive());
        assertNotEquals(oldHash, environment.getUserRepository().findById(newSession.getUserId())
                .orElseThrow().passwordHash());
    }

    @Test
    @DisplayName("Смена пароля: зашифрованные записи восстанавливаются новым ключом")
    void changeMasterPasswordKeepsEncryptedEntries() {
        Session session = environment.register("alice");
        VaultService vault = environment.vaultService(session);
        vault.create(new VaultEntryDraft("GitHub", "alice", "S3cret!Value", "https://github.com",
                null, StorageMode.AES_GCM));
        vault.create(new VaultEntryDraft("Mail", "alice", "S3cret!Value", null, null, StorageMode.FEISTEL));

        environment.getAuthService().changeMasterPassword(session,
                "Test!Master1".toCharArray(), "New!Master2".toCharArray(), "New!Master2".toCharArray());

        Session newSession = environment.getAuthService().login("alice", "New!Master2".toCharArray());
        VaultService reopened = environment.vaultService(newSession);
        assertEquals(2, reopened.findAll().size());
        assertTrue(reopened.findAll().stream()
                .allMatch(entry -> reopened.revealPassword(entry.getId()).orElse("").equals("S3cret!Value")));
    }

    @Test
    @DisplayName("Смена пароля: неверный текущий пароль не меняет данные")
    void changeMasterPasswordRejectsWrongCurrentPassword() {
        environment.register("alice");
        Session session = environment.getAuthService().login("alice", "Test!Master1".toCharArray());
        assertThrows(AuthenticationException.class, () -> environment.getAuthService().changeMasterPassword(
                session, "Wrong!Pass1".toCharArray(), "New!Master2".toCharArray(), "New!Master2".toCharArray()));
        assertTrue(session.isActive());
        Session stillValid = environment.getAuthService().login("alice", "Test!Master1".toCharArray());
        assertTrue(stillValid.isActive());
    }

    @Test
    @DisplayName("Смена пароля: слабый новый пароль отклоняется")
    void changeMasterPasswordValidatesNewPassword() {
        environment.register("alice");
        Session session = environment.getAuthService().login("alice", "Test!Master1".toCharArray());
        assertThrows(ValidationException.class, () -> environment.getAuthService().changeMasterPassword(
                session, "Test!Master1".toCharArray(), "weak".toCharArray(), "weak".toCharArray()));
        assertThrows(ValidationException.class, () -> environment.getAuthService().changeMasterPassword(
                session, "Test!Master1".toCharArray(),
                "Test!Master1".toCharArray(), "Test!Master1".toCharArray()));
    }

    @Test
    @DisplayName("Смена пароля: закрытая сессия не позволяет операцию")
    void changeMasterPasswordRequiresActiveSession() {
        Session session = environment.register("alice");
        session.close();
        assertThrows(AuthenticationException.class, () -> environment.getAuthService().changeMasterPassword(
                session, "Test!Master1".toCharArray(), "New!Master2".toCharArray(), "New!Master2".toCharArray()));
    }

    private long countUsers() {
        try (var connection = environment.getDatabaseManager().getConnection();
             var statement = connection.createStatement();
             var resultSet = statement.executeQuery("SELECT COUNT(*) FROM users")) {
            return resultSet.next() ? resultSet.getLong(1) : 0;
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    @Test
    @DisplayName("Авторизация: соль пользователя уникальна")
    void saltsAreUniquePerUser() {
        environment.register("alice");
        environment.register("bob");
        Optional<User> alice = environment.getUserRepository().findByUsername("alice");
        Optional<User> bob = environment.getUserRepository().findByUsername("bob");
        assertTrue(alice.isPresent() && bob.isPresent());
        assertNotEquals(alice.orElseThrow().passwordSalt(), bob.orElseThrow().passwordSalt());
        assertNotEquals(alice.orElseThrow().passwordHash(), bob.orElseThrow().passwordHash());
    }
}
