package com.bondforge.marketdata;

/**
 * One problem found while loading an input file, with its location.
 *
 * <p>Printed as {@code file:line: message}, the format editors and build tools use, so a reader
 * can jump straight to the bad row.
 *
 * @param file    file name, for example {@code bonds.csv}
 * @param line    1-based line number in the file
 * @param message what is wrong
 */
public record LoadError(String file, int line, String message) {

    @Override
    public String toString() {
        return file + ":" + line + ": " + message;
    }
}
