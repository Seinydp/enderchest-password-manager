package ru.securevault.database;

import java.sql.Connection;
import java.sql.SQLException;

/**
 * Работа, выполняемая внутри транзакции базы данных.
 *
 * @param <T> тип результата
 */
@FunctionalInterface
public interface TransactionWork<T> {

    /**
     * Выполняет операции над переданным соединением.
     *
     * @param connection соединение с уже открытой транзакцией
     * @return результат работы
     * @throws SQLException при ошибке SQL (транзакция будет откачена)
     */
    T execute(Connection connection) throws SQLException;
}
