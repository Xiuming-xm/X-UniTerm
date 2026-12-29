package com.xiuming.xuniterm.api.model;

public final class Saturated {
    private Saturated() {}

    public static long add(long a, long b) {
        if (a < 0 || b < 0) throw new IllegalArgumentException("negative count");
        long sum = a + b;
        if (sum < 0) return Long.MAX_VALUE;
        return sum;
    }
}
