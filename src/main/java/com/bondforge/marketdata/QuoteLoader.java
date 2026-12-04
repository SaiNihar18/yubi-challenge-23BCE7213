package com.bondforge.marketdata;

import com.bondforge.domain.Quote;
import com.bondforge.domain.QuoteType;
import com.bondforge.error.BondForgeException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Loads {@code quotes.csv}: one row per price or yield to evaluate. {@code curve_name} is optional.
 * A repeated {@code quote_id} is an error.
 */
public final class QuoteLoader {

    public static final Set<String> REQUIRED_COLUMNS = Set.of("quote_id", "bond_id", "trade_date", "quote_type", "value");

    private QuoteLoader() {
    }

    public static LoadResult<Quote> load(Path path) {
        CsvFile file = CsvReader.read(path, REQUIRED_COLUMNS);
        List<Quote> quotes = new ArrayList<>();
        List<LoadError> errors = new ArrayList<>(file.errors());
        Set<String> seenIds = new HashSet<>();
        for (CsvRow row : file.rows()) {
            try {
                Quote quote = parse(row);
                if (!seenIds.add(quote.quoteId())) {
                    errors.add(new LoadError(file.name(), row.line(), "duplicate quote_id " + quote.quoteId()));
                    continue;
                }
                quotes.add(quote);
            } catch (BondForgeException e) {
                errors.add(new LoadError(file.name(), row.line(), e.getMessage()));
            }
        }
        return new LoadResult<>(quotes, errors);
    }

    static Quote parse(CsvRow row) {
        return new Quote(
                row.required("quote_id"),
                row.required("bond_id"),
                Fields.date("trade_date", row.required("trade_date")),
                Fields.choice("quote_type", row.required("quote_type"), QuoteType.class),
                Fields.decimal("value", row.required("value")),
                row.optional("curve_name"));
    }
}
