package com.bondforge.marketdata;

import java.util.Comparator;
import java.util.List;

/**
 * What a loader returns: the rows that loaded, and an error for every row that did not.
 *
 * <p>A bad row never stops the others from loading. The caller decides what to do with the errors
 * (the evaluation run reports them).
 *
 * @param items  the loaded items, in file order
 * @param errors the problems, sorted by line number (the CSV reader and the loader find them in
 *               two passes, so they are sorted here)
 * @param <T>    type of item, for example {@code BondTerms}
 */
public record LoadResult<T>(List<T> items, List<LoadError> errors) {

    public LoadResult {
        items = List.copyOf(items);
        errors = errors.stream().sorted(Comparator.comparingInt(LoadError::line)).toList();
    }
}
