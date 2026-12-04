package com.bondforge.marketdata;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.bondforge.domain.BondTerms;
import com.bondforge.domain.Quote;
import com.bondforge.error.BondForgeException;
import com.bondforge.error.ErrorCode;
import com.bondforge.testsupport.MarketDataFixture;
import com.bondforge.testsupport.MarketDataFixture.Loaded;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Every deliberate problem in data/edge_cases gives the expected, located error (see its README). */
@Tag("edge")
class EdgeCaseDataTest {

    private static final Loaded DATA = MarketDataFixture.load(Path.of("data", "edge_cases"));

    @Test
    @DisplayName("Bad bond rows are reported with file and line; good rows still load")
    void bondErrors() {
        assertThat(DATA.bonds().items()).extracting(BondTerms::bondId)
                .containsExactly("EDGE-OK", "EDGE-NO-CALENDAR");
        assertThat(messages(DATA.bonds())).containsExactly(
                "bonds.csv:3: couponRate must be at most 1, got 7.25: use a decimal, for example 0.0725 for 7.25%",
                "bonds.csv:4: column face_value: 'abc' is not a number",
                "bonds.csv:5: maturityDate 2025-01-15 must be after issueDate 2030-01-15",
                "bonds.csv:6: column day_count: 'ACT/999' must be one of [THIRTY_360_BOND_BASIS, THIRTY_E_360, "
                        + "ACT_360, ACT_365_FIXED, ACT_ACT_ICMA, ACT_ACT_ISDA]",
                "bonds.csv:7: quoted fields are not supported",
                "bonds.csv:8: duplicate bond_id EDGE-OK",
                "bonds.csv:9: expected 13 columns, found 5",
                "bonds.csv:10: firstCouponDate 2025-03-01 is not a coupon date counted back from maturity "
                        + "2030-01-15; the nearest coupon dates are 2025-01-15 and 2025-07-15");
    }

    @Test
    @DisplayName("Bad quote rows are reported with file and line")
    void quoteErrors() {
        assertThat(DATA.quotes().items()).hasSize(9);
        assertThat(messages(DATA.quotes())).containsExactly(
                "quotes.csv:7: column quote_type: 'MID' must be one of [CLEAN_PRICE, YIELD]",
                "quotes.csv:8: column value: 'seven' is not a number",
                "quotes.csv:13: column trade_date: '2026-02-30' is not a date in the form yyyy-mm-dd");
    }

    @Test
    @DisplayName("Broken curves are rejected at their first line; good and stale curves load")
    void curveErrors() {
        assertThat(DATA.curves().items()).extracting(c -> c.name()).containsExactly("EDGE-GOOD", "EDGE-STALE");
        List<String> messages = messages(DATA.curves());
        assertThat(messages).hasSize(3);
        assertThat(messages.get(0)).startsWith("curves.csv:7: ").contains("strictly increasing");
        assertThat(messages.get(1)).startsWith("curves.csv:10: ").contains("zero rate 6.5");
        assertThat(messages.get(2)).startsWith("curves.csv:12: ").contains("at least 2 points");
    }

    @Test
    @DisplayName("A holiday file without its date column is rejected as a whole")
    void holidayFileError() {
        assertThat(DATA.holidays().items()).isEmpty();
        assertThat(messages(DATA.holidays())).containsExactly("holidays.csv:1: missing required column date");
    }

    @Test
    @DisplayName("Each bad quote fails with its own error code; the good quote prices")
    void quotePricingErrors() {
        assertThat(MarketDataFixture.price(DATA, quote("E01-OK")).curve().zSpreadBps()).isNotNull();
        assertCode("E02-AFTER-MATURITY", ErrorCode.INVALID_SETTLEMENT);
        assertCode("E03-IMPOSSIBLE-PRICE", ErrorCode.YIELD_OUT_OF_RANGE);
        assertCode("E04-NEGATIVE-PRICE", ErrorCode.INVALID_PRICE);
        assertCode("E05-UNKNOWN-BOND", ErrorCode.NOT_FOUND);
        assertCode("E08-STALE-CURVE", ErrorCode.STALE_CURVE);
        assertCode("E09-BROKEN-CURVE", ErrorCode.NOT_FOUND);
        assertCode("E10-NO-CALENDAR", ErrorCode.NOT_FOUND);
        assertCode("E11-FUTURE-CURVE", ErrorCode.STALE_CURVE);
    }

    private static void assertCode(String quoteId, ErrorCode expected) {
        BondForgeException error = catchThrowableOfType(BondForgeException.class,
                () -> MarketDataFixture.price(DATA, quote(quoteId)));
        assertThat(error).as(quoteId).isNotNull();
        assertThat(error.code()).as(quoteId + ": " + error.getMessage()).isEqualTo(expected);
    }

    private static Quote quote(String id) {
        return DATA.quotes().items().stream().filter(q -> q.quoteId().equals(id)).findFirst().orElseThrow();
    }

    private static List<String> messages(LoadResult<?> result) {
        return result.errors().stream().map(LoadError::toString).toList();
    }
}
