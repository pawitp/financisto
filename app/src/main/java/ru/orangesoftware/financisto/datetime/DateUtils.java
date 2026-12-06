/*******************************************************************************
 * Copyright (c) 2010 Denis Solonenko.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the GNU Public License v2.0
 * which accompanies this distribution, and is available at
 * http://www.gnu.org/licenses/old-licenses/gpl-2.0.html
 * 
 * Contributors:
 *     Denis Solonenko - initial API and implementation
 ******************************************************************************/
package ru.orangesoftware.financisto.datetime;

import android.content.Context;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Locale;

/**
 * Conversions between the epoch milliseconds stored in the database and java.time values
 * in the device time zone, and the date/time formats used in the UI.
 */
public class DateUtils {

	public static final DateTimeFormatter FORMAT_DATE_ISO_8601 = DateTimeFormatter.ofPattern("yyyy-MM-dd");
	public static final DateTimeFormatter FORMAT_TIME_ISO_8601 = DateTimeFormatter.ofPattern("HH:mm:ss");

    public static Period getPeriod(PeriodType period) {
        return period.calculatePeriod();
	}

	public static ZoneId zone() {
		return ZoneId.systemDefault();
	}

	public static LocalDate toLocalDate(long millis) {
		return Instant.ofEpochMilli(millis).atZone(zone()).toLocalDate();
	}

	public static LocalDateTime toLocalDateTime(long millis) {
		return Instant.ofEpochMilli(millis).atZone(zone()).toLocalDateTime();
	}

	/** Keeps the instant's offset, unlike a LocalDateTime when the clocks go back. */
	public static ZonedDateTime toZonedDateTime(long millis) {
		return Instant.ofEpochMilli(millis).atZone(zone());
	}

	public static long toMillis(LocalDateTime dateTime) {
		return dateTime.atZone(zone()).toInstant().toEpochMilli();
	}

	/** The first millisecond of the day. */
	public static long startOfDay(LocalDate date) {
		return date.atStartOfDay(zone()).toInstant().toEpochMilli();
	}

	/** The last millisecond of the day. */
	public static long endOfDay(LocalDate date) {
		return startOfDay(date.plusDays(1)) - 1;
	}

    public static long atMidnight(long date) {
        return startOfDay(toLocalDate(date));
    }

    public static long atDayEnd(long date) {
        return endOfDay(toLocalDate(date));
    }

	public static DateTimeFormatter getShortDateFormat(Context context) {
		return localized(context, DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT));
	}

	public static DateTimeFormatter getLongDateFormat(Context context) {
		return localized(context, DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG));
	}

	/** Hours and minutes, following the device's 12/24-hour setting. */
	public static DateTimeFormatter getTimeFormat(Context context) {
		Locale locale = locale(context);
		String skeleton = is24HourFormat(context) ? "Hm" : "hm";
		String pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, skeleton);
		return localized(context, DateTimeFormatter.ofPattern(pattern));
	}

	public static String format(DateTimeFormatter formatter, long millis) {
		return formatter.format(Instant.ofEpochMilli(millis));
	}

	public static boolean is24HourFormat(Context context) {
		return android.text.format.DateFormat.is24HourFormat(context);
	}

	private static DateTimeFormatter localized(Context context, DateTimeFormatter formatter) {
		return formatter.withLocale(locale(context)).withZone(zone());
	}

	private static Locale locale(Context context) {
		return context.getResources().getConfiguration().getLocales().get(0);
	}
}
