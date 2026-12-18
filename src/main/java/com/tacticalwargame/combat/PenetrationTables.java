package com.tacticalwargame.combat;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.mojang.logging.LogUtils;
import net.minecraftforge.fml.loading.FMLPaths;
import org.slf4j.Logger;

import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 表驱动穿深：按武器 id 查“入射角 + 距离”的动能穿深，外加固定爆炸穿深。
 * 没有表的武器回退 CombatMath 的经验公式。
 */
public final class PenetrationTables {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new Gson();
    private static final Map<String, Entry> TABLES = new LinkedHashMap<>();

    private PenetrationTables() {
    }

    /** 一门炮的穿深数据。 */
    public static final class Entry {
        public double blast = 0.0D;
        public double[] ranges = new double[0];
        public double[] p0 = new double[0];
        public double[] p30 = new double[0];
        public double[] p60 = new double[0];
        /** 跳弹起始角（入射角，度）；0 表示不设。 */
        public double ricochetAngle = 0.0D;
        /** 100% 跳弹角；<=0 时按 ricochetAngle+2 处理。 */
        public double ricochetEnd = 0.0D;
    }

    public static void load() {
        TABLES.clear();
        Path config = FMLPaths.CONFIGDIR.get()
                .resolve("tactical_wargame").resolve("penetration.json");
        try {
            if (Files.exists(config)) {
                try (Reader reader = Files.newBufferedReader(config, StandardCharsets.UTF_8)) {
                    merge(GSON.fromJson(reader, new TypeToken<Map<String, Entry>>() {
                    }.getType()));
                }
            } else {
                try (InputStream in = PenetrationTables.class.getResourceAsStream(
                        "/assets/tactical_wargame/defaults/penetration.json")) {
                    if (in != null) {
                        String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                        merge(GSON.fromJson(text, new TypeToken<Map<String, Entry>>() {
                        }.getType()));
                    }
                }
                Files.createDirectories(config.getParent());
                try (InputStream in = PenetrationTables.class.getResourceAsStream(
                        "/assets/tactical_wargame/defaults/penetration.json")) {
                    if (in != null) {
                        Files.copy(in, config);
                    }
                }
            }
        } catch (Exception e) {
            LOGGER.error("[战术兵棋] 穿深表加载失败", e);
        }
        LOGGER.info("[战术兵棋] 穿深表加载完成：{} 件", TABLES.size());
    }

    private static void merge(Map<String, Entry> map) {
        if (map != null) {
            TABLES.putAll(map);
        }
    }

    public static Entry get(String weaponId) {
        return weaponId == null ? null : TABLES.get(weaponId);
    }

    /** 跳弹概率：ricochetAngle 处 0%，+2° 处 100%，中间线性。 */
    public static double ricochetChance(Entry entry, double angleDeg) {
        if (entry == null || entry.ricochetAngle <= 0.0D) {
            return 0.0D;
        }
        double start = entry.ricochetAngle;
        double end = entry.ricochetEnd > start ? entry.ricochetEnd : start + 2.0D;
        if (angleDeg <= start) {
            return 0.0D;
        }
        if (angleDeg >= end) {
            return 1.0D;
        }
        return (angleDeg - start) / (end - start);
    }

    /** 按距离在某一条角度曲线上插值；数据无效返回 -1。 */
    private static double curveValue(Entry entry, double[] curve, double d) {
        if (curve == null || curve.length != entry.ranges.length) {
            return -1.0D;
        }
        if (d <= entry.ranges[0]) {
            return curve[0];
        }
        for (int i = 1; i < entry.ranges.length; i++) {
            if (d <= entry.ranges[i]) {
                double span = entry.ranges[i] - entry.ranges[i - 1];
                double t = span <= 1.0E-6D ? 0.0D : (d - entry.ranges[i - 1]) / span;
                return curve[i - 1] + (curve[i] - curve[i - 1]) * t;
            }
        }
        return curve[curve.length - 1];
    }

    /**
     * 插值：返回动能穿深；没有数据返回 -1。
     * 0~30°、30~60° 线性插值；超过 60° 不再套用 p60，而是按 cos(入射)/cos(60) 连续衰减。
     */
    public static double kineticPen(Entry entry, double distance, double incidenceDeg) {
        if (entry == null || entry.ranges == null || entry.ranges.length == 0) {
            return -1.0D;
        }
        double d = Math.max(0.0D, distance);
        double v0 = curveValue(entry, entry.p0, d);
        double v30 = curveValue(entry, entry.p30, d);
        double v60 = curveValue(entry, entry.p60, d);
        if (v0 < 0.0D || v30 < 0.0D || v60 < 0.0D) {
            return -1.0D;
        }
        double angle = Math.max(0.0D, Math.min(89.0D, incidenceDeg));
        if (angle <= 30.0D) {
            return v0 + (v30 - v0) * (angle / 30.0D);
        }
        if (angle <= 60.0D) {
            return v30 + (v60 - v30) * ((angle - 30.0D) / 30.0D);
        }
        double factor = Math.cos(Math.toRadians(angle)) / Math.cos(Math.toRadians(60.0D));
        return v60 * Math.max(0.0D, factor);
    }
}