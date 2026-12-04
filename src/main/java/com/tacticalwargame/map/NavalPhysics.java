package com.tacticalwargame.map;

/**
 * 舰船移动 / 弹道 / 视线的地形裁决。
 * 全部基于 {@link GeometryUtil}，不依赖 Minecraft 类，便于单独测试。
 */
public final class NavalPhysics {

    private NavalPhysics() {
    }

    /**
     * 舰船能否从 (fromX,fromY) 移动到 (toX,toY)：
     * 目标点不能在岛屿内，且航迹不能穿过岛屿边缘。
     */
    public static boolean canSailTo(MapConfig map, double fromX, double fromY, double toX, double toY) {
        if (map == null) {
            return false;
        }
        if (!map.isInsideWorld(toX, toY)) {
            return false;
        }
        if (MapGeometry.isPointInAnyIsland(map, toX, toY)) {
            return false;
        }
        return !MapGeometry.doesLineHitAnyIsland(map, fromX, fromY, toX, toY);
    }

    /** 弹道（炮弹 / 鱼雷）是否被岛屿阻挡。 */
    public static boolean isTrajectoryBlocked(MapConfig map, double fromX, double fromY, double toX, double toY) {
        return MapGeometry.doesLineHitAnyIsland(map, fromX, fromY, toX, toY);
    }

    /** 视线是否被岛屿遮挡。 */
    public static boolean isLineOfSightBlocked(MapConfig map, double fromX, double fromY, double toX, double toY) {
        return MapGeometry.doesLineHitAnyIsland(map, fromX, fromY, toX, toY);
    }

    /** 该坐标是陆地还是海面。 */
    public static boolean isLand(MapConfig map, double x, double y) {
        return MapGeometry.isPointInAnyIsland(map, x, y);
    }
}
