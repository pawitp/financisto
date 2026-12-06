package ru.orangesoftware.financisto.filter;

import org.junit.Test;

import ru.orangesoftware.financisto.blotter.BlotterFilter;
import ru.orangesoftware.financisto.datetime.Period;
import ru.orangesoftware.financisto.datetime.PeriodType;
import ru.orangesoftware.financisto.test.DateTime;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class DateTimeCriteriaTest {

    @Test
    public void should_keep_legacy_on_or_after_filter_open_into_the_future() {
        long from = DateTime.date(2011, 4, 1).atMidnight().asLong();
        DateTimeCriteria c = (DateTimeCriteria) DateTimeCriteria.fromStringExtra(BlotterFilter.DATETIME + ",GTE," + from);

        Period p = c.getPeriod();
        assertEquals(from, p.start);
        assertTrue("the open end must not be in the past", p.end > System.currentTimeMillis() + 100L * 365 * 24 * 3600 * 1000);
    }

    @Test
    public void should_start_legacy_on_or_before_filter_at_the_first_day_of_1970() {
        long to = DateTime.date(2011, 4, 1).atDayEnd().asLong();
        DateTimeCriteria c = (DateTimeCriteria) DateTimeCriteria.fromStringExtra(BlotterFilter.DATETIME + ",LTE," + to);

        Period p = c.getPeriod();
        assertEquals(DateTime.date(1970, 1, 1).atMidnight().asLong(), p.start);
        assertEquals(to, p.end);
    }

    @Test
    public void should_round_trip_custom_period() {
        long from = DateTime.date(2012, 8, 1).atMidnight().asLong();
        long to = DateTime.date(2012, 8, 31).atDayEnd().asLong();
        String extra = new DateTimeCriteria(from, to).toStringExtra();

        Period p = ((DateTimeCriteria) DateTimeCriteria.fromStringExtra(extra)).getPeriod();
        assertEquals(PeriodType.CUSTOM, p.type);
        assertEquals(from, p.start);
        assertEquals(to, p.end);
    }
}
