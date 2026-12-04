package com.bondforge.batch;

import static org.assertj.core.api.Assertions.assertThat;

import com.bondforge.calendar.HolidayCalendar;
import com.bondforge.calendar.HolidayListCalendar;
import com.bondforge.domain.BondTerms;
import com.bondforge.error.ErrorCode;
import com.bondforge.schedule.ScheduleGenerator;
import com.bondforge.testsupport.BondInvariants;
import com.bondforge.testsupport.Pricing;
import com.bondforge.testsupport.RandomBonds;
import com.bondforge.testsupport.RandomRequests;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Plan L4: out-of-sample bonds and a full-size batch. */
@Tag("stress")
class StressTest {

    private static final long SEED = 20261206L;

    @Test
    @DisplayName("10,000 random bonds (seed 20261206) pass invariants 2 to 8 where they apply")
    void tenThousandBondsPassInvariants() {
        RandomBonds bonds = new RandomBonds(SEED);
        HolidayCalendar calendar = new HolidayListCalendar(RandomBonds.CALENDAR_ID, bonds.randomHolidays());
        Random random = new Random(SEED + 2);
        for (int i = 0; i < 10_000; i++) {
            BondTerms terms = bonds.next(i).terms();
            LocalDate settlement = Pricing.randomSettlement(terms, random);
            BondInvariants.assertAll(ScheduleGenerator.generate(terms, calendar), calendar, settlement,
                    Pricing.randomYield(random));
        }
    }

    @Test
    @DisplayName("A 50,000-item batch finishes within the 60 s limit and keeps input order")
    void fiftyThousandItemBatch() {
        RandomRequests random = new RandomRequests(SEED, 2_000);
        List<PricingRequest> requests = random.next(50_000);

        BatchResult result;
        try (ExecutorService executor = PricingExecutors.create(0, 64)) {
            result = new BatchPricingService(Pricing.ENGINE, executor, BatchConfig.defaults())
                    .priceAll(requests, random.market());
        }

        assertThat(result.items()).hasSize(50_000);
        for (int i = 0; i < requests.size(); i++) {
            assertThat(result.items().get(i).index()).isEqualTo(i);
            assertThat(result.items().get(i).requestId()).isEqualTo(requests.get(i).requestId());
        }
        assertThat(result.items()).noneMatch(item -> item.errorCode() == ErrorCode.BATCH_TIMED_OUT);
        assertThat(result.items()).noneMatch(item -> item.errorCode() == ErrorCode.INTERNAL_ERROR);
        assertThat(result.successCount()).isGreaterThan(40_000);
        assertThat(result.scheduleCount()).isLessThanOrEqualTo(2_000);
        assertThat(result.durationMillis()).isLessThan(Duration.ofSeconds(60).toMillis());
    }
}
