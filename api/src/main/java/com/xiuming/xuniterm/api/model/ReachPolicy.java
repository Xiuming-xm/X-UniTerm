package com.xiuming.xuniterm.api.model;

public final class ReachPolicy {
    public static final double DEFAULT_RANGE = 5.5;
    public static final double NORMAL_MAX = 6.0;
    public static final double BYPASS_MAX = 50.0;

    private ReachPolicy() {}

    public static double effectiveRange(double configured, boolean bypassMode) {

        if (bypassMode) return BYPASS_MAX;
        if (Double.isNaN(configured) || Double.isInfinite(configured) || configured <= 0.0) {
            return Math.min(DEFAULT_RANGE, NORMAL_MAX);
        }
        return Math.min(configured, NORMAL_MAX);
    }

    public static boolean isReachable(double distance, double configured, boolean bypassMode) {
        if (Double.isNaN(distance) || Double.isInfinite(distance) || distance < 0.0) return false;
        return distance <= effectiveRange(configured, bypassMode) + 1.0e-6;
    }

    public static boolean matchesFilter(ReachFilter filter, boolean reachable) {
        if (filter == null) return true;
        return switch (filter) {
            case ALL -> true;
            case REACHABLE_ONLY -> reachable;
            case UNREACHABLE_ONLY -> !reachable;
        };
    }
}
