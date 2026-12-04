package com.tacticalwargame.map;

import com.tacticalwargame.core.math.GeometryMath;
import com.tacticalwargame.core.math.SimplePoint;
import com.tacticalwargame.core.math.SimplePose;

import java.util.List;

/**
 * 几何门面（纯 Java）：只接受 {@link SimplePoint} / {@link SimplePose} 与原始 double。
 * 岛屿、实体的适配在 {@link MapGeometry}，本类不 import 任何 MC 或实体类型。
 */
public final class GeometryUtil {

    public static final double SHIP_BEAM_HALF = GeometryMath.SHIP_BEAM_HALF;

    private GeometryUtil() {
    }

    public static boolean isPointInPolygon(double x, double y, List<SimplePoint> polygon) {
        return GeometryMath.isPointInPolygon(x, y, polygon);
    }

    public static boolean doesLineIntersectPolygon(double x1, double y1, double x2, double y2,
                                                   List<SimplePoint> polygon) {
        return GeometryMath.doesLineIntersectPolygon(x1, y1, x2, y2, polygon);
    }

    /** 长条形命中：落点 + 舰船位姿 + 舰长 + 半宽。 */
    public static boolean isPointHitShip(SimplePoint impact, SimplePose ship,
                                         double hullLength, double beamHalf) {
        return GeometryMath.isPointHitShip(impact, ship, hullLength, beamHalf);
    }

    public static double distanceToSegment(double px, double py,
                                           double ax, double ay, double bx, double by) {
        return GeometryMath.distanceToSegment(px, py, ax, ay, bx, by);
    }

    public static boolean segmentsIntersect(double ax, double ay, double bx, double by,
                                            double cx, double cy, double dx, double dy) {
        return GeometryMath.segmentsIntersect(ax, ay, bx, by, cx, cy, dx, dy);
    }

    public static boolean isPointOnSegment(double px, double py,
                                           double ax, double ay, double bx, double by) {
        return GeometryMath.isPointOnSegment(px, py, ax, ay, bx, by);
    }
}
