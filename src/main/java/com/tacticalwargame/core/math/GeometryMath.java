package com.tacticalwargame.core.math;

import java.util.List;

/**
 * 几何数学（纯 Java，无任何 MC / 实体依赖）。
 * 所有入参都是 {@link SimplePoint} / {@link SimplePose} 或原始 double。
 */
public final class GeometryMath {

    /** 舰体半宽（米）：落点到舰体中线的距离在此之内算命中。 */
    public static final double SHIP_BEAM_HALF = 15.0D;

    private GeometryMath() {
    }

    /** 点是否在多边形内（射线法）。 */
    public static boolean isPointInPolygon(double x, double y, List<SimplePoint> polygon) {
        if (polygon == null || polygon.size() < 3) {
            return false;
        }
        boolean inside = false;
        int count = polygon.size();
        for (int i = 0, j = count - 1; i < count; j = i++) {
            SimplePoint pi = polygon.get(i);
            SimplePoint pj = polygon.get(j);
            if (pi == null || pj == null) {
                continue;
            }
            // 点在边上也算命中
            if (isPointOnSegment(x, y, pj.x(), pj.y(), pi.x(), pi.y())) {
                return true;
            }
            boolean intersect = (pi.y() > y) != (pj.y() > y)
                    && x < (pj.x() - pi.x()) * (y - pi.y()) / (pj.y() - pi.y()) + pi.x();
            if (intersect) {
                inside = !inside;
            }
        }
        return inside;
    }

    /** 线段是否与多边形相交（含端点在内部）。 */
    public static boolean doesLineIntersectPolygon(double x1, double y1, double x2, double y2,
                                                   List<SimplePoint> polygon) {
        if (polygon == null || polygon.size() < 3) {
            return false;
        }
        if (isPointInPolygon(x1, y1, polygon) || isPointInPolygon(x2, y2, polygon)) {
            return true;
        }
        int count = polygon.size();
        for (int i = 0; i < count; i++) {
            SimplePoint a = polygon.get(i);
            SimplePoint b = polygon.get((i + 1) % count);
            if (a == null || b == null) {
                continue;
            }
            if (segmentsIntersect(x1, y1, x2, y2, a.x(), a.y(), b.x(), b.y())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 长条形命中：把舰船看作中心在 pose、沿 heading 延伸 {@code hullLength} 的线段，
     * 落点到该线段的最短距离 ≤ {@code beamHalf} 即命中。
     */
    public static boolean isPointHitShip(SimplePoint impact, SimplePose ship,
                                         double hullLength, double beamHalf) {
        if (impact == null || ship == null) {
            return false;
        }
        double rad = Math.toRadians(ship.heading());
        double halfLen = Math.max(0.0D, hullLength) * 0.5D;
        double fx = Math.sin(rad) * halfLen;
        double fy = -Math.cos(rad) * halfLen;
        return distanceToSegment(impact.x(), impact.y(),
                ship.x() - fx, ship.y() - fy, ship.x() + fx, ship.y() + fy) <= beamHalf;
    }

    /** 点到线段的最短距离。 */
    public static double distanceToSegment(double px, double py,
                                           double ax, double ay, double bx, double by) {
        double dx = bx - ax;
        double dy = by - ay;
        double lenSq = dx * dx + dy * dy;
        double t = lenSq <= 1.0E-12D ? 0.0D : ((px - ax) * dx + (py - ay) * dy) / lenSq;
        t = Math.max(0.0D, Math.min(1.0D, t));
        double qx = ax + dx * t;
        double qy = ay + dy * t;
        double ox = px - qx;
        double oy = py - qy;
        return Math.sqrt(ox * ox + oy * oy);
    }

    /** 两线段是否相交。 */
    public static boolean segmentsIntersect(double ax, double ay, double bx, double by,
                                            double cx, double cy, double dx, double dy) {
        double d1 = cross(cx, cy, dx, dy, ax, ay);
        double d2 = cross(cx, cy, dx, dy, bx, by);
        double d3 = cross(ax, ay, bx, by, cx, cy);
        double d4 = cross(ax, ay, bx, by, dx, dy);

        if (((d1 > 0 && d2 < 0) || (d1 < 0 && d2 > 0))
                && ((d3 > 0 && d4 < 0) || (d3 < 0 && d4 > 0))) {
            return true;
        }
        return (Math.abs(d1) < 1.0E-9D && isPointOnSegment(cx, cy, ax, ay, bx, by))
                || (Math.abs(d2) < 1.0E-9D && isPointOnSegment(dx, dy, ax, ay, bx, by))
                || (Math.abs(d3) < 1.0E-9D && isPointOnSegment(ax, ay, cx, cy, dx, dy))
                || (Math.abs(d4) < 1.0E-9D && isPointOnSegment(bx, by, cx, cy, dx, dy));
    }

    private static double cross(double ax, double ay, double bx, double by, double px, double py) {
        return (bx - ax) * (py - ay) - (by - ay) * (px - ax);
    }

    /** 点是否落在线段上（含端点）。 */
    public static boolean isPointOnSegment(double px, double py,
                                           double ax, double ay, double bx, double by) {
        double minX = Math.min(ax, bx) - 1.0E-9D;
        double maxX = Math.max(ax, bx) + 1.0E-9D;
        double minY = Math.min(ay, by) - 1.0E-9D;
        double maxY = Math.max(ay, by) + 1.0E-9D;
        if (px < minX || px > maxX || py < minY || py > maxY) {
            return false;
        }
        return Math.abs(cross(ax, ay, bx, by, px, py)) < 1.0E-9D;
    }
}
