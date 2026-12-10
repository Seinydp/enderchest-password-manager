package ru.securevault.repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import ru.securevault.database.DatabaseManager;
import ru.securevault.exception.DataAccessException;
import ru.securevault.model.StorageMode;
import ru.securevault.model.VaultEntry;

/**
 * Доступ к таблице {@code vault_entries}.
 *
 * <p>Каждый метод чтения и изменения обязательно ограничивает выборку
 * идентификатором владельца ({@code user_id = ?}). Это второй, независимый от
 * сервисного слоя, рубеж изоляции данных пользователей.</p>
 */
public final class VaultRepository {

    private static final Logger LOG = LogManager.getLogger(VaultRepository.class);

    private static final String SELECT_COLUMNS = "SELECT id, user_id, service_name, login, password_data, "
            + "website_url, notes, storage_mode, salt, nonce, created_at, updated_at FROM vault_entries";

    private final DatabaseManager databaseManager;

    /**
     * @param databaseManager менеджер подключений к базе данных
     */
    public VaultRepository(DatabaseManager databaseManager) {
        this.databaseManager = Objects.requireNonNull(databaseManager, "databaseManager не должен быть null");
    }

    /**
     * Сохраняет новую запись.
     *
     * @param entry запись с {@code id = 0}
     * @return сохранённая запись с присвоенным идентификатором
     */
    public VaultEntry save(VaultEntry entry) {
        String sql = "INSERT INTO vault_entries (user_id, service_name, login, password_data, website_url, "
                + "notes, storage_mode, salt, nonce, created_at, updated_at) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bind(statement, entry);
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (keys.next()) {
                    long id = keys.getLong(1);
                    LOG.info("Добавлена запись id={} пользователя id={} (режим {})",
                            id, entry.getUserId(), entry.getStorageMode().getCode());
                    return entry.withId(id);
                }
            }
            throw new DataAccessException("База данных не вернула идентификатор записи");
        } catch (SQLException exception) {
            LOG.error("Ошибка сохранения записи хранилища", exception);
            throw new DataAccessException("Не удалось сохранить запись", exception);
        }
    }

    /**
     * Обновляет существующую запись, не позволяя изменить её владельца.
     *
     * @param entry запись с заполненным {@code id}
     * @return {@code true}, если строка найдена и обновлена
     */
    public boolean update(VaultEntry entry) {
        String sql = "UPDATE vault_entries SET service_name = ?, login = ?, password_data = ?, website_url = ?, "
                + "notes = ?, storage_mode = ?, salt = ?, nonce = ?, updated_at = ? WHERE id = ? AND user_id = ?";
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, entry.getServiceName());
            statement.setString(2, entry.getLogin());
            statement.setString(3, entry.getPasswordData());
            statement.setString(4, entry.getWebsiteUrl());
            statement.setString(5, entry.getNotes());
            statement.setString(6, entry.getStorageMode().getCode());
            setNullableString(statement, 7, entry.getSalt());
            setNullableString(statement, 8, entry.getNonce());
            statement.setString(9, entry.getUpdatedAt().toString());
            statement.setLong(10, entry.getId());
            statement.setLong(11, entry.getUserId());
            return statement.executeUpdate() == 1;
        } catch (SQLException exception) {
            LOG.error("Ошибка обновления записи id={}", entry.getId(), exception);
            throw new DataAccessException("Не удалось обновить запись", exception);
        }
    }

    /**
     * Обновляет набор записей в переданном соединении (для атомарной смены мастер-пароля).
     *
     * @param connection соединение с открытой транзакцией
     * @param entries    записи с заполненными идентификаторами
     * @return число обновлённых строк
     * @throws SQLException при ошибке SQL
     */
    public int updateAll(Connection connection, List<VaultEntry> entries) throws SQLException {
        String sql = "UPDATE vault_entries SET service_name = ?, login = ?, password_data = ?, website_url = ?, "
                + "notes = ?, storage_mode = ?, salt = ?, nonce = ?, updated_at = ? WHERE id = ? AND user_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (VaultEntry entry : entries) {
                statement.setString(1, entry.getServiceName());
                statement.setString(2, entry.getLogin());
                statement.setString(3, entry.getPasswordData());
                statement.setString(4, entry.getWebsiteUrl());
                statement.setString(5, entry.getNotes());
                statement.setString(6, entry.getStorageMode().getCode());
                setNullableString(statement, 7, entry.getSalt());
                setNullableString(statement, 8, entry.getNonce());
                statement.setString(9, entry.getUpdatedAt().toString());
                statement.setLong(10, entry.getId());
                statement.setLong(11, entry.getUserId());
                statement.addBatch();
            }
            int[] results = statement.executeBatch();
            for (int result : results) {
                if (result == 0) {
                    throw new SQLException("Строка не обновлена: запись отсутствует "
                            + "или принадлежит другому пользователю");
                }
            }
            return results.length;
        }
    }

    /**
     * Удаляет запись, принадлежащую пользователю.
     *
     * @param entryId идентификатор записи
     * @param userId  идентификатор владельца
     * @return {@code true}, если запись удалена
     */
    public boolean deleteById(long entryId, long userId) {
        String sql = "DELETE FROM vault_entries WHERE id = ? AND user_id = ?";
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, entryId);
            statement.setLong(2, userId);
            boolean deleted = statement.executeUpdate() == 1;
            if (deleted) {
                LOG.info("Удалена запись id={} пользователя id={}", entryId, userId);
            }
            return deleted;
        } catch (SQLException exception) {
            LOG.error("Ошибка удаления записи id={}", entryId, exception);
            throw new DataAccessException("Не удалось удалить запись", exception);
        }
    }

    /**
     * Ищет запись пользователя по идентификатору.
     *
     * @param entryId идентификатор записи
     * @param userId  идентификатор владельца
     * @return запись либо пустой {@link Optional}
     */
    public Optional<VaultEntry> findById(long entryId, long userId) {
        String sql = SELECT_COLUMNS + " WHERE id = ? AND user_id = ?";
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, entryId);
            statement.setLong(2, userId);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? Optional.of(map(resultSet)) : Optional.empty();
            }
        } catch (SQLException exception) {
            LOG.error("Ошибка чтения записи id={}", entryId, exception);
            throw new DataAccessException("Не удалось прочитать запись", exception);
        }
    }

    /**
     * @param userId идентификатор владельца
     * @return все записи пользователя, упорядоченные по названию сервиса
     */
    public List<VaultEntry> findAllByUserId(long userId) {
        String sql = SELECT_COLUMNS + " WHERE user_id = ? ORDER BY service_name COLLATE NOCASE, login COLLATE NOCASE";
        List<VaultEntry> entries = new ArrayList<>();
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, userId);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    entries.add(map(resultSet));
                }
            }
            return List.copyOf(entries);
        } catch (SQLException exception) {
            LOG.error("Ошибка чтения записей пользователя id={}", userId, exception);
            throw new DataAccessException("Не удалось прочитать записи хранилища", exception);
        }
    }

    /**
     * @param userId идентификатор владельца
     * @return количество записей пользователя
     */
    public long countByUserId(long userId) {
        String sql = "SELECT COUNT(*) FROM vault_entries WHERE user_id = ?";
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, userId);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? resultSet.getLong(1) : 0L;
            }
        } catch (SQLException exception) {
            LOG.error("Ошибка подсчёта записей пользователя id={}", userId, exception);
            throw new DataAccessException("Не удалось подсчитать записи", exception);
        }
    }

    /**
     * Заполняет параметры инструкции INSERT данными записи.
     *
     * @param statement инструкция с одиннадцатью параметрами
     * @param entry     сохраняемая запись
     * @throws SQLException если параметр установить не удалось
     */

    private static void bind(PreparedStatement statement, VaultEntry entry) throws SQLException {
        statement.setLong(1, entry.getUserId());
        statement.setString(2, entry.getServiceName());
        statement.setString(3, entry.getLogin());
        statement.setString(4, entry.getPasswordData());
        statement.setString(5, entry.getWebsiteUrl());
        statement.setString(6, entry.getNotes());
        statement.setString(7, entry.getStorageMode().getCode());
        setNullableString(statement, 8, entry.getSalt());
        setNullableString(statement, 9, entry.getNonce());
        statement.setString(10, entry.getCreatedAt().toString());
        statement.setString(11, entry.getUpdatedAt().toString());
    }

    /**
     * Записывает строку или {@code NULL}, если значение отсутствует.
     *
     * <p>Для SQLite важно явно указывать {@code setNull} с типом: иначе драйвер
     * может сохранить пустую строку вместо отсутствующего значения.</p>
     *
     * @param statement инструкция
     * @param index     номер параметра (с единицы)
     * @param value     значение или {@code null}
     * @throws SQLException если параметр установить не удалось
     */

    private static void setNullableString(PreparedStatement statement, int index, String value)
            throws SQLException {
        if (value == null) {
            statement.setNull(index, Types.VARCHAR);
        } else {
            statement.setString(index, value);
        }
    }

    /**
     * Преобразует текущую строку результата в модель записи хранилища.
     *
     * @param resultSet курсор на строке таблицы {@code vault_entries}
     * @return заполненный объект записи
     * @throws SQLException если колонки прочитать не удалось
     */
    private static VaultEntry map(ResultSet resultSet) throws SQLException {
        return new VaultEntry(
                resultSet.getLong("id"),
                resultSet.getLong("user_id"),
                resultSet.getString("service_name"),
                resultSet.getString("login"),
                resultSet.getString("password_data"),
                resultSet.getString("website_url"),
                resultSet.getString("notes"),
                StorageMode.fromCode(resultSet.getString("storage_mode")),
                resultSet.getString("salt"),
                resultSet.getString("nonce"),
                Instant.parse(resultSet.getString("created_at")),
                Instant.parse(resultSet.getString("updated_at"))
        );
    }
}
