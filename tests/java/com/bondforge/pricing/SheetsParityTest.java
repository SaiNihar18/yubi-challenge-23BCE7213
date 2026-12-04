package com.bondforge.pricing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.bondforge.calendar.BusinessDayConvention;
import com.bondforge.calendar.WeekendCalendar;
import com.bondforge.domain.BondTerms;
import com.bondforge.domain.CashFlow;
import com.bondforge.domain.DayCountConvention;
import com.bondforge.domain.Frequency;
import com.bondforge.domain.PricingResult;
import com.bondforge.domain.Schedule;
import com.bondforge.schedule.ScheduleGenerator;
import com.bondforge.testsupport.Pricing;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Plan L5.3: compares the engine with Google Sheets PRICE, YIELD, DURATION, MDURATION, COUPPCD and
 * COUPNCD. Skipped until the expected values are filled in {@code parity/sheets_reference.csv}.
 */
@Tag("parity")
class SheetsParityTest {

    private static final double TOLERANCE = 1e-6;

    /** One CSV row. Expected values are null when the cell is empty. */
    private record Case(String id, LocalDate settlement, LocalDate maturity, String rate, double yield,
            BigDecimal priceForYield, Frequency frequency, DayCountConvention dayCount, String[] expected) {

        boolean hasExpectedValues() {
            for (String value : expected) {
                if (!value.isBlank()) {
                    return true;
                }
            }
            return false;
        }

        String expected(int column) {
            return expected[column].isBlank() ? null : expected[column];
        }
    }

    @Test
    @DisplayName("Engine matches Google Sheets bond functions within 1e-6 (skipped until values are filled)")
    void matchesSheets() throws IOException {
        List<Case> cases = readCases();
        assumeTrue(cases.stream().anyMatch(Case::hasExpectedValues), "No Google Sheets values filled in yet");

        for (Case c : cases) {
            Schedule schedule = ScheduleGenerator.generate(bond(c), new WeekendCalendar());
            CashFlow current = schedule.currentPeriod(c.settlement());
            PricingResult atYield = Pricing.ENGINE.priceFromYield(schedule, c.settlement(), c.yield());

            check(c, 0, atYield.cleanPrice().doubleValue());
            if (c.expected(1) != null) {
                PricingResult atPrice = Pricing.ENGINE.priceFromCleanPrice(schedule, c.settlement(), c.priceForYield());
                check(c, 1, atPrice.yield().doubleValue());
            }
            check(c, 2, atYield.macaulayDuration().doubleValue());
            check(c, 3, atYield.modifiedDuration().doubleValue());
            checkDate(c, 4, current.accrualStart());
            checkDate(c, 5, current.accrualEnd());
        }
    }

    @Test
    @DisplayName("Every Sheets template case builds a valid bond with more than one coupon left, and prices")
    void templateCasesAreValid() throws IOException {
        List<Case> cases = readCases();

        assertThat(cases).hasSize(8);
        for (Case c : cases) {
            Schedule schedule = ScheduleGenerator.generate(bond(c), new WeekendCalendar());
            assertThat(schedule.remainingCashFlows(c.settlement())).as(c.id()).hasSizeGreaterThan(1);
            assertThat(Pricing.ENGINE.priceFromYield(schedule, c.settlement(), c.yield()).cleanPrice()).isPositive();
            assertThat(Pricing.ENGINE.priceFromCleanPrice(schedule, c.settlement(), c.priceForYield()).yield()).isNotNull();
        }
    }

    private static void check(Case c, int column, double actual) {
        if (c.expected(column) != null) {
            assertThat(actual).as("%s column %d", c.id(), column)
                    .isCloseTo(Double.parseDouble(c.expected(column)), within(TOLERANCE));
        }
    }

    private static void checkDate(Case c, int column, LocalDate actual) {
        if (c.expected(column) != null) {
            assertThat(actual).as("%s column %d", c.id(), column).isEqualTo(LocalDate.parse(c.expected(column)));
        }
    }

    /** Issue date: the latest coupon date on or before settlement, so the current period is regular. */
    private static BondTerms bond(Case c) {
        int periods = 1;
        LocalDate issue = c.frequency().periodsBefore(c.maturity(), periods, false);
        while (issue.isAfter(c.settlement())) {
            periods++;
            issue = c.frequency().periodsBefore(c.maturity(), periods, false);
        }
        return new BondTerms("SHEETS-" + c.id(), null, new BigDecimal("100"), new BigDecimal(c.rate()), c.frequency(),
                c.dayCount(), issue, c.maturity(), null, BusinessDayConvention.UNADJUSTED, WeekendCalendar.ID, false, 1);
    }

    private static List<Case> readCases() throws IOException {
        List<Case> cases = new ArrayList<>();
        try (InputStream in = SheetsParityTest.class.getResourceAsStream("/parity/sheets_reference.csv")) {
            assertThat(in).as("parity/sheets_reference.csv on the test classpath").isNotNull();
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            reader.readLine();
            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                if (!line.isBlank()) {
                    cases.add(parse(line.split(",", -1)));
                }
            }
        }
        return cases;
    }

    private static Case parse(String[] cells) {
        Frequency frequency = switch (Integer.parseInt(cells[6].trim())) {
            case 1 -> Frequency.ANNUAL;
            case 2 -> Frequency.SEMI_ANNUAL;
            case 4 -> Frequency.QUARTERLY;
            default -> throw new IllegalArgumentException("Sheets frequency must be 1, 2 or 4");
        };
        DayCountConvention dayCount = switch (Integer.parseInt(cells[7].trim())) {
            case 0 -> DayCountConvention.THIRTY_360_BOND_BASIS;
            case 1 -> DayCountConvention.ACT_ACT_ICMA;
            default -> throw new IllegalArgumentException("Only Sheets basis 0 and 1 are compared");
        };
        String[] expected = new String[6];
        for (int i = 0; i < 6; i++) {
            expected[i] = cells[8 + i].trim();
        }
        return new Case(cells[0].trim(), LocalDate.parse(cells[1].trim()), LocalDate.parse(cells[2].trim()),
                cells[3].trim(), Double.parseDouble(cells[4].trim()), new BigDecimal(cells[5].trim()),
                frequency, dayCount, expected);
    }
}
