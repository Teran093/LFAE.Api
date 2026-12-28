package com.lfae.api.utils;

import java.math.BigDecimal;

/** Small helpers for the exact decimals that forms send. */
public final class Numbers {

    private Numbers() {
    }

    /** Whether both are the same number, or both null. equals() says 38.7 and the stored 38.700000 are different. */
    public static boolean isSame(BigDecimal one, BigDecimal other) {
        if (one == null || other == null) {
            return one == other;
        }
        return one.compareTo(other) == 0;
    }
}
