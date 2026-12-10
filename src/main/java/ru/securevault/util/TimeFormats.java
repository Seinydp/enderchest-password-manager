package ru.securevault.util;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * Форматирование дат для интерфейса.
 */
public final class TimeFormats {

    private static final DateTimeFormatter DATE_TIME =
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(ZoneId.systemDefault());

    /**
     * Закрытый конструктор: класс утилитный, экземпляры не создаются.
     */
    private TimeFormats() {
    }

    /**
     * @param instant момент времени (может быть {@code null})
     * @return дата и время в локальной зоне либо «—»
     */
    public static String format(Instant instant) {
        return instant == null ? "—" : DATE_TIME.format(instant);
    }
}
