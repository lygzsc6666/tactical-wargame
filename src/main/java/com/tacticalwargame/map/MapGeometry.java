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

    /** 炮弹落点是否命中某艘舰船（实体 → SimplePose 的适配）。 */
    public static boolean isPointHitShip(double x, double y, Ship ship) {
        if (ship == null) {
            return false;
        }
        SimplePose pose = new SimplePose(ship.getPosX(), ship.getPosY(),
                ship.getHeading(), ship.getSpeed());
        return GeometryUtil.isPointHitShip(new SimplePoint(x, y), pose,
                ship.getHullLength(), GeometryUtil.SHIP_BEAM_HALF);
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
