package com.tacticalwargame.core.combat;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 鱼雷专用参数：航速-航程档位与可选定深。
 * 航速随射程设定连续变化（在档位间线性插值）。
 */
public final class TorpedoSpecs {

    public static class Setting {
        public double speedKnots;
        public double rangeM;
    }

    private static final Map<String, List<Setting>> SETTINGS = new ConcurrentHashMap<>();
    private static final Map<String, List<Double>> DEPTHS = new ConcurrentHashMap<>();
    private static final Map<String, Double> CONCEAL = new ConcurrentHashMap<>();
    private static final Map<String, Double> WEAK = new ConcurrentHashMap<>();
    private static final Map<String, Double> STRONG = new ConcurrentHashMap<>();

    private TorpedoSpecs() {
    }

    public static void put(String id, List<Setting> settings, List<Double> depths, double concealment,
                           double weakM, double strongM) {
        if (id == null) {
            return;
        }
        List<Setting> copy = new ArrayList<>();
        if (settings != null) {
            for (Setting s : settings) {
                if (s != null && s.speedKnots > 0.0D && s.rangeM > 0.0D) {
                    Setting c = new Setting();
                    c.speedKnots = s.speedKnots;
                    c.rangeM = s.rangeM;
                    copy.add(c);
                }
            }
        }
        copy.sort(Comparator.comparingDouble(s -> s.rangeM));
        SETTINGS.put(id, copy);
        List<Double> d = new ArrayList<>();
        if (depths != null) {
            for (Double v : depths) {
                if (v != null && v > 0.0D) {
                    d.add(v);
                }
            }
        }
        d.sort(Double::compareTo);
        DEPTHS.put(id, d);
        CONCEAL.put(id, Math.max(0.0D, Math.min(1.0D, concealment)));
        if (weakM > 0.0D) {
            WEAK.put(id, weakM);
        }
        if (strongM > 0.0D) {
            STRONG.put(id, strongM);
        }
    }

    /** 隐蔽度 0~1：越大越隐蔽、发现距离越近、尾流越小。 */
    public static double concealment(String id, double fallback) {
        Double v = id == null ? null : CONCEAL.get(id);
        return v != null ? v : fallback;
    }

    public static List<Setting> settings(String id) {
        List<Setting> list = id == null ? null : SETTINGS.get(id);
        return list == null ? List.of() : list;
    }

    public static List<Double> depths(String id) {
        List<Double> list = id == null ? null : DEPTHS.get(id);
        return list == null ? List.of() : list;
    }

    /** 按选定射程插值航速（节）。 */
    public static double speedKnotsForRange(String id, double rangeM) {
        List<Setting> list = settings(id);
        if (list.isEmpty()) {
            return 0.0D;
        }
        if (rangeM <= list.get(0).rangeM) {
            return list.get(0).speedKnots;
        }
        for (int i = 1; i < list.size(); i++) {
            Setting a = list.get(i - 1);
            Setting b = list.get(i);
            if (rangeM <= b.rangeM) {
                double span = b.rangeM - a.rangeM;
                double t = span <= 1e-6D ? 0.0D : (rangeM - a.rangeM) / span;
                return a.speedKnots + (b.speedKnots - a.speedKnots) * t;
            }
        }
        return list.get(list.size() - 1).speedKnots;
    }

    public static double speedMpsForRange(String id, double rangeM) {
        return speedKnotsForRange(id, rangeM) * 0.514444D;
    }

    public static double maxRange(String id) {
        List<Setting> list = settings(id);
        return list.isEmpty() ? 0.0D : list.get(list.size() - 1).rangeM;
    }

    /** 弱发现距离（看到尾流）米。 */
    public static double weakDetectM(String id, double concealment) {
        Double v = id == null ? null : WEAK.get(id);
        if (v != null) {
            return v;
        }
        // 校准：隐蔽度 0.85 → 1300 m；隐蔽度越高发现距离越近
        return 8666.6666667D * (1.0D - concealment);
    }

    /** 强制发现距离（直接看到鱼雷本身）米。 */
    public static double strongDetectM(String id, double concealment) {
        Double v = id == null ? null : STRONG.get(id);
        if (v != null) {
            return v;
        }
        // 校准：九三式弱发现 1300 m 时强制发现 500 m
        return weakDetectM(id, concealment) * 0.3846153846D;
    }

    /** 尾流大小倍率。 */
    public static double wakeScale(double concealment) {
        return 0.35D + 0.9D * (1.0D - concealment);
    }

    public static double defaultDepth(String id) {
        List<Double> d = depths(id);
        if (d.isEmpty()) {
            return 4.0D;
        }
        for (Double v : d) {
            if (v >= 4.0D) {
                return v;
            }
        }
        return d.get(d.size() - 1);
    }
}
