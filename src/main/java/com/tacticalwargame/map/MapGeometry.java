package com.tacticalwargame.map;

import com.tacticalwargame.core.math.SimplePoint;
import com.tacticalwargame.core.math.SimplePose;
import com.tacticalwargame.ship.Ship;

import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.List;

/**
 * 适配层：把 MapConfig 的岛屿与 Ship 实体转成纯数学层的 POJO，
 * 再调用 {@link GeometryUtil}。这里允许依赖实体，数学层不允许。
 */
public final class MapGeometry {

    private MapGeometry() {
    }

    /** 点是否在任意岛屿内。 */
    public static boolean isPointInAnyIsland(MapConfig map, double x, double y) {
        if (map == null) {
            return false;
        }
        for (IslandData island : map.getIslands()) {
            if (GeometryUtil.isPointInPolygon(x, y, toPoints(island))) {
                return true;
            }
        }
        return false;
    }

    /** 线段是否穿过任意岛屿。 */
    public static boolean doesLineHitAnyIsland(MapConfig map, double x1, double y1, double x2, double y2) {
        if (map == null) {
            return false;
        }
        for (IslandData island : map.getIslands()) {
            if (GeometryUtil.doesLineIntersectPolygon(x1, y1, x2, y2, toPoints(island))) {
                return true;
            }
        }
        return false;
    }

    /**
     * 沿弹道求进入舰体的点。
     * 返回 {x, y, isDeck}；飞过舰体（过高）或未经过舰体返回 null。
     */
    public static double[] findEntry(double sx, double sy, double ix, double iy,
                                     double fallAngleDeg, Ship ship) {
        double dx = ix - sx;
        double dy = iy - sy;
        double dist = Math.hypot(dx, dy);
        if (dist < 0.5D) {
            return null;
        }
        int steps = Math.max(1, (int) Math.ceil(dist / 2.0D));
        double ex = Double.NaN;
        double ey = Double.NaN;
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / (double) steps;
            double px = sx + dx * t;
            double py = sy + dy * t;
            if (isPointInHull(px, py, ship)) {
                ex = px;
                ey = py;
                break;
            }
        }
        if (Double.isNaN(ex)) {
            return null;
        }
        double toImpact = Math.hypot(ix - ex, iy - ey);
        double tan = Math.tan(Math.toRadians(Math.max(0.0D, Math.min(89.0D, fallAngleDeg))));
        double heightAtEntry = toImpact * tan;
        double deck = ship.getDeckHeight();
        if (heightAtEntry > deck) {
            if (isPointInHull(ix, iy, ship) && tan > 0.02D) {
                double back = deck / tan;
                double frac = Math.min(1.0D, back / Math.max(0.5D, dist));
                double bx = ix - dx * frac;
                double by = iy - dy * frac;
                return new double[]{bx, by, 1.0D, deck};
            }
            return null;
        }
        return new double[]{ex, ey, 0.0D, heightAtEntry};
    }

    /** 从入舰点沿水平弹道方向在舰体内走过的距离（米）。 */
    public static double pathThroughHull(Ship ship, double x, double y,
                                         double dirX, double dirY) {
        double step = 1.0D;
        for (int i = 1; i <= 600; i++) {
            double d = i * step;
            if (!isPointInHull(x + dirX * d, y + dirY * d, ship)) {
                return d;
            }
        }
        return 600.0D;
    }

    /** 实际舰宽 + 艏艉收窄的轮廓判定。 */
    public static boolean isPointInHull(double x, double y, Ship ship) {
        double len = Math.max(1.0D, ship.getHullLength());
        double beam = ship.getBeamWidth();
        double rad = Math.toRadians(ship.getHeading());
        double fx = Math.sin(rad);
        double fy = -Math.cos(rad);
        double bx = Math.cos(rad);
        double by = Math.sin(rad);
        double dx = x - ship.getPosX();
        double dy = y - ship.getPosY();
        double along = dx * fx + dy * fy;
        double lateral = Math.abs(dx * bx + dy * by);
        double[][] hull = ship.getHullPolygon();
        if (hull != null && hull.length >= 3) {
            double xNorm = along / len + 0.5D;
            double yNorm = lateral / len;
            boolean inside = false;
            for (int i = 0, j = hull.length - 1; i < hull.length; j = i++) {
                double xi = hull[i][0], yi = hull[i][1];
                double xj = hull[j][0], yj = hull[j][1];
                boolean crosses = ((yi > yNorm) != (yj > yNorm))
                        && (xNorm < (xj - xi) * (yNorm - yi) / (yj - yi) + xi);
                if (crosses) {
                    inside = !inside;
                }
            }
            return inside;
        }
        if (Math.abs(along) > len * 0.5D) {
            return false;
        }
        double t = Math.abs(along) / (len * 0.5D);
        // 艏艉各 25% 长度内线性收窄到 15% 宽度
        double factor = t < 0.75D ? 1.0D
                : Math.max(0.15D, 1.0D - (t - 0.75D) / 0.25D * 0.85D);
        return lateral <= beam * 0.5D * factor;
    }

    /** 炮弹落点是否命中某艘舰船（实体 → SimplePose 的适配）。 */
    public static boolean isPointHitShip(double x, double y, Ship ship) {
        if (ship == null) {
            return false;
        }
        return isPointInHull(x, y, ship);
    }

    /** 岛屿顶点 → 纯数学点列表。 */
    public static List<SimplePoint> toPoints(IslandData island) {
        List<SimplePoint> out = new ArrayList<>();
        if (island == null) {
            return out;
        }
        for (Point2D.Double point : island.getPoints()) {
            out.add(new SimplePoint(point.x, point.y));
        }
        return out;
    }
}
