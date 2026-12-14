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

    /** 实际舰宽 + 艏艉收窄的轮廓判定。 */
    private static boolean isPointInHull(double x, double y, Ship ship) {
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
