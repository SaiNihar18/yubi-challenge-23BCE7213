package com.bondforge.marketdata;

import com.bondforge.calendar.HolidayListCalendar;
import com.bondforge.error.BondForgeException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Loads {@code holidays.csv}: one row per holiday. Rows with the same {@code calendar_id} form one
 * calendar. {@code description} is optional and only for people reading the file.
 */
public final class HolidayLoader {

    public static final Set<String> REQUIRED_COLUMNS = Set.of("calendar_id", "date");

    private HolidayLoader() {
    }

    public static LoadResult<HolidayListCalendar> load(Path path) {
        CsvFile file = CsvReader.read(path, REQUIRED_COLUMNS);
        List<LoadError> errors = new ArrayList<>(file.errors());
        Map<String, Set<LocalDate>> datesById = new LinkedHashMap<>();
        for (CsvRow row : file.rows()) {
            try {
                String id = row.required("calendar_id");
                LocalDate date = Fields.date("date", row.required("date"));
                datesById.computeIfAbsent(id, key -> new TreeSet<>()).add(date);
            } catch (BondForgeException e) {
                errors.add(new LoadError(file.name(), row.line(), e.getMessage()));
            }
        }
        List<HolidayListCalendar> calendars = new ArrayList<>();
        datesById.forEach((id, dates) -> calendars.add(new HolidayListCalendar(id, dates)));
        return new LoadResult<>(calendars, errors);
    }
}
