package com.bondforge.marketdata;

import com.bondforge.demand.DemandPoint;
import com.bondforge.demand.DemandSeries;
import com.bondforge.error.BondForgeException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Loads {@code demand.csv}: one row per observed bid. Rows with the same {@code bond_id} form one
 * series.
 *
 * <p>The optional column {@code issue_size} is the quantity on offer, used for the clearing price.
 * It may be filled on any rows of a bond, but all filled values must be equal.
 *
 * <p>Whether a series has enough points to fit is checked later, by the elasticity calculation.
 */
public final class DemandLoader {

    public static final Set<String> REQUIRED_COLUMNS = Set.of("bond_id", "price", "quantity");

    private DemandLoader() {
    }

    /** Rows collected for one bond. */
    private static final class Group {
        private final List<DemandPoint> points = new ArrayList<>();
        private BigDecimal issueSize;
    }

    public static LoadResult<DemandSeries> load(Path path) {
        CsvFile file = CsvReader.read(path, REQUIRED_COLUMNS);
        List<LoadError> errors = new ArrayList<>(file.errors());
        Map<String, Group> groups = new LinkedHashMap<>();
        for (CsvRow row : file.rows()) {
            try {
                addRow(row, groups);
            } catch (BondForgeException e) {
                errors.add(new LoadError(file.name(), row.line(), e.getMessage()));
            }
        }
        List<DemandSeries> series = new ArrayList<>();
        groups.forEach((bondId, group) -> series.add(new DemandSeries(bondId, group.points, group.issueSize)));
        return new LoadResult<>(series, errors);
    }

    /** Adds one row to its group. Everything is checked before anything is stored. */
    private static void addRow(CsvRow row, Map<String, Group> groups) {
        String bondId = row.required("bond_id");
        DemandPoint point = new DemandPoint(Fields.decimal("price", row.required("price")),
                Fields.decimal("quantity", row.required("quantity")));
        String sizeText = row.optional("issue_size");
        BigDecimal issueSize = sizeText == null ? null : Fields.decimal("issue_size", sizeText);
        Group group = groups.get(bondId);
        checkIssueSize(group, issueSize);
        if (group == null) {
            group = new Group();
            groups.put(bondId, group);
        }
        group.points.add(point);
        if (issueSize != null) {
            group.issueSize = issueSize;
        }
    }

    private static void checkIssueSize(Group group, BigDecimal issueSize) {
        if (issueSize == null) {
            return;
        }
        if (issueSize.signum() <= 0) {
            throw Fields.invalid("column issue_size: must be greater than 0, got " + issueSize.toPlainString());
        }
        if (group != null && group.issueSize != null && group.issueSize.compareTo(issueSize) != 0) {
            throw Fields.invalid("column issue_size: " + issueSize.toPlainString() + " differs from "
                    + group.issueSize.toPlainString() + " on an earlier row for the same bond");
        }
    }
}
