package com.tacticalwargame.core.math;

/**
 * 纯数学层的位姿：位置 + 航向（0° = 正北 / -Y，90° = 正东 / +X）+ 速度。
 * 本包禁止依赖游戏客户端/服务端与实体类型（零外部依赖）。
 */
public record SimplePose(double x, double y, double heading, double speed) {

    public SimplePose {
        heading = normalizeAngle(heading);
    }

    public SimplePoint position() {
        return new SimplePoint(this.x, this.y);
    }

    /** 前进方向单位向量：(sin h, -cos h)。 */
    public double forwardX() {
        return Math.sin(Math.toRadians(this.heading));
    }

    public double forwardY() {
        return -Math.cos(Math.toRadians(this.heading));
    }

    public static double normalizeAngle(double angle) {
        double a = angle % 360.0D;
        if (a > 180.0D) {
            a -= 360.0D;
        }
        if (a <= -180.0D) {
            a += 360.0D;
        }
        return a;
    }
}
