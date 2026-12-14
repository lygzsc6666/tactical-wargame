package com.tacticalwargame.core.combat;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** weapons.json 里可选的弹重/弹种，按武器 id 注册。 */
public final class ShellSpecs {

    private static final Map<String, Double> MASS = new ConcurrentHashMap<>();
    private static final Map<String, String> TYPE = new ConcurrentHashMap<>();
    private static final Map<String, Double> DRAG = new ConcurrentHashMap<>();
    private static final Map<String, Double> EXPLOSIVE = new ConcurrentHashMap<>();
    private static final Map<String, Double> FUZE = new ConcurrentHashMap<>();
    private static final Map<String, Double> FUZE_DELAY = new ConcurrentHashMap<>();

    private ShellSpecs() {
    }

    public static void put(String id, double massKg, String shellType, double dragScale, double explosiveKg, double fuzeMm, double fuzeDelay) {
        if (id == null || id.isEmpty()) {
            return;
        }
        if (massKg > 0.0D) {
            MASS.put(id, massKg);
        }
        if (shellType != null && !shellType.isEmpty()) {
            TYPE.put(id, shellType);
        }
        if (dragScale > 0.0D && Math.abs(dragScale - 1.0D) > 1.0E-6D) {
            DRAG.put(id, dragScale);
        }
        if (explosiveKg > 0.0D) {
            EXPLOSIVE.put(id, explosiveKg);
        }
        if (fuzeMm >= 0.0D) {
            FUZE.put(id, fuzeMm);
        }
        if (fuzeDelay > 0.0D) {
            FUZE_DELAY.put(id, fuzeDelay);
        }
    }

    public static double mass(String id, double fallback) {
        Double v = id == null ? null : MASS.get(id);
        return v != null && v > 0.0D ? v : fallback;
    }

    public static double fuzeDelay(String id, double fallback) {
        Double v = id == null ? null : FUZE_DELAY.get(id);
        return v != null && v > 0.0D ? v : fallback;
    }

    public static double fuze(String id, double fallback) {
        Double v = id == null ? null : FUZE.get(id);
        return v != null && v >= 0.0D ? v : fallback;
    }

    public static double explosive(String id, double fallback) {
        Double v = id == null ? null : EXPLOSIVE.get(id);
        return v != null && v > 0.0D ? v : fallback;
    }

    public static double dragScale(String id, double fallback) {
        Double v = id == null ? null : DRAG.get(id);
        return v != null && v > 0.0D ? v : fallback;
    }

    public static String type(String id, String fallback) {
        String v = id == null ? null : TYPE.get(id);
        return v != null && !v.isEmpty() ? v : fallback;
    }
}