package com.tacticalwargame.core.math;

/**
 * 外弹道解算（2D + 高度，RK4 积分）。
 *
 * <p>纯数学，不依赖游戏对象。当前使用二次阻力近似：
 * a = -k · |v| · v − g，其中 k 由弹重/口径估算，也可外部指定。</p>
 *
 * <p>输出：飞行时间、落速、落角（相对水平面，向下为正）。</p>
 */
public final class Ballistics {

    public static final double G = 9.80665D;
    private static final double DT = 0.02D;
    private static final int MAX_STEPS = 60000;

    private Ballistics() {
    }

    /** 解算结果。 */
    public record Result(double flightTime, double impactSpeed, double impactAngleDeg,
                         double range, boolean reached) {
    }

    /** 由弹重与口径估算二次阻力系数 k（1/m）。 */
    public static double estimateDragK(double massKg, double caliberMm) {
        if (massKg <= 0.0D || caliberMm <= 0.0D) {
            return 0.00002D;
        }
        // 经验式：k ≈ 0.5·ρ·Cd·A / m，取 Cd≈0.3
        double area = Math.PI * Math.pow(caliberMm / 2000.0D, 2.0D);
        return 0.5D * 1.225D * 0.3D * area / massKg;
    }

    /**
     * 给定仰角，积分到落地或超过射程。
     *
     * @param v0      初速 m/s
     * @param angleDeg 仰角（度）
     * @param dragK   二次阻力系数 1/m
     * @param maxRange 追踪的最大水平距离 m（用于落角判定）
     */
    public static Result flight(double v0, double angleDeg, double dragK, double maxRange) {
        double rad = Math.toRadians(angleDeg);
        double x = 0.0D;
        double y = 0.0D;
        double vx = v0 * Math.cos(rad);
        double vy = v0 * Math.sin(rad);
        double t = 0.0D;

        for (int step = 0; step < MAX_STEPS; step++) {
            double[] next = rk4(x, y, vx, vy, dragK, DT);
            x = next[0];
            y = next[1];
            vx = next[2];
            vy = next[3];
            t += DT;

            if (y <= 0.0D && t > 0.1D) {
                double speed = Math.hypot(vx, vy);
                double angle = Math.toDegrees(Math.atan2(-vy, Math.max(1.0E-6D, vx)));
                return new Result(t, speed, angle, x, Math.abs(x - maxRange) <= 50.0D);
            }
            if (x > maxRange * 3.0D + 5000.0D) {
                break;
            }
        }
        double speed = Math.hypot(vx, vy);
        double angle = Math.toDegrees(Math.atan2(-vy, Math.max(1.0E-6D, vx)));
        return new Result(t, speed, angle, x, false);
    }

    /** 二分求命中给定水平距离所需的仰角。 */
    public static double solveElevation(double v0, double range, double dragK) {
        double lo = -5.0D;
        double hi = 45.0D;
        for (int i = 0; i < 40; i++) {
            double mid = (lo + hi) / 2.0D;
            Result r = flight(v0, mid, dragK, range);
            if (r.range() < range) {
                lo = mid;
            } else {
                hi = mid;
            }
        }
        return (lo + hi) / 2.0D;
    }

    /** 解算并返回落点结果（仰角由距离自动求）。 */
    public static Result solve(double v0, double range, double dragK) {
        double angle = solveElevation(v0, range, dragK);
        return flight(v0, angle, dragK, range);
    }

    private static double[] rk4(double x, double y, double vx, double vy, double k, double dt) {
        double[] a = accel(vx, vy, k);
        double[] b = accel(vx + a[0] * dt / 2.0D, vy + a[1] * dt / 2.0D, k);
        double[] c = accel(vx + b[0] * dt / 2.0D, vy + b[1] * dt / 2.0D, k);
        double[] d = accel(vx + c[0] * dt, vy + c[1] * dt, k);

        double ax = (a[0] + 2.0D * b[0] + 2.0D * c[0] + d[0]) / 6.0D;
        double ay = (a[1] + 2.0D * b[1] + 2.0D * c[1] + d[1]) / 6.0D;

        return new double[]{
                x + vx * dt + ax * dt * dt / 2.0D,
                y + vy * dt + ay * dt * dt / 2.0D,
                vx + ax * dt,
                vy + ay * dt
        };
    }

    private static double[] accel(double vx, double vy, double k) {
        double v = Math.hypot(vx, vy);
        double drag = k * v;
        return new double[]{-drag * vx, -drag * vy - G};
    }
}
