package ru.orangesoftware.financisto.utils;

import org.junit.Test;
import ru.orangesoftware.financisto.datetime.Period;
import ru.orangesoftware.financisto.test.DateTime;
import ru.orangesoftware.financisto.utils.RecurUtils.RecurInterval;

import static org.junit.Assert.*;

public class RecurUtilsTest {

    @Test
    public void should_calculate_yearly_period_correctly() {
        // Test yearly period calculation
        long startDate = DateTime.date(2011, 1, 1).atMidnight().asLong();
        Period yearlyPeriod = RecurInterval.YEARLY.next(startDate);
        
        // Should start at beginning of year
        assertEquals(startDate, yearlyPeriod.start);
        
        // Should end at end of same year (Dec 31, 2011 23:59:59.999)
        long expectedEnd = DateTime.date(2011, 12, 31).at(23, 59, 59, 999).asLong();
        assertEquals(expectedEnd, yearlyPeriod.end);
    }

    @Test
    public void should_calculate_yearly_period_from_mid_year() {
        // Test yearly period starting from mid-year
        long startDate = DateTime.date(2011, 6, 15).atMidnight().asLong();
        Period yearlyPeriod = RecurInterval.YEARLY.next(startDate);
        
        // Should start at the provided date
        assertEquals(startDate, yearlyPeriod.start);
        
        // Should end one year minus one day later (June 14, 2012 23:59:59.999)
        long expectedEnd = DateTime.date(2012, 6, 14).at(23, 59, 59, 999).asLong();
        assertEquals(expectedEnd, yearlyPeriod.end);
    }

    @Test
    public void should_handle_leap_year_correctly() {
        // Test yearly period in leap year (2012)
        long startDate = DateTime.date(2012, 1, 1).atMidnight().asLong();
        Period yearlyPeriod = RecurInterval.YEARLY.next(startDate);
        
        // Should start at beginning of leap year
        assertEquals(startDate, yearlyPeriod.start);
        
        // Should end at end of leap year (Dec 31, 2012 23:59:59.999)
        long expectedEnd = DateTime.date(2012, 12, 31).at(23, 59, 59, 999).asLong();
        assertEquals(expectedEnd, yearlyPeriod.end);
    }

    @Test
    public void should_end_monthly_period_on_the_day_before_the_same_date_next_month() {
        long startDate = DateTime.date(2011, 1, 31).at(14, 30, 0, 0).asLong();
        Period monthlyPeriod = RecurInterval.MONTHLY.next(startDate);

        assertEquals(DateTime.date(2011, 1, 31).atMidnight().asLong(), monthlyPeriod.start);
        // Jan 31 + 1 month is clamped to Feb 28, so the period ends on Feb 27
        assertEquals(DateTime.date(2011, 2, 27).atDayEnd().asLong(), monthlyPeriod.end);
    }

    @Test
    public void should_calculate_weekly_period_from_any_time_of_day() {
        long startDate = DateTime.date(2011, 3, 9).at(18, 5, 0, 0).asLong();
        Period weeklyPeriod = RecurInterval.WEEKLY.next(startDate);

        assertEquals(DateTime.date(2011, 3, 9).atMidnight().asLong(), weeklyPeriod.start);
        assertEquals(DateTime.date(2011, 3, 15).atDayEnd().asLong(), weeklyPeriod.end);
    }
}
