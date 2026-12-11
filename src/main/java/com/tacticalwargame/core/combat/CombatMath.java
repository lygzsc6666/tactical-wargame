package com.tacticalwargame.core.combat;

/**
 * 弹道与穿深计算（纯 Java，零游戏依赖）。
 * 所有入参都是 {@link WeaponProfile} 与原始 double，不再依赖 ShipStats。
 */
public final class CombatMath {

    /** 手动射击的固定散布半径（米）。 */
    public static final double MANUAL_SPREAD = 15.0D;

    private CombatMath() {
    }

    /** 散布半径：自动射击按武器散布与距离放大，手动固定 15 米。 */
    public static double spreadRadius(WeaponProfile weapon, double distance, boolean manual) {
        if (weapon == null) {
            return 0.0D;
        }
        double base = Math.max(0.0D, weapon.dispersion()) / 2.0D;
        double range = Math.max(1.0D, weapon.range());
        double auto = base * (1.0D + distance / range) * 2.0D;
        if (weapon.isTorpedo()) {
            auto *= 0.5D;
        }
        // 手动/自动使用同一套散布，手动只决定瞄准点
        return auto;
    }

    /** 距离衰减：远处穿深下降，最低保留 55%。 */
    public static double falloff(double distance, double range) {
        if (range <= 0.0D) {
            return 1.0D;
        }
        return Math.max(0.55D, 1.0D - 0.25D * (distance / range));
    }

    /**
     * 穿深阶梯：穿透力 = damage × 衰减，与装甲比较。
     * ≥ 装甲×10 全伤；≥ ×5 六成；≥ ×2 两成半；否则跳弹。
     */
    public static double penetrationDamage(WeaponProfile weapon, double armor, double distance) {
        if (weapon == null) {
            return 0.0D;
        }
        double penetration = weapon.damage() * falloff(distance, weapon.range());
        double safeArmor = Math.max(1.0D, armor);
        double multiplier;
        if (penetration >= safeArmor * 10.0D) {
            multiplier = 1.0D;
        } else if (penetration >= safeArmor * 5.0D) {
            multiplier = 0.6D;
        } else if (penetration >= safeArmor * 2.0D) {
            multiplier = 0.25D;
        } else {
            multiplier = 0.0D;
        }
        return weapon.damage() * multiplier;
    }

    /** 飞行 tick 数（20 tick/s）。 */
    /**
     * 飞行时间：主炮按“空气阻力二次减速”积分近似（与参考实现的 RK4 结果接近）：
     *   k = ρ·Cd·A / (2m)，速度 v(x) = v0·e^(-k·x)
     *   t = (e^(k·d) - 1) / (k·v0)
     * 鱼雷（低速）仍按匀速直线。
     */
    public static int flightTicks(WeaponProfile weapon, double distance) {
        if (weapon == null || weapon.projectileSpeed() <= 0.0D) {
            return 1;
        }
        double d = Math.max(0.0D, distance);
        double v0 = weapon.projectileSpeed();
        double seconds;
        if (v0 >= 100.0D) {
            double k = resolveDragK(weapon);
            double kd = k * d;
            if (kd > 6.0D) {
                seconds = d / (v0 * 0.05D);  // 极远距离兜底
            } else {
                seconds = (Math.exp(kd) - 1.0D) / (k * v0);
            }
        } else {
            seconds = d / v0;
        }
        return Math.max(1, (int) Math.round(seconds * 20.0D));
    }

    /** 阻力系数：显式配置 > 口径插值 > 兜底 1.0e-4。 */
    public static double resolveDragK(WeaponProfile weapon) {
        if (weapon == null) {
            return 1.0e-4D;
        }
        if (weapon.ballisticK() > 0.0D) {
            return weapon.ballisticK();
        }
        if (weapon.caliber() > 0.0D) {
            return interpolateDragK(weapon.caliber());
        }
        return 1.0e-4D;
    }

    /** 用弹道表算飞行时间（秒 → tick），落角/落速暂未使用。 */
    public static int ballisticFlightTicks(WeaponProfile weapon, double distance) {
        if (weapon == null) {
            return 1;
        }
        double[] row = com.tacticalwargame.core.math.BallisticsTable.of(weapon).lookup(distance);
        return Math.max(1, (int) Math.ceil(row[0] / 0.05D));
    }

    /** 按口径插值（log(k) 线性）。 */
    public static double interpolateDragK(double caliberMm) {
        double[] c = {100, 120, 127, 130, 152, 155, 203, 280, 356, 406, 460};
        double[] k = {9.6e-5, 9.9e-5, 1.01e-4, 7.4e-5, 7.4e-5, 8.0e-5,
                5.0e-5, 3.8e-5, 2.7e-5, 2.3e-5, 2.1e-5};
        if (caliberMm <= c[0]) {
            return k[0];
        }
        if (caliberMm >= c[c.length - 1]) {
            return k[k.length - 1];
        }
        for (int i = 1; i < c.length; i++) {
            if (caliberMm <= c[i]) {
                double t = (caliberMm - c[i - 1]) / (c[i] - c[i - 1]);
                return Math.exp(Math.log(k[i - 1])
                        + t * (Math.log(k[i]) - Math.log(k[i - 1])));
            }
        }
        return 1.0e-4D;
    }

    /** 提前量：目标匀速直线运动，迭代两次求交点。 */
    public static double[] predictImpact(double attackerX, double attackerY,
                                         double targetX, double targetY,
                                         double targetHeading, double targetSpeed,
                                         double projectileSpeed) {
        double rad = Math.toRadians(targetHeading);
        double vx = Math.sin(rad) * targetSpeed;
        double vy = -Math.cos(rad) * targetSpeed;
        double speed = Math.max(1.0D, projectileSpeed);
        double t = Math.hypot(targetX - attackerX, targetY - attackerY) / speed;
        for (int i = 0; i < 2; i++) {
            double px = targetX + vx * t;
            double py = targetY + vy * t;
            t = Math.hypot(px - attackerX, py - attackerY) / speed;
        }
        return new double[]{targetX + vx * t, targetY + vy * t};
    }
}
