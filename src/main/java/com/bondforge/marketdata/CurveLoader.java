package com.bondforge.marketdata;

import com.bondforge.curve.CurvePoint;
import com.bondforge.curve.YieldCurve;
import com.bondforge.error.BondForgeException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Loads {@code curves.csv}: one row per curve point. Rows with the same name and date form one
 * curve.
 *
 * <p>Points are sorted by tenor (row order does not matter), then the curve is validated as a
 * whole. A broken curve is reported once, at the line of its first row, and is not loaded. Other
 * curves still load.
 */
public final class CurveLoader {

    public static final Set<String> REQUIRED_COLUMNS = Set.of("curve_name", "curve_date", "tenor_years", "zero_rate");

    private CurveLoader() {
    }

    /** Rows collected for one curve before it is validated. */
    private record Group(String name, LocalDate date, int firstLine, List<CurvePoint> points) {
    }

    public static LoadResult<YieldCurve> load(Path path) {
        CsvFile file = CsvReader.read(path, REQUIRED_COLUMNS);
        List<LoadError> errors = new ArrayList<>(file.errors());
        Map<String, Group> groups = new LinkedHashMap<>();
        for (CsvRow row : file.rows()) {
            try {
                String name = row.required("curve_name");
                LocalDate date = Fields.date("curve_date", row.required("curve_date"));
                CurvePoint point = new CurvePoint(Fields.number("tenor_years", row.required("tenor_years")),
                        Fields.number("zero_rate", row.required("zero_rate")));
                groups.computeIfAbsent(name + "|" + date, key -> new Group(name, date, row.line(), new ArrayList<>()))
                        .points().add(point);
            } catch (BondForgeException e) {
                errors.add(new LoadError(file.name(), row.line(), e.getMessage()));
            }
        }
        List<YieldCurve> curves = new ArrayList<>();
        for (Group group : groups.values()) {
            try {
                List<CurvePoint> sorted = new ArrayList<>(group.points());
                sorted.sort(Comparator.comparingDouble(CurvePoint::tenorYears));
                curves.add(new YieldCurve(group.name(), group.date(), sorted));
            } catch (BondForgeException e) {
                errors.add(new LoadError(file.name(), group.firstLine(),
                        "curve on " + group.date() + " not loaded: " + e.getMessage()));
            }
        }
        return new LoadResult<>(curves, errors);
    }
}
