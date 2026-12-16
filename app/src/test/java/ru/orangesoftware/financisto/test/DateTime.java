package ru.orangesoftware.financisto.test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;

/**
 * A point in time in the default time zone, for building test data. The {@code at...} methods
 * change it and return it.
 */
public class DateTime {

    public static DateTime NULL_DATE = new DateTime(LocalDateTime.now()) {
        @Override
        public long asLong() {
            return 0;
        }
    };

    private LocalDateTime dateTime;

    private DateTime(LocalDateTime dateTime) {
        this.dateTime = dateTime;
    }

    public static DateTime today() {
        return new DateTime(LocalDateTime.now());
    }

    public static DateTime date(int year, int month, int day) {
        return new DateTime(LocalDate.of(year, month, day).atStartOfDay());
    }

    public static DateTime fromTimestamp(long timestamp) {
        return new DateTime(LocalDateTime.ofInstant(Instant.ofEpochMilli(timestamp), ZoneId.systemDefault()));
    }

    public DateTime atMidnight() {
        return at(0, 0, 0, 0);
    }

    public DateTime atNoon() {
        return at(12, 0, 0, 0);
    }

    public DateTime atDayEnd() {
        return at(23, 59, 59, 999);
    }

    public DateTime at(int hh, int mm, int ss, int ms) {
        dateTime = dateTime.with(LocalTime.of(hh, mm, ss, ms * 1_000_000));
        return this;
    }

    public long asLong() {
        return dateTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

}
