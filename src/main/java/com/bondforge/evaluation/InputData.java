package com.bondforge.evaluation;

import com.bondforge.calendar.HolidayListCalendar;
import com.bondforge.curve.YieldCurve;
import com.bondforge.demand.DemandSeries;
import com.bondforge.domain.BondTerms;
import com.bondforge.domain.Quote;
import com.bondforge.marketdata.BondLoader;
import com.bondforge.marketdata.CurveLoader;
import com.bondforge.marketdata.DemandLoader;
import com.bondforge.marketdata.HolidayLoader;
import com.bondforge.marketdata.LoadError;
import com.bondforge.marketdata.LoadResult;
import com.bondforge.marketdata.QuoteLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Everything read from one data folder.
 *
 * <p>{@code bonds.csv} and {@code quotes.csv} are required. {@code curves.csv}, {@code holidays.csv}
 * and {@code demand.csv} are optional: a missing optional file is not an error.
 *
 * @param errors every bad row or file, with file and line
 */
public record InputData(
        List<BondTerms> bonds,
        List<Quote> quotes,
        List<YieldCurve> curves,
        List<HolidayListCalendar> holidays,
        List<DemandSeries> demand,
        List<LoadError> errors) {

    public InputData {
        bonds = List.copyOf(bonds);
        quotes = List.copyOf(quotes);
        curves = List.copyOf(curves);
        holidays = List.copyOf(holidays);
        demand = List.copyOf(demand);
        errors = List.copyOf(errors);
    }

    public static InputData load(Path folder) {
        List<LoadError> errors = new ArrayList<>();
        List<BondTerms> bonds = collect(BondLoader.load(folder.resolve("bonds.csv")), errors);
        List<Quote> quotes = collect(QuoteLoader.load(folder.resolve("quotes.csv")), errors);
        List<YieldCurve> curves = optional(folder.resolve("curves.csv"), CurveLoader::load, errors);
        List<HolidayListCalendar> holidays = optional(folder.resolve("holidays.csv"), HolidayLoader::load, errors);
        List<DemandSeries> demand = optional(folder.resolve("demand.csv"), DemandLoader::load, errors);
        return new InputData(bonds, quotes, curves, holidays, demand, errors);
    }

    /** False when there is nothing that could be priced: no bonds or no quotes loaded at all. */
    public boolean canEvaluate() {
        return !bonds.isEmpty() && !quotes.isEmpty();
    }

    private static <T> List<T> collect(LoadResult<T> result, List<LoadError> errors) {
        errors.addAll(result.errors());
        return result.items();
    }

    private static <T> List<T> optional(Path file, Function<Path, LoadResult<T>> loader, List<LoadError> errors) {
        return Files.exists(file) ? collect(loader.apply(file), errors) : List.of();
    }
}
