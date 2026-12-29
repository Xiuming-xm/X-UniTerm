package com.xiuming.xuniterm.api.model;

import java.util.ArrayList;
import java.util.List;

public final class RelocationPath {
    public record Point(double x, double y, double z) {
        public double distanceTo(Point o) {
            final double dx = x - o.x, dy = y - o.y, dz = z - o.z;
            return Math.sqrt(dx * dx + dy * dy + dz * dz);
        }
    }

    private RelocationPath() {}

    public static List<Point> plan(Point origin, Point target, double maxStep) {
        final List<Point> out = new ArrayList<>();
        if (origin == null || target == null) return out;
        final double d = origin.distanceTo(target);
        if (d < 1.0e-6 || maxStep <= 0.0) return out;
        final int steps = (int) Math.ceil(d / maxStep);
        for (int i = 1; i <= steps; i++) {
            final double t = (double) i / (double) steps;
            out.add(new Point(origin.x() + (target.x() - origin.x()) * t,
                    origin.y() + (target.y() - origin.y()) * t,
                    origin.z() + (target.z() - origin.z()) * t));
        }
        return out;
    }

    public static List<Point> back(Point origin, List<Point> outbound) {
        final List<Point> out = new ArrayList<>();
        if (outbound != null) {
            for (int i = outbound.size() - 2; i >= 0; i--) out.add(outbound.get(i));
        }
        if (origin != null) out.add(origin);
        return out;
    }
}
