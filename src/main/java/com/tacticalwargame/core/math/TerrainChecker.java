package com.tacticalwargame.core.math;

/**
 * 地形查询回调（core 层只认坐标，不接触地图配置或游戏世界对象）。
 *
 * <p>由适配层实现：可以查岛屿多边形、方块碰撞、世界边界等。</p>
 */
@FunctionalInterface
public interface TerrainChecker {

    /** 目标点是否可到达（通常 = 在海域内且不在岛上）。 */
    boolean canMoveTo(double x, double y);

    /**
     * 可选：起点到终点的连线是否穿过地形。
     * 默认返回 false，只有需要防 tunneling 的适配层才重写。
     */
    default boolean lineIntersectsTerrain(double startX, double startY, double endX, double endY) {
        return false;
    }
}
