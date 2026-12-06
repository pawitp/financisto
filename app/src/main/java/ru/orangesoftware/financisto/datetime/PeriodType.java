/*
 * Copyright (c) 2012 Denis Solonenko.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the GNU Public License v2.0
 * which accompanies this distribution, and is available at
 * http://www.gnu.org/licenses/old-licenses/gpl-2.0.html
 */

package ru.orangesoftware.financisto.datetime;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.utils.LocalizableEnum;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;

/**
 * Created by IntelliJ IDEA.
 * User: denis.solonenko
 * Date: 12/17/12 9:08 PM
 */
public enum PeriodType implements LocalizableEnum {
    TODAY(R.string.period_today, true, true) {
        @Override
        public Period calculatePeriod(long refTime) {
            LocalDate d = DateUtils.toLocalDate(refTime);
            return days(this, d, d);
        }
    },
    YESTERDAY(R.string.period_yesterday, true, false) {
        @Override
        public Period calculatePeriod(long refTime) {
            LocalDate d = DateUtils.toLocalDate(refTime).minusDays(1);
            return days(this, d, d);
        }
    },
    THIS_WEEK(R.string.period_this_week, true, true) {
        @Override
        public Period calculatePeriod(long refTime) {
            return week(this, DateUtils.toLocalDate(refTime));
        }
    },
    THIS_MONTH(R.string.period_this_month, true, true) {
        @Override
        public Period calculatePeriod(long refTime) {
            return months(this, DateUtils.toLocalDate(refTime), 1);
        }
    },
    LAST_WEEK(R.string.period_last_week, true, false) {
        @Override
        public Period calculatePeriod(long refTime) {
            return week(this, DateUtils.toLocalDate(refTime).minusWeeks(1));
        }
    },
    LAST_MONTH(R.string.period_last_month, true, false) {
        @Override
        public Period calculatePeriod(long refTime) {
            return months(this, DateUtils.toLocalDate(refTime).minusMonths(1), 1);
        }
    },
    THIS_AND_LAST_WEEK(R.string.period_this_and_last_week, true, false) {
        @Override
        public Period calculatePeriod(long refTime) {
            Period lastWeek = LAST_WEEK.calculatePeriod(refTime);
            Period thisWeek = THIS_WEEK.calculatePeriod(refTime);
            return new Period(PeriodType.THIS_AND_LAST_WEEK, lastWeek.start, thisWeek.end);
        }
    },
    THIS_AND_LAST_MONTH(R.string.period_this_and_last_month, true, false) {
        @Override
        public Period calculatePeriod(long refTime) {
            Period lastMonth = LAST_MONTH.calculatePeriod(refTime);
            Period thisMonth = THIS_MONTH.calculatePeriod(refTime);
            return new Period(PeriodType.THIS_AND_LAST_MONTH, lastMonth.start, thisMonth.end);
        }
    },
    TOMORROW(R.string.period_tomorrow, false, true) {
        @Override
        public Period calculatePeriod(long refTime) {
            LocalDate d = DateUtils.toLocalDate(refTime).plusDays(1);
            return days(this, d, d);
        }
    },
    NEXT_WEEK(R.string.period_next_week, false, true) {
        @Override
        public Period calculatePeriod(long refTime) {
            return week(this, DateUtils.toLocalDate(refTime).plusWeeks(1));
        }
    },
    NEXT_MONTH(R.string.period_next_month, false, true) {
        @Override
        public Period calculatePeriod(long refTime) {
            return months(this, DateUtils.toLocalDate(refTime).plusMonths(1), 1);
        }
    },
    THIS_AND_NEXT_MONTH(R.string.period_this_and_next_month, false, true) {
        @Override
        public Period calculatePeriod(long refTime) {
            Period thisMonth = THIS_MONTH.calculatePeriod(refTime);
            Period nextMonth = NEXT_MONTH.calculatePeriod(refTime);
            return new Period(PeriodType.THIS_AND_NEXT_MONTH, thisMonth.start, nextMonth.end);
        }
    },
    NEXT_3_MONTHS(R.string.period_next_3_months, false, true) {
        @Override
        public Period calculatePeriod(long refTime) {
            return months(this, DateUtils.toLocalDate(refTime), 3);
        }
    },
    CUSTOM(R.string.period_custom, true, true) {
        @Override
        public Period calculatePeriod(long refTime) {
            return null;
        }
    };

    public static PeriodType[] allRegular() {
        List<PeriodType> types = new ArrayList<PeriodType>();
        for (PeriodType periodType : PeriodType.values()) {
            if (periodType.inPast) {
                types.add(periodType);
            }
        }
        return types.toArray(new PeriodType[types.size()]);
    }

    public static PeriodType[] allPlanner() {
        List<PeriodType> types = new ArrayList<PeriodType>();
        for (PeriodType periodType : PeriodType.values()) {
            if (periodType.inFuture) {
                types.add(periodType);
            }
        }
        return types.toArray(new PeriodType[types.size()]);
    }

    public final int titleId;
    public final boolean inPast;
    public final boolean inFuture;

    PeriodType(int titleId, boolean inPast,boolean inFuture) {
        this.titleId = titleId;
        this.inPast = inPast;
        this.inFuture = inFuture;
    }

    public int getTitleId() {
        return titleId;
    }

    public abstract Period calculatePeriod(long refTime);

    private static Period days(PeriodType type, LocalDate first, LocalDate last) {
        return new Period(type, DateUtils.startOfDay(first), DateUtils.endOfDay(last));
    }

    /** Monday to Sunday of the week containing the date. */
    private static Period week(PeriodType type, LocalDate date) {
        LocalDate monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        return days(type, monday, monday.plusDays(6));
    }

    /** From the first day of the date's month, for the given number of months. */
    private static Period months(PeriodType type, LocalDate date, int count) {
        LocalDate first = date.withDayOfMonth(1);
        return days(type, first, first.plusMonths(count).minusDays(1));
    }

    public Period calculatePeriod() {
        return calculatePeriod(System.currentTimeMillis());
    }
}
