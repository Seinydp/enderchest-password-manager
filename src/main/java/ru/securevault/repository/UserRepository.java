package ru.securevault.repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import ru.securevault.database.DatabaseManager;
import ru.securevault.exception.DataAccessException;
import ru.securevault.exception.DuplicateUsernameException;
import ru.securevault.model.User;

/**
 * Доступ к таблице {@code users}.
 *
 * <p>Все запросы используют {@link PreparedStatement}. Логин сравнивается без
 * учёта регистра — колонка объявлена как {@code COLLATE NOCASE}, поэтому
 * уникальность и поиск согласованы.</p>
 */
public final class UserRepository {

    private static final Logger LOG = LogManager.getLogger(UserRepository.class);

    private static final String SELECT_COLUMNS =
            "SELECT id, username, password_hash, password_salt, created_at FROM users";

    private final DatabaseManager databaseManager;

    /**
     * @param databaseManager менеджер подключений к базе данных
     */
    public UserRepository(DatabaseManager databaseManager) {
        this.databaseManager = Objects.requireNonNull(databaseManager, "databaseManager не должен быть null");
    }

    /**
     * Ищет пользователя по логину без учёта регистра.
     *
     * @param username логин
     * @return пользователь либо пустой {@link Optional}
     */
    public Optional<User> findByUsername(String username) {
        String sql = SELECT_COLUMNS + " WHERE username = ?";
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, username);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? Optional.of(map(resultSet)) : Optional.empty();
            }
        } catch (SQLException exception) {
            LOG.error("Ошибка поиска пользователя по логину", exception);
            throw new DataAccessException("Не удалось найти пользователя", exception);
        }
    }

    /**
     * Ищет пользователя по идентификатору.
     *
     * @param userId идентификатор
     * @return пользователь либо пустой {@link Optional}
     */
    public Optional<User> findById(long userId) {
        String sql = SELECT_COLUMNS + " WHERE id = ?";
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, userId);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? Optional.of(map(resultSet)) : Optional.empty();
            }
        } catch (SQLException exception) {
            LOG.error("Ошибка поиска пользователя по идентификатору {}", userId, exception);
            throw new DataAccessException("Не удалось найти пользователя", exception);
        }
    }

    /**
     * @param username логин
     * @return {@code true}, если логин уже занят
     */
    public boolean existsByUsername(String username) {
        String sql = "SELECT 1 FROM users WHERE username = ? LIMIT 1";
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, username);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next();
            }
        } catch (SQLException exception) {
            LOG.error("Ошибка проверки уникальности логина", exception);
            throw new DataAccessException("Не удалось проверить логин", exception);
        }
    }

    /**
     * Создаёт учётную запись.
     *
     * @param username     логин
     * @param passwordHash PBKDF2-хеш мастер-пароля в Base64
     * @param passwordSalt соль в Base64
     * @return сохранённый пользователь с присвоенным идентификатором
     * @throws DuplicateUsernameException если логин уже существует
     */
    public User save(String username, String passwordHash, String passwordSalt) {
        String sql = "INSERT INTO users (username, password_hash, password_salt, created_at) "
                + "VALUES (?, ?, ?, ?)";
        Instant createdAt = Instant.now();
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, username);
            statement.setString(2, passwordHash);
            statement.setString(3, passwordSalt);
            statement.setString(4, createdAt.toString());
            statement.executeUpdate();
            long id = readGeneratedId(statement);
            LOG.info("Зарегистрирован пользователь id={}", id);
            return new User(id, username, passwordHash, passwordSalt, createdAt);
        } catch (SQLException exception) {
            if (isUniqueViolation(exception)) {
                throw new DuplicateUsernameException(username);
            }
            LOG.error("Ошибка создания пользователя", exception);
            throw new DataAccessException("Не удалось создать учётную запись", exception);
        }
    }

    /**
     * Обновляет хеш и соль мастер-пароля в отдельной транзакции.
     *
     * @param userId       идентификатор пользователя
     * @param passwordHash новый хеш
     * @param passwordSalt новая соль
     */
    public void updateCredentials(long userId, String passwordHash, String passwordSalt) {
        databaseManager.inTransaction(connection ->
                updateCredentials(connection, userId, passwordHash, passwordSalt));
    }

    /**
     * Обновляет хеш и соль мастер-пароля в переданном соединении.
     *
     * <p>Метод нужен для смены мастер-пароля, когда обновление учётной записи и
     * перешифрование всех записей должны выполняться атомарно.</p>
     *
     * @param connection   соединение с открытой транзакцией
     * @param userId       идентификатор пользователя
     * @param passwordHash новый хеш
     * @param passwordSalt новая соль
     * @return число обновлённых строк
     * @throws SQLException при ошибке SQL
     */
    public int updateCredentials(Connection connection, long userId, String passwordHash, String passwordSalt)
            throws SQLException {
        String sql = "UPDATE users SET password_hash = ?, password_salt = ? WHERE id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, passwordHash);
            statement.setString(2, passwordSalt);
            statement.setLong(3, userId);
            return statement.executeUpdate();
        }
    }

    /**
     * Читает идентификатор, присвоенный базой данных новой записи.
     *
     * @param statement выполненная инструкция INSERT с {@code RETURN_GENERATED_KEYS}
     * @return идентификатор пользователя
     * @throws SQLException              если ключи прочитать не удалось
     * @throws DataAccessException       если драйвер не вернул идентификатор
     */

    private static long readGeneratedId(PreparedStatement statement) throws SQLException {
        try (ResultSet keys = statement.getGeneratedKeys()) {
            if (keys.next()) {
                return keys.getLong(1);
            }
        }
        throw new DataAccessException("База данных не вернула идентификатор пользователя");
    }

    /**
     * Определяет, вызвана ли ошибка нарушением уникальности логина.
     *
     * <p>SQLite не имеет отдельного кода ошибки для этого случая, поэтому
     * проверяется текст сообщения драйвера.</p>
     *
     * @param exception исключение драйвера
     * @return {@code true}, если сработало ограничение {@code UNIQUE}
     */

    private static boolean isUniqueViolation(SQLException exception) {
        String message = exception.getMessage();
        return message != null && message.contains("UNIQUE constraint failed");
    }

    /**
     * Преобразует текущую строку результата в модель пользователя.
     *
     * @param resultSet курсор на строке таблицы {@code users}
     * @return заполненный объект пользователя
     * @throws SQLException если колонки прочитать не удалось
     */
    private static User map(ResultSet resultSet) throws SQLException {
        return new User(
                resultSet.getLong("id"),
                resultSet.getString("username"),
                resultSet.getString("password_hash"),
                resultSet.getString("password_salt"),
                Instant.parse(resultSet.getString("created_at"))
        );
    }
}
