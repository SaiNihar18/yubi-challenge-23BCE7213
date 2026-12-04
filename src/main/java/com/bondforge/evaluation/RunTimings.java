package com.bondforge.evaluation;

/** Wall-clock time of each part of a run, in nanoseconds. */
public record RunTimings(long loadNanos, long computeNanos, long databaseNanos, long writeNanos) {
}
