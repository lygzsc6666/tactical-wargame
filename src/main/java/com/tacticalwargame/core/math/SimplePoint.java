package com.tacticalwargame.core.math;

/**
 * 纯数学层的二维点（战场坐标，单位米）。
 * 本包禁止依赖游戏客户端/服务端与实体类型（零外部依赖）。
 */
public record SimplePoint(double x, double y) {

    public double distanceTo(SimplePoint other) {
        return Math.hypot(this.x - other.x(), this.y - other.y());
    }
}
