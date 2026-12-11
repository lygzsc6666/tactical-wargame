package com.tacticalwargame.core.combat;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** weapons.json 里可选的弹重/初速，按武器 id 注册；未配置时由 WeaponProfile 估算。 */
public final class ShellSpecs {

    private static final Map<String, double[]> SPECS = new ConcurrentHashMap<>();

    private ShellSpecs() {
    }

    public static void put(String id, double massKg, double muzzleMps) {
        if (id != null && !id.isEmpty() && (massKg > 0.0D || muzzleMps > 0.0D)) {
            SPECS.put(id, new double[]{massKg, muzzleMps});
        }
    }

    public static double mass(String id, double fallback) {
        double[] v = id == null ? null : SPECS.get(id);
        return v != null && v[0] > 0.0D ? v[0] : fallback;
    }

    public static double muzzle(String id, double fallback) {
        double[] v = id == null ? null : SPECS.get(id);
        return v != null && v[1] > 0.0D ? v[1] : fallback;
    }
}