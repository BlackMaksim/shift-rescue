package com.shiftrescue.repair;

public record SearchLimits(long maxNodes, long maxNanos) {
    public static final SearchLimits DEFAULT = new SearchLimits(50_000, 250_000_000L);

    public SearchLimits {
        if (maxNodes < 0 || maxNanos < 0) {
            throw new IllegalArgumentException("Search limits must be nonnegative.");
        }
    }
}
