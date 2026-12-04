package com.bondforge.demand;

import static com.bondforge.testsupport.Pricing.ENGINE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bondforge.calendar.CalendarRegistry;
import com.bondforge.domain.BondTerms;
import com.bondforge.domain.Schedule;
import com.bondforge.error.BondForgeException;
import com.bondforge.error.ErrorCode;
import com.bondforge.marketdata.LoadError;
import com.bondforge.schedule.ScheduleGenerator;
import com.bondforge.testsupport.MarketDataFixture;
import com.bondforge.testsupport.MarketDataFixture.Loaded;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** The sample and edge-case demand files, and the yield view of demand. */
@Tag("integration")
class DemandDataTest {

    private static final Loaded SAMPLE = MarketDataFixture.load(Path.of("data", "sample"));
    private static final Loaded EDGE = MarketDataFixture.load(Path.of("data", "edge_cases"));

    @Test
    @DisplayName("Sample demand loads: 3 bonds with 6 points each, each bond exists")
    void sampleLoads() {
        assertThat(SAMPLE.demand().errors()).isEmpty();
        assertThat(SAMPLE.demand().items()).hasSize(3).allSatisfy(series -> {
            assertThat(series.points()).hasSize(6);
            assertThat(series.issueSize()).isNotNull();
            assertThat(SAMPLE.bonds().items()).extracting(BondTerms::bondId).contains(series.bondId());
        });
    }

    @Test
    @DisplayName("Sample demand is downward sloping, fits well, and clears inside the observed prices")
    void sampleResultsLookSensible() {
        for (DemandSeries series : SAMPLE.demand().items()) {
            ElasticityResult result = ElasticityCalculator.calculate(series.points(), series.issueSize());

            assertThat(result.elasticity()).as(series.bondId()).isNegative();
            assertThat(result.rSquared()).as(series.bondId()).isGreaterThan(new BigDecimal("0.98"));
            assertThat(result.classification()).isEqualTo(DemandClass.ELASTIC);
            assertThat(result.arcElasticities()).hasSize(5);
            assertThat(result.warnings()).as(series.bondId()).isEmpty();
            assertThat(result.predictedQuantity(result.clearingPrice()).doubleValue())
                    .isCloseTo(series.issueSize().doubleValue(), org.assertj.core.api.Assertions.within(0.01));
        }
    }

    @Test
    @DisplayName("Yield view: lower price means higher yield, for the sample G-Sec")
    void yieldView() {
        DemandSeries series = SAMPLE.demand().items().get(0);
        BondTerms bond = SAMPLE.bonds().items().stream().filter(b -> b.bondId().equals(series.bondId()))
                .findFirst().orElseThrow();
        Schedule schedule = ScheduleGenerator.generate(bond,
                CalendarRegistry.of(SAMPLE.holidays().items()).get(bond.calendarId()));

        List<YieldDemandPoint> view = DemandYieldView.of(ENGINE, schedule, LocalDate.of(2026, 12, 7), series.points());

        assertThat(view).hasSize(6);
        for (int i = 1; i < view.size(); i++) {
            assertThat(view.get(i).price()).isGreaterThan(view.get(i - 1).price());
            assertThat(view.get(i).yield()).isLessThan(view.get(i - 1).yield());
        }
    }

    @Test
    @DisplayName("Bad demand rows are reported with file and line")
    void edgeLoadErrors() {
        assertThat(EDGE.demand().errors()).extracting(LoadError::toString).containsExactly(
                "demand.csv:10: quantity must be a number greater than 0, got -5",
                "demand.csv:11: column price: 'abc' is not a number",
                "demand.csv:13: column issue_size: 600 differs from 500 on an earlier row for the same bond");
    }

    @Test
    @DisplayName("Bad demand series fail with INVALID_DEMAND_DATA; rising demand only warns")
    void edgeSeries() {
        assertThat(ElasticityCalculator.calculate(series("EDGE-RISING").points(), series("EDGE-RISING").issueSize())
                .warnings()).anyMatch(w -> w.contains("rises with price"));
        for (String bondId : new String[] {"EDGE-TWO-POINTS", "EDGE-ONE-PRICE", "EDGE-BAD"}) {
            assertThatThrownBy(() -> ElasticityCalculator.calculate(series(bondId).points(), null))
                    .as(bondId)
                    .isInstanceOf(BondForgeException.class)
                    .extracting(e -> ((BondForgeException) e).code())
                    .isEqualTo(ErrorCode.INVALID_DEMAND_DATA);
        }
    }

    private static DemandSeries series(String bondId) {
        return EDGE.demand().items().stream().filter(s -> s.bondId().equals(bondId)).findFirst().orElseThrow();
    }
}
