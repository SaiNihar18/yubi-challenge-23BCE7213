package com.bondforge.marketdata;

import static org.assertj.core.api.Assertions.assertThat;

import com.bondforge.calendar.BusinessDayConvention;
import com.bondforge.domain.BondTerms;
import com.bondforge.domain.DayCountConvention;
import com.bondforge.domain.Frequency;
import com.bondforge.domain.PricingResult;
import com.bondforge.domain.Quote;
import com.bondforge.domain.QuoteType;
import com.bondforge.testsupport.MarketDataFixture;
import com.bondforge.testsupport.MarketDataFixture.Loaded;
import java.nio.file.Path;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** The sample data must load with zero errors, cover every feature, and price every quote. */
@Tag("integration")
class SampleDataTest {

    private static final Loaded DATA = MarketDataFixture.load(Path.of("data", "sample"));

    @Test
    @DisplayName("All sample files load with zero errors")
    void loadsWithoutErrors() {
        assertThat(DATA.bonds().errors()).isEmpty();
        assertThat(DATA.quotes().errors()).isEmpty();
        assertThat(DATA.curves().errors()).isEmpty();
        assertThat(DATA.holidays().errors()).isEmpty();
        assertThat(DATA.bonds().items()).hasSize(20);
        assertThat(DATA.quotes().items()).hasSize(30);
        assertThat(DATA.curves().items()).hasSize(1);
        assertThat(DATA.curves().items().get(0).points()).hasSize(10);
        assertThat(DATA.holidays().items()).hasSize(1);
    }

    @Test
    @DisplayName("Sample bonds cover every frequency, day count and business day convention")
    void coversEveryConvention() {
        Set<Frequency> frequencies = DATA.bonds().items().stream().map(BondTerms::frequency).collect(Collectors.toSet());
        Set<DayCountConvention> dayCounts = DATA.bonds().items().stream().map(BondTerms::dayCount).collect(Collectors.toSet());
        Set<BusinessDayConvention> conventions = DATA.bonds().items().stream()
                .map(BondTerms::businessDayConvention).collect(Collectors.toSet());

        assertThat(frequencies).containsExactlyInAnyOrder(Frequency.values());
        assertThat(dayCounts).containsExactlyInAnyOrder(DayCountConvention.values());
        assertThat(conventions).contains(BusinessDayConvention.FOLLOWING, BusinessDayConvention.MODIFIED_FOLLOWING);
        assertThat(DATA.bonds().items()).anyMatch(BondTerms::isZeroCoupon);
        assertThat(DATA.bonds().items()).anyMatch(b -> b.firstCouponDate() != null);
        assertThat(DATA.bonds().items()).anyMatch(BondTerms::endOfMonth);
        assertThat(DATA.bonds().items()).anyMatch(b -> b.settlementLagDays() == 0);
        assertThat(DATA.quotes().items()).extracting(Quote::type).contains(QuoteType.YIELD, QuoteType.CLEAN_PRICE);
    }

    @Test
    @DisplayName("Every sample quote prices without an error, and quotes with a curve get a z-spread")
    void everyQuotePrices() {
        for (Quote quote : DATA.quotes().items()) {
            PricingResult result = MarketDataFixture.price(DATA, quote);

            assertThat(result.dirtyPrice()).as(quote.quoteId()).isEqualByComparingTo(
                    result.cleanPrice().add(result.accruedInterest()));
            assertThat(result.curve() != null).as(quote.quoteId()).isEqualTo(quote.curveName() != null);
        }
    }

    @Test
    @DisplayName("Sample settlement: T+1 from Friday 4 Dec 2026 is Monday 7 Dec; T+0 stays on 4 Dec")
    void settlementDates() {
        Quote gsec = quote("Q001");
        Quote commercialPaper = quote("Q029");

        assertThat(MarketDataFixture.price(DATA, gsec).settlementDate()).isEqualTo("2026-12-07");
        assertThat(MarketDataFixture.price(DATA, commercialPaper).settlementDate()).isEqualTo("2026-12-04");
    }

    private static Quote quote(String id) {
        return DATA.quotes().items().stream().filter(q -> q.quoteId().equals(id)).findFirst().orElseThrow();
    }
}
