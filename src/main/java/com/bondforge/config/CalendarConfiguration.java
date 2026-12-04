package com.bondforge.config;

import com.bondforge.calendar.CalendarRegistry;
import com.bondforge.calendar.HolidayListCalendar;
import com.bondforge.marketdata.HolidayLoader;
import com.bondforge.marketdata.LoadResult;
import java.nio.file.Path;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Loads holiday calendars once at startup from {@code <data-dir>/holidays.csv}. Holidays are not
 * stored in the database. Problems are logged; a bond that needs a calendar that did not load
 * fails with NOT_FOUND later, never silently with weekends only.
 */
@Configuration
public class CalendarConfiguration {

    private static final Logger LOG = LoggerFactory.getLogger(CalendarConfiguration.class);

    @Bean
    public CalendarRegistry calendarRegistry(AppProperties properties) {
        LoadResult<HolidayListCalendar> loaded =
                HolidayLoader.load(Path.of(properties.dataDir(), "holidays.csv"));
        loaded.errors().forEach(error -> LOG.warn("Holiday data problem: {}", error));
        return CalendarRegistry.of(loaded.items());
    }
}
