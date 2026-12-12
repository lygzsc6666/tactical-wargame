package com.tacticalwargame.core.combat;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** weapons.json 里可选的弹重/弹种，按武器 id 注册。 */
public final class ShellSpecs {

    private static final Map<String, Double> MASS = new ConcurrentHashMap<>();
    private static final Map<String, String> TYPE = new ConcurrentHashMap<>();

    private ShellSpecs() {
    }

    public static void put(String id, double massKg, String shellType) {
        if (id == null || id.isEmpty()) {
            return;
        }
        if (massKg > 0.0D) {
            MASS.put(id, massKg);
        }
        if (shellType != null && !shellType.isEmpty()) {
            TYPE.put(id, shellType);
        }
    }

    public static double mass(String id, double fallback) {
        Double v = id == null ? null : MASS.get(id);
        return v != null && v > 0.0D ? v : fallback;
    }

    public static String type(String id, String fallback) {
        String v = id == null ? null : TYPE.get(id);
        return v != null && !v.isEmpty() ? v : fallback;
    }
}