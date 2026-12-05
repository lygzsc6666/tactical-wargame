package com.tacticalwargame.map;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.logging.LogUtils;
import net.minecraftforge.fml.loading.FMLPaths;
import org.slf4j.Logger;

import java.io.IOException;
import java.io.Reader;
import java.awt.geom.Point2D;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * 服务端地图仓库：启动时扫描 config/tactical_wargame/maps/*.json。
 */
public final class MapRegistry {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Map<String, MapConfig> MAPS = new LinkedHashMap<>();

    private MapRegistry() {
    }

    public static Path mapsDirectory() {
        return FMLPaths.CONFIGDIR.get().resolve("tactical_wargame").resolve("maps");
    }

    /** 重新扫描目录；服务端启动与 /reload 前调用。 */
    public static synchronized int loadFromDisk() {
        MAPS.clear();
        Path dir = mapsDirectory();
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            LOGGER.error("[战术兵棋] 无法创建地图目录 {}", dir, e);
            return 0;
        }

        List<Path> files;
        try (Stream<Path> stream = Files.list(dir)) {
            files = stream
                    .filter(p -> p.getFileName().toString().toLowerCase().endsWith(".json"))
                    .sorted()
                    .toList();
        } catch (IOException e) {
            LOGGER.error("[战术兵棋] 无法列出地图目录 {}", dir, e);
            return 0;
        }

        // 目录为空时写一张默认图，避免选图界面永远是“未找到地图配置”
        if (files.isEmpty()) {
            Path sample = dir.resolve("default_map.json");
            writeDefaultSample(sample);
            LOGGER.info("[战术兵棋] 地图目录为空，已生成默认地图 {}", sample);
            try (Stream<Path> stream = Files.list(dir)) {
                files = stream
                        .filter(p -> p.getFileName().toString().toLowerCase().endsWith(".json"))
                        .sorted()
                        .toList();
            } catch (IOException e) {
                LOGGER.error("[战术兵棋] 无法列出地图目录 {}", dir, e);
                return 0;
            }
        }

        for (Path file : files) {
            MapConfig config = readOne(file);
            if (config == null) {
                continue;
            }
            List<String> problems = config.validate();
            if (!problems.isEmpty()) {
                LOGGER.warn("[战术兵棋] 跳过 {}：{}", file.getFileName(), String.join("；", problems));
                continue;
            }

            // 出生点兜底校验：整圆都是陆地就直接把这张图挡在可选列表外
            try {
                config.randomSpawn(true, new java.util.Random(0L));
                config.randomSpawn(false, new java.util.Random(0L));
            } catch (IllegalStateException e) {
                LOGGER.error("[战术兵棋] 地图 {} 不可用，已排除：{}", config.getId(), e.getMessage());
                continue;
            }
            if (MAPS.containsKey(config.getId())) {
                LOGGER.warn("[战术兵棋] 地图 id 重复，已跳过 {}：{}", file.getFileName(), config.getId());
                continue;
            }
            MAPS.put(config.getId(), config);
            LOGGER.info("[战术兵棋] 载入地图 {}（{}，岛 {} 座）",
                    config.getId(), config.getName(), config.getIslands().size());
        }

        LOGGER.info("[战术兵棋] 地图加载完成：{} 张（目录 {}）", MAPS.size(), dir);
        return MAPS.size();
    }

    private static void writeDefaultSample(Path file) {
        MapConfig sample = new MapConfig();
        sample.setId("default_map");
        sample.setName("默认海域");
        sample.setWorldSize(50000);
        sample.setMaxCapacity(50);
        sample.setSpawnA(5000.0D, 25000.0D);
        sample.setSpawnB(45000.0D, 25000.0D);
        sample.setSpawnARadius(2000.0D);
        sample.setSpawnBRadius(2000.0D);

        // 默认地图给几座岛，避免“空海图”看起来像渲染失败
        sample.getIslands().add(island("island_1", new double[][]{
                {23500, 21500}, {27000, 22000}, {28200, 25200},
                {26200, 27800}, {23200, 26800}
        }));
        sample.getIslands().add(island("island_2", new double[][]{
                {12000, 9000}, {15500, 9500}, {16200, 12400},
                {13800, 13600}, {11500, 11800}
        }));
        sample.getIslands().add(island("island_3", new double[][]{
                {33500, 36000}, {37200, 35200}, {38600, 38200},
                {35800, 40200}
        }));
        try (java.io.Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            GSON.toJson(sample, writer);
        } catch (IOException e) {
            LOGGER.error("[战术兵棋] 无法写入默认地图 {}", file, e);
        }
    }

    private static IslandData island(String id, double[][] points) {
        IslandData data = new IslandData();
        data.setId(id);
        for (double[] p : points) {
            data.getPoints().add(new Point2D.Double(p[0], p[1]));
        }
        return data;
    }

    /** 供 /tacticalwargame reloadmap 使用的语义化入口。 */
    public static synchronized int reload() {
        return loadFromDisk();
    }

    private static MapConfig readOne(Path file) {
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            MapConfig config = GSON.fromJson(reader, MapConfig.class);
            if (config == null) {
                LOGGER.warn("[战术兵棋] {} 解析结果为空", file.getFileName());
            }
            return config;
        } catch (Exception e) {
            LOGGER.error("[战术兵棋] 解析 {} 失败", file.getFileName(), e);
            return null;
        }
    }

    /**
     * 注意：返回的是 JSON 原始坐标系（0..worldSize）的配置。
     * 任何演算/渲染前必须先 {@link MapConfig#battleView()} 转成战场坐标。
     */
    public static Collection<MapConfig> all() {
        return new ArrayList<>(MAPS.values());
    }

    public static MapConfig get(String id) {
        return id == null ? null : MAPS.get(id);
    }

    public static boolean isEmpty() {
        return MAPS.isEmpty();
    }

    public static Gson gson() {
        return GSON;
    }
}
