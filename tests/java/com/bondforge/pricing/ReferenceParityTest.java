package com.bondforge.pricing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.bondforge.calendar.HolidayCalendar;
import com.bondforge.calendar.HolidayListCalendar;
import com.bondforge.domain.BondTerms;
import com.bondforge.domain.Schedule;
import com.bondforge.schedule.ScheduleGenerator;
import com.bondforge.testsupport.Pricing;
import com.bondforge.testsupport.RandomBonds;
import java.time.LocalDate;
import java.util.Random;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Plan L5.1: the engine agrees with an independent reference pricer on 1,000 random bonds. */
@Tag("parity")
class ReferenceParityTest {

    private static final long SEED = 20261206L;

    @Test
    @DisplayName("Engine and independent reference pricer agree within 1e-9 on 1,000 random bonds (seed 20261206)")
    void engineMatchesReference() {
        RandomBonds bonds = new RandomBonds(SEED);
        HolidayCalendar calendar = new HolidayListCalendar(RandomBonds.CALENDAR_ID, bonds.randomHolidays());
        Random random = new Random(SEED + 1);

        for (int i = 0; i < 1_000; i++) {
            BondTerms terms = bonds.next(i).terms();
            Schedule schedule = ScheduleGenerator.generate(terms, calendar);
            LocalDate settlement = Pricing.randomSettlement(terms, random);
            double y = Pricing.randomYield(random);

            assertThat(Pricing.dirty(schedule, settlement, y)).as("dirty price of %s at %s, y=%s", terms, settlement, y)
                    .isCloseTo(ReferencePricer.dirtyPrice(terms, settlement, y), within(1e-9));
            assertThat(Pricing.accrued(schedule, settlement).doubleValue()).as("accrued of %s at %s", terms, settlement)
                    .isCloseTo(ReferencePricer.accruedInterest(terms, settlement), within(1e-9));
        }
    }
}
