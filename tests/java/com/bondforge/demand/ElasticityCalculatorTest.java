package com.bondforge.demand;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.bondforge.error.BondForgeException;
import com.bondforge.error.ErrorCode;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class ElasticityCalculatorTest {

    /** Points exactly on Q = scale x P^exponent. */
    private static List<DemandPoint> powerLaw(double scale, double exponent, double... prices) {
        List<DemandPoint> points = new ArrayList<>();
        for (double price : prices) {
            points.add(new DemandPoint(new BigDecimal(price), new BigDecimal(scale * StrictMath.pow(price, exponent))));
        }
        return points;
    }

    private static DemandPoint point(String price, String quantity) {
        return new DemandPoint(new BigDecimal(price), new BigDecimal(quantity));
    }

    @Test
    @Tag("invariant")
    @DisplayName("Worked example 10 and invariant 13: data from Q = 1000 x P^-2.5 gives b = -2.5 and R^2 = 1")
    void perfectPowerLaw() {
        for (double[] prices : new double[][] {{1, 2, 4, 8}, {96, 98, 100, 102, 104}}) {
            ElasticityResult result = ElasticityCalculator.calculate(powerLaw(1000, -2.5, prices), null);

            assertThat(result.slope()).isCloseTo(-2.5, within(1e-12));
            assertThat(result.intercept()).isCloseTo(StrictMath.log(1000), within(1e-10));
            assertThat(result.elasticity()).isEqualByComparingTo("-2.5");
            assertThat(result.rSquared()).isEqualByComparingTo("1");
            assertThat(result.classification()).isEqualTo(DemandClass.ELASTIC);
            assertThat(result.warnings()).isEmpty();
            assertThat(result.clearingPrice()).isNull();
        }
    }

    @Test
    @DisplayName("Arc elasticity by hand: price 99 to 101 with quantity 1100 to 900 is -10")
    void arcByHand() {
        ElasticityResult result = ElasticityCalculator.calculate(
                List.of(point("101", "900"), point("99", "1100"), point("103", "800")), null);

        // (-200 / 1000) / (2 / 100) = -10; then (-100 / 850) / (2 / 102) = -6
        assertThat(result.arcElasticities()).hasSize(2);
        assertThat(result.arcElasticities().get(0).elasticity()).isEqualByComparingTo("-10");
        assertThat(result.arcElasticities().get(0).lowerPrice()).isEqualByComparingTo("99");
        assertThat(result.arcElasticities().get(1).elasticity()).isEqualByComparingTo("-6");
    }

    @Test
    @DisplayName("Bids at the same price are averaged before the arc elasticity")
    void arcAveragesSamePrice() {
        ElasticityResult result = ElasticityCalculator.calculate(
                List.of(point("99", "1000"), point("99", "1200"), point("101", "900")), null);

        assertThat(result.arcElasticities()).singleElement()
                .satisfies(arc -> assertThat(arc.elasticity()).isEqualByComparingTo("-10"));
        assertThat(result.observations()).isEqualTo(3);
    }

    @Test
    @DisplayName("Prices that differ only beyond double precision are treated as one price, not divided by zero")
    void arcPricesEqualAsDoubles() {
        ElasticityResult result = ElasticityCalculator.calculate(
                List.of(point("99", "1100"), point("101", "900"), point("101.00000000000000000001", "900")), null);

        assertThat(result.arcElasticities()).singleElement()
                .satisfies(arc -> assertThat(arc.elasticity()).isEqualByComparingTo("-10"));
    }

    @Test
    @DisplayName("Clearing price and predicted demand: Q = 1000 x P^-2.5 and size 31.25 clears at price 4")
    void clearingAndPrediction() {
        List<DemandPoint> points = powerLaw(1000, -2.5, 1, 2, 8);

        ElasticityResult result = ElasticityCalculator.calculate(points, new BigDecimal("31.25"));

        assertThat(result.clearingPrice()).isEqualByComparingTo("4.000000");
        assertThat(result.predictedQuantity(new BigDecimal("4"))).isEqualByComparingTo("31.250000");
        assertThat(result.warnings()).isEmpty();
    }

    @Test
    @DisplayName("A clearing price outside the observed prices is marked as an extrapolation")
    void clearingExtrapolation() {
        ElasticityResult result = ElasticityCalculator.calculate(powerLaw(1000, -2.5, 1, 2, 4),
                new BigDecimal("1"));

        assertThat(result.clearingPrice()).isGreaterThan(new BigDecimal("4"));
        assertThat(result.warnings()).singleElement().asString().contains("extrapolation");
    }

    @Test
    @DisplayName("Rising demand gives a warning, not an error")
    void positiveSlopeWarns() {
        ElasticityResult result = ElasticityCalculator.calculate(powerLaw(10, 1.5, 98, 99, 100), null);

        assertThat(result.elasticity()).isEqualByComparingTo("1.5");
        assertThat(result.warnings()).singleElement().asString().contains("rises with price");
    }

    @Test
    @DisplayName("Classification: |b| below 1 is inelastic, exactly 1 is unit elastic")
    void classification() {
        assertThat(ElasticityCalculator.calculate(powerLaw(1000, -0.5, 1, 2, 4), null).classification())
                .isEqualTo(DemandClass.INELASTIC);
        assertThat(ElasticityCalculator.calculate(
                List.of(point("1", "1000"), point("2", "500"), point("4", "250")), null).classification())
                .isEqualTo(DemandClass.UNIT_ELASTIC);
    }

    @Test
    @DisplayName("Flat demand: elasticity 0, R^2 1, inelastic, and no clearing price")
    void flatDemand() {
        ElasticityResult result = ElasticityCalculator.calculate(
                List.of(point("98", "500"), point("99", "500"), point("100", "500")), new BigDecimal("500"));

        assertThat(result.elasticity()).isEqualByComparingTo("0");
        assertThat(result.rSquared()).isEqualByComparingTo("1");
        assertThat(result.classification()).isEqualTo(DemandClass.INELASTIC);
        assertThat(result.clearingPrice()).isNull();
        assertThat(result.warnings()).singleElement().asString().contains("no clearing price");
    }

    @Test
    @DisplayName("Noisy data matches the textbook least squares formula and has R^2 below 1")
    void noisyDataMatchesTextbookFormula() {
        List<DemandPoint> points = List.of(point("99", "6100"), point("99.5", "5500"), point("100", "5080"),
                point("100.5", "4520"), point("101", "4150"), point("101.5", "3660"));
        double n = points.size();
        double sx = 0;
        double sy = 0;
        double sxx = 0;
        double sxy = 0;
        for (DemandPoint p : points) {
            double x = Math.log(p.price().doubleValue());
            double y = Math.log(p.quantity().doubleValue());
            sx += x;
            sy += y;
            sxx += x * x;
            sxy += x * y;
        }

        ElasticityResult result = ElasticityCalculator.calculate(points, null);

        assertThat(result.slope()).isCloseTo((n * sxy - sx * sy) / (n * sxx - sx * sx), within(1e-6));
        assertThat(result.rSquared()).isBetween(new BigDecimal("0.99"), new BigDecimal("0.999999"));
    }

    @Test
    @DisplayName("The order of the observations does not change the result")
    void orderDoesNotMatter() {
        List<DemandPoint> points = new ArrayList<>(powerLaw(1000, -2.2, 96, 97.3, 99, 100.1, 102, 104));
        ElasticityResult expected = ElasticityCalculator.calculate(points, new BigDecimal("0.05"));
        Random random = new Random(20261206L);

        for (int i = 0; i < 20; i++) {
            Collections.shuffle(points, random);
            assertThat(ElasticityCalculator.calculate(points, new BigDecimal("0.05"))).isEqualTo(expected);
        }
    }

    @Test
    @DisplayName("Too few points, a single price, or a bad issue size give INVALID_DEMAND_DATA")
    void invalidInput() {
        List<DemandPoint> good = powerLaw(1000, -2, 1, 2, 3);
        assertInvalid(() -> ElasticityCalculator.calculate(null, null), "at least 3");
        assertInvalid(() -> ElasticityCalculator.calculate(good.subList(0, 2), null), "at least 3");
        assertInvalid(() -> ElasticityCalculator.calculate(
                List.of(point("100", "1"), point("100.0", "2"), point("100.00", "3")), null), "2 different prices");
        assertInvalid(() -> ElasticityCalculator.calculate(good, BigDecimal.ZERO), "issue size");
        assertInvalid(() -> ElasticityCalculator.calculate(good, new BigDecimal("-1")), "issue size");
    }

    @Test
    @DisplayName("Zero, negative, missing or unrepresentable price or quantity gives INVALID_DEMAND_DATA")
    void invalidPoint() {
        assertInvalid(() -> point("0", "1"), "price must be");
        assertInvalid(() -> point("-1", "1"), "price must be");
        assertInvalid(() -> point("1", "0"), "quantity must be");
        assertInvalid(() -> new DemandPoint(null, BigDecimal.ONE), "price must be");
        assertInvalid(() -> point("1e400", "1"), "price must be");
        assertInvalid(() -> point("1", "1e-400"), "quantity must be");
    }

    @Test
    @DisplayName("Predicted demand rejects a price of 0 or less")
    void predictionInput() {
        ElasticityResult result = ElasticityCalculator.calculate(powerLaw(1000, -2, 1, 2, 3), null);

        assertInvalid(() -> result.predictedQuantity(BigDecimal.ZERO), "greater than 0");
        assertInvalid(() -> result.predictedQuantity(null), "greater than 0");
    }

    private static void assertInvalid(ThrowingCallable call, String messagePart) {
        assertThatThrownBy(call)
                .isInstanceOf(BondForgeException.class)
                .hasMessageContaining(messagePart)
                .extracting(e -> ((BondForgeException) e).code())
                .isEqualTo(ErrorCode.INVALID_DEMAND_DATA);
    }
}
