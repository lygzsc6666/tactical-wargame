package com.tacticalwargame.core.math;

import com.tacticalwargame.core.combat.WeaponProfile;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 按武器缓存的弹道表：距离 → 飞行时间 / 落角 / 落速。
 *
 * <p>初速与弹重暂按口径估算，等 weapons.json 补 shell 数据后再替换。</p>
 */
public final class BallisticsTable {

    private static final double STEP = 1000.0D;
    private static final Map<String, BallisticsTable> CACHE = new ConcurrentHashMap<>();

    private final double[] ranges;
    private final double[] times;
    private final double[] angles;
    private final double[] speeds;

    private BallisticsTable(WeaponProfile weapon) {
        double maxRange = Math.max(1000.0D, weapon.range());
        int count = (int) Math.ceil(maxRange / STEP) + 1;
        this.ranges = new double[count];
        this.times = new double[count];
        this.angles = new double[count];
        this.speeds = new double[count];

        double v0 = weapon.muzzleVelocity();
        double k = Ballistics.estimateDragK(weapon.shellMass(), weapon.caliber())
                * Math.max(0.05D, weapon.dragScale());
        for (int i = 0; i < count; i++) {
            double range = Math.min(maxRange, i * STEP);
            Ballistics.Result r = Ballistics.solve(v0, range, k);
            this.ranges[i] = range;
            this.times[i] = r.flightTime();
            this.angles[i] = r.impactAngleDeg();
            this.speeds[i] = r.impactSpeed();
        }
    }

    /** 预热：开局时为所有主炮生成弹道表，避免首炮卡顿。 */
    public static void warmUp(java.util.Collection<WeaponProfile> weapons) {
        if (weapons == null) {
            return;
        }
        for (WeaponProfile weapon : weapons) {
            if (weapon == null || weapon.isTorpedo()) {
                continue;
            }
            try {
                of(weapon);
            } catch (Throwable ignored) {
            }
        }
    }

    public static BallisticsTable of(WeaponProfile weapon) {
        String key = Math.round(weapon.caliber()) + ":" + Math.round(weapon.range());
        return CACHE.computeIfAbsent(key, ignored -> new BallisticsTable(weapon));
    }

    /** 返回 {飞行秒数, 落角, 落速}。 */
    public double[] lookup(double distance) {
        double d = Math.max(0.0D, distance);
        int i = 1;
        while (i < this.ranges.length && this.ranges[i] < d) {
            i++;
        }
        if (i >= this.ranges.length) {
            int last = this.ranges.length - 1;
            return new double[]{this.times[last], this.angles[last], this.speeds[last]};
        }
        int prev = i - 1;
        double span = this.ranges[i] - this.ranges[prev];
        double t = span <= 1.0E-6D ? 0.0D : (d - this.ranges[prev]) / span;
        return new double[]{
                lerp(this.times[prev], this.times[i], t),
                lerp(this.angles[prev], this.angles[i], t),
                lerp(this.speeds[prev], this.speeds[i], t)
        };
    }

    private static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    /** 口径估算初速（m/s）。 */
    public static double estimateMuzzle(double caliberMm) {
        if (caliberMm <= 0.0D) {
            return 700.0D;
        }
        return Math.max(450.0D, 900.0D - caliberMm * 0.8D);
    }

    /** 口径估算弹重（kg）。 */
    public static double estimateMass(double caliberMm) {
        if (caliberMm <= 0.0D) {
            return 20.0D;
        }
        return Math.max(2.0D, 1.3E-5D * caliberMm * caliberMm * caliberMm);
    }
}
