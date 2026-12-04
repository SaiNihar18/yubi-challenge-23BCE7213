package com.bondforge.schedule;

import static org.assertj.core.api.Assertions.assertThat;

import com.bondforge.calendar.HolidayCalendar;
import com.bondforge.calendar.HolidayListCalendar;
import com.bondforge.domain.Schedule;
import com.bondforge.testsupport.RandomBonds;
import com.bondforge.testsupport.RandomBonds.GeneratedBond;
import com.bondforge.testsupport.ScheduleInvariants;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Out-of-sample check: schedules of 1,000 seeded random bonds follow every schedule rule. */
@Tag("invariant")
class RandomScheduleTest {

    private static final long SEED = 20261206L;
    private static final int BOND_COUNT = 1_000;

    @Test
    @DisplayName("1,000 random bonds (seed 20261206) give valid schedules with the expected period count")
    void randomBondsGiveValidSchedules() {
        RandomBonds bonds = new RandomBonds(SEED);
        HolidayCalendar calendar = new HolidayListCalendar(RandomBonds.CALENDAR_ID, bonds.randomHolidays());

        for (int i = 0; i < BOND_COUNT; i++) {
            GeneratedBond bond = bonds.next(i);
            Schedule schedule = ScheduleGenerator.generate(bond.terms(), calendar);

            assertThat(schedule.cashFlows()).as("period count of %s", bond.terms()).hasSize(bond.expectedPeriods());
            ScheduleInvariants.assertValid(schedule, calendar);
        }
    }

    @Test
    @DisplayName("The same seed gives the same bonds and the same schedules")
    void sameSeedSameSchedules() {
        RandomBonds first = new RandomBonds(SEED);
        RandomBonds second = new RandomBonds(SEED);
        HolidayCalendar calendar = new HolidayListCalendar(RandomBonds.CALENDAR_ID, first.randomHolidays());
        second.randomHolidays();

        for (int i = 0; i < 100; i++) {
            Schedule a = ScheduleGenerator.generate(first.next(i).terms(), calendar);
            Schedule b = ScheduleGenerator.generate(second.next(i).terms(), calendar);
            assertThat(a).isEqualTo(b);
        }
    }
}
