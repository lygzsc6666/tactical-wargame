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
        double fraction = Math.min(1.0D, Math.max(0.0D, distance / range));
        // 近距离散布趋近于 0，远距离回到原值，避免贴脸乱飞
        double auto = base * (0.15D + 0.85D * fraction) * 2.0D;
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
    /** 穿甲判定结果。 */
    public record Penetration(boolean penetrated, boolean partial, boolean bounced,
                              double penMm, double effectiveArmorMm) {
    }

    /** 半简化穿甲：pen = 1.5 · m^0.8 · v^1.2 / d^1.3（HE ×0.35，鱼雷视为全穿）。 */
    public static Penetration penetration(WeaponProfile weapon, double impactSpeed,
                                          double fallAngleDeg, boolean deck, double armorMm) {
        if (weapon == null) {
            return new Penetration(false, false, false, 0.0D, armorMm);
        }
        double armor = Math.max(1.0D, armorMm);
        double effective = armor;
        if (deck) {
            double cos = Math.cos(Math.toRadians(Math.min(85.0D, Math.max(0.0D, fallAngleDeg))));
            effective = armor / Math.max(0.15D, cos);
        }
        if (weapon.isTorpedo()) {
            return new Penetration(true, false, false, 9999.0D, effective);
        }
        double mass = Math.max(1.0D, weapon.shellMass());
        double caliber = Math.max(20.0D, weapon.caliber());
        double speed = Math.max(50.0D, impactSpeed > 0.0D ? impactSpeed : weapon.muzzleVelocity());
        double pen = 1.5D * Math.pow(mass, 0.8D) * Math.pow(speed, 1.2D) / Math.pow(caliber, 1.3D);
        if (!"AP".equalsIgnoreCase(weapon.shellType())) {
            pen *= 0.35D;
        }
        if (!deck && "AP".equalsIgnoreCase(weapon.shellType()) && fallAngleDeg > 60.0D) {
            return new Penetration(false, false, true, pen, effective);
        }
        if (pen >= effective) {
            return new Penetration(true, false, false, pen, effective);
        }
        if (pen >= effective * 0.7D) {
            return new Penetration(false, true, false, pen, effective);
        }
        return new Penetration(false, false, false, pen, effective);
    }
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

    /** 时间→位置采样：t/T = 25/50/75/100% 时的位置进度。 */
    public static float[] flightCurve(WeaponProfile weapon, double distance) {
        float[] curve = {0.25f, 0.5f, 0.75f, 1.0f};
        if (weapon == null || weapon.projectileSpeed() <= 0.0D || distance <= 0.0D) {
            return curve;
        }
        double k = com.tacticalwargame.core.math.Ballistics.estimateDragK(
                weapon.shellMass(), weapon.caliber());
        double kd = k * distance;
        double total = Math.log1p(kd);
        if (total <= 1.0E-6D) {
            return curve;
        }
        for (int i = 0; i < curve.length; i++) {
            curve[i] = (float) Math.min(1.0D, Math.log1p(kd * curve[i]) / total);
        }
        curve[curve.length - 1] = 1.0f;
        return curve;
    }

    /** 用弹道表算飞行时间（秒 → tick），落角/落速暂未使用。 */
    public static int ballisticFlightTicks(WeaponProfile weapon, double distance) {
        if (weapon == null) {
            return 1;
        }
        if (weapon.isTorpedo()) {
            double speed = Math.max(1.0D, weapon.projectileSpeed());
            return Math.max(1, (int) Math.round(distance / speed * 20.0D));
        }
        double[] row = com.tacticalwargame.core.math.BallisticsTable.of(weapon).lookup(distance);
        return Math.max(1, (int) Math.ceil(row[0] / 0.05D));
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
