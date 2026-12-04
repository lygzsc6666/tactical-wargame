package com.tacticalwargame.core.math;

/**
 * 位移积分（纯 Java，零游戏依赖）：转向限速 → 加速/减速 → 地形裁决。
 *
 * <p>适配层传入当前位姿、目标航向/航速、物理参数和一个 {@link TerrainChecker}；
 * 这里只返回新的 {@link MotionResult}，不碰任何实体或世界对象。</p>
 */
public final class MotionMath {

    /** 低于这个速度视为静止。 */
    public static final double MIN_SPEED = 0.05D;
    /** 减速加速度相对加速的倍数（刹车比加速快）。 */
    private static final double BRAKE_FACTOR = 1.6D;

    private MotionMath() {
    }

    /**
     * @param current       当前位姿
     * @param targetHeading 目标航向（度，0 = 北 / -Y）
     * @param targetSpeed   目标航速（米/秒，负数按 0 处理）
     * @param maxTurnRate   最大角速度（度/秒）
     * @param acceleration  加速度（米/秒²）
     * @param dt            步长（秒）
     * @param checker       地形回调，可为 null（表示无碰撞）
     */
    public static MotionResult step(SimplePose current, double targetHeading, double targetSpeed,
                                   double maxTurnRate, double acceleration, double dt,
                                   TerrainChecker checker) {
        if (current == null || dt <= 0.0D) {
            return new MotionResult(current, false);
        }

        // 1) 航向平滑逼近：每 tick 最多转 maxTurnRate * dt
        double heading = turnTowards(current.heading(), targetHeading, maxTurnRate * dt);

        // 2) 速度平滑逼近
        double speed = approachSpeed(current.speed(), Math.max(0.0D, targetSpeed),
                Math.max(0.0D, acceleration) * dt);

        if (speed <= MIN_SPEED) {
            return new MotionResult(new SimplePose(current.x(), current.y(), heading, 0.0D), false);
        }

        // 3) 理论位移：前进向量 (sin r, -cos r)
        double rad = Math.toRadians(heading);
        double nextX = current.x() + Math.sin(rad) * speed * dt;
        double nextY = current.y() - Math.cos(rad) * speed * dt;

        // 4) 地形裁决：终点不可达或连线穿地形 → 原地搁浅
        if (checker != null && (!checker.canMoveTo(nextX, nextY)
                || checker.lineIntersectsTerrain(current.x(), current.y(), nextX, nextY))) {
            return new MotionResult(new SimplePose(current.x(), current.y(), heading, 0.0D), true);
        }

        return new MotionResult(new SimplePose(nextX, nextY, heading, speed), false);
    }

    /** 航向向目标靠拢，单步不超过 maxStep 度。 */
    public static double turnTowards(double heading, double targetHeading, double maxStep) {
        double diff = SimplePose.normalizeAngle(targetHeading - heading);
        if (Math.abs(diff) <= maxStep) {
            return SimplePose.normalizeAngle(targetHeading);
        }
        return SimplePose.normalizeAngle(heading + Math.signum(diff) * maxStep);
    }

    /** 速度向目标靠拢：加速用 acceleration，减速用 1.6 倍。 */
    public static double approachSpeed(double speed, double targetSpeed, double accelStep) {
        if (speed < targetSpeed) {
            return Math.min(targetSpeed, speed + accelStep);
        }
        if (speed > targetSpeed) {
            return Math.max(targetSpeed, speed - accelStep * BRAKE_FACTOR);
        }
        return speed;
    }
}
