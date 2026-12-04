package com.bondforge.marketdata;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bondforge.calendar.CalendarRegistry;
import com.bondforge.calendar.HolidayListCalendar;
import com.bondforge.calendar.WeekendCalendar;
import com.bondforge.domain.BondTerms;
import com.bondforge.error.BondForgeException;
import com.bondforge.error.ErrorCode;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@Tag("unit")
class CsvReaderTest {

    @TempDir
    Path folder;

    private Path write(String name, String content) throws IOException {
        return Files.writeString(folder.resolve(name), content, StandardCharsets.UTF_8);
    }

    @Test
    @DisplayName("Columns are found by name in any order, values are trimmed, blank lines are skipped")
    void columnsByName() throws IOException {
        Path file = write("t.csv", "B , a\n 2 , 1 \n\n4,3\n");

        CsvFile csv = CsvReader.read(file, Set.of("a", "b"));

        assertThat(csv.errors()).isEmpty();
        assertThat(csv.rows()).hasSize(2);
        assertThat(csv.rows().get(0).required("a")).isEqualTo("1");
        assertThat(csv.rows().get(0).required("b")).isEqualTo("2");
        assertThat(csv.rows().get(1).line()).isEqualTo(4);
    }

    @Test
    @DisplayName("Empty optional values and absent optional columns are null; an empty required value is an error")
    void optionalValues() throws IOException {
        CsvRow row = CsvReader.read(write("t.csv", "a,b\n1,\n"), Set.of("a")).rows().get(0);

        assertThat(row.optional("b")).isNull();
        assertThat(row.optional("not_a_column")).isNull();
        assertThatThrownBy(() -> row.required("b")).isInstanceOf(BondForgeException.class)
                .hasMessage("column b must not be empty");
    }

    @Test
    @DisplayName("Quoted fields and wrong column counts fail only their own row")
    void badRows() throws IOException {
        CsvFile csv = CsvReader.read(write("t.csv", "a,b\n1,2\n\"x\",2\n1,2,3\n5,6\n"), Set.of("a", "b"));

        assertThat(csv.rows()).hasSize(2);
        assertThat(csv.errors()).extracting(LoadError::toString).containsExactly(
                "t.csv:3: quoted fields are not supported",
                "t.csv:4: expected 2 columns, found 3");
    }

    @Test
    @DisplayName("Missing file, empty file, missing column and duplicate column fail the whole file")
    void fileErrors() throws IOException {
        assertThat(CsvReader.read(folder.resolve("none.csv"), Set.of()).errors().get(0).message()).startsWith("file not found");
        assertThat(CsvReader.read(write("e.csv", ""), Set.of()).errors().get(0).toString())
                .isEqualTo("e.csv:1: the first line must be a header");
        assertThat(CsvReader.read(write("m.csv", "a\n1\n"), Set.of("a", "b")).errors().get(0).toString())
                .isEqualTo("m.csv:1: missing required column b");
        CsvFile duplicate = CsvReader.read(write("d.csv", "a,A\n1,2\n"), Set.of("a"));
        assertThat(duplicate.rows()).isEmpty();
        assertThat(duplicate.errors().get(0).toString()).isEqualTo("d.csv:1: duplicate column a");
    }

    @Test
    @DisplayName("A byte order mark from Excel before the header is ignored")
    void byteOrderMark() throws IOException {
        CsvFile csv = CsvReader.read(write("t.csv", "﻿a,b\n1,2\n"), Set.of("a"));

        assertThat(csv.errors()).isEmpty();
        assertThat(csv.rows().get(0).required("a")).isEqualTo("1");
    }

    @Test
    @DisplayName("Bond loader: optional columns can be left out and take their defaults")
    void bondDefaults() throws IOException {
        Path file = write("bonds.csv", "bond_id,face_value,coupon_rate,frequency,day_count,issue_date,maturity_date,"
                + "business_day_convention,calendar_id\nB1,100,0.07,semi_annual,act_365_fixed,2026-01-15,2031-01-15,"
                + "following,WEEKENDS\n");

        LoadResult<BondTerms> result = BondLoader.load(file);

        assertThat(result.errors()).isEmpty();
        BondTerms bond = result.items().get(0);
        assertThat(bond.settlementLagDays()).isEqualTo(1);
        assertThat(bond.endOfMonth()).isFalse();
        assertThat(bond.isin()).isNull();
        assertThat(bond.firstCouponDate()).isNull();
    }

    @Test
    @DisplayName("Absurd exponents are rejected when read, before they can exhaust memory in later arithmetic")
    void absurdExponents() {
        for (String text : new String[] {"1e999999999", "1e-999999999", "1e101", "0." + "1".repeat(120)}) {
            assertThatThrownBy(() -> Fields.decimal("face_value", text))
                    .as(text.length() > 20 ? "120 decimals" : text)
                    .isInstanceOf(BondForgeException.class)
                    .hasMessageContaining("out of range");
        }
        assertThat(Fields.decimal("face_value", "1000000000000.123456")).isNotNull();
        assertThat(Fields.decimal("value", "1e-12")).isNotNull();
    }

    @Test
    @DisplayName("Typed fields reject bad booleans and whole numbers")
    void typedFields() {
        assertThatThrownBy(() -> Fields.bool("end_of_month", "yes")).hasMessageContaining("must be true or false");
        assertThatThrownBy(() -> Fields.integer("settlement_lag_days", "1.5")).hasMessageContaining("whole number");
        assertThatThrownBy(() -> Fields.number("tenor_years", "1e999")).hasMessageContaining("out of range");
        assertThat(Fields.bool("x", "TRUE")).isTrue();
    }

    @Test
    @DisplayName("Holiday loader groups dates by calendar; the registry adds WEEKENDS and rejects unknown ids")
    void holidaysAndRegistry() throws IOException {
        Path file = write("holidays.csv", "calendar_id,date,description\nA,2026-12-25,x\nB,2026-12-24,\nA,2027-01-01,\n");

        LoadResult<HolidayListCalendar> result = HolidayLoader.load(file);
        CalendarRegistry registry = CalendarRegistry.of(result.items());

        assertThat(result.items()).extracting(HolidayListCalendar::id).containsExactly("A", "B");
        assertThat(registry.get("A").isBusinessDay(LocalDate.of(2027, 1, 1))).isFalse();
        assertThat(registry.get(WeekendCalendar.ID).isBusinessDay(LocalDate.of(2027, 1, 1))).isTrue();
        assertThatThrownBy(() -> registry.get("C")).extracting(e -> ((BondForgeException) e).code())
                .isEqualTo(ErrorCode.NOT_FOUND);
        assertThat(List.copyOf(result.items().get(0).holidays())).hasSize(2);
    }
}
