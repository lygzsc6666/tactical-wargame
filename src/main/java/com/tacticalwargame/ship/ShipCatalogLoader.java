package com.tacticalwargame.ship;

import com.mojang.logging.LogUtils;
import net.minecraftforge.fml.loading.FMLPaths;
import org.slf4j.Logger;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * 舰船目录的文件加载器：扫描 {@code config/tactical_wargame/ships/*.json}，
 * 目录为空时写一份由 {@link UnitType} 生成的示例，然后交给 {@link ShipCatalog} 校验。
 */
public final class ShipCatalogLoader {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String DEFAULT_FILE_NAME = "default_ijn.json";

    private ShipCatalogLoader() {
    }

    public static Path shipsDirectory() {
        return FMLPaths.CONFIGDIR.get().resolve("tactical_wargame").resolve("ships");
    }

    /**
     * @throws IllegalStateException 配置非法；调用方（服务端启动事件）会让启动失败
     */
    public static void loadFromDisk() {
        Path dir = shipsDirectory();
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            throw new IllegalStateException("舰船配置错误：无法创建目录 " + dir, e);
        }

        java.util.Map<String, NationDef> defaults = NationDefaults.allById();
        for (Path file : listJson(dir)) {
            NationDef json = readNation(file);
            NationDef base = defaults.get(json.getNationId());
            if (base == null) {
                LOGGER.warn("[战术兵棋] 忽略未知国家文件 {}", file.getFileName());
                continue;
            }
            if (!json.getClasses().isEmpty()) {
                base.setClasses(json.getClasses());   // JSON 可覆盖舰级（含武备数量）
            }
            if (!json.getModels().isEmpty()) {
                base.setModels(json.getModels());
            }
            LOGGER.info("[战术兵棋] {} 覆盖 {} 个型号", json.getNationId(),
                    json.getModels().size());
        }

        try {
            java.util.List<NationDef> unique = new ArrayList<>();
            java.util.Set<String> seen = new java.util.HashSet<>();
            for (NationDef nation : defaults.values()) {
                if (seen.add(nation.getNationId())) {
                    unique.add(nation);
                }
            }
            ShipCatalog.loadDefinitions(unique);
        } catch (IllegalStateException e) {
            LOGGER.error("[战术兵棋] {}", e.getMessage());
            throw e;
        }

        LOGGER.info("[战术兵棋] 舰船目录加载完成：{} 个国家 / {} 个型号",
                ShipCatalog.getNations().size(), countModels());
    }

    private static int countModels() {
        int total = 0;
        for (NationDef nation : ShipCatalog.getNations()) {
            total += nation.getModels().size();
        }
        return total;
    }

    private static List<Path> listJson(Path dir) {
        try (Stream<Path> stream = Files.list(dir)) {
            return stream
                    .filter(p -> p.getFileName().toString().toLowerCase().endsWith(".json"))
                    .sorted()
                    .toList();
        } catch (IOException e) {
            throw new IllegalStateException("舰船配置错误：无法列出目录 " + dir, e);
        }
    }

    private static NationDef readNation(Path file) {
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            NationDef nation = ShipCatalog.gson().fromJson(reader, NationDef.class);
            if (nation == null) {
                throw new IllegalStateException("舰船配置错误：" + file.getFileName() + " 解析结果为空");
            }
            return nation;
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException(
                    "舰船配置错误：" + file.getFileName() + " 解析失败：" + e.getMessage(), e);
        }
    }

    private static void writeNationSamples(Path dir) {
        String base = ShipCatalog.defaultSampleJson();
        writeSample(dir.resolve("ships_ijn.json"), base);

        String usn = base
                .replace("\"nationId\": \"ijn\"", "\"nationId\": \"usn\"")
                .replace("大日本帝国海军", "美国海军")
                .replace("\"baseVisualRange\": 35000", "\"baseVisualRange\": 32000")
                .replace("\"nightVisionRange\": 17500", "\"nightVisionRange\": 16000");
        writeSample(dir.resolve("ships_usn.json"), usn);

        String kms = base
                .replace("\"nationId\": \"ijn\"", "\"nationId\": \"kms\"")
                .replace("大日本帝国海军", "德国海军");
        writeSample(dir.resolve("ships_kms.json"), kms);
    }

    private static void writeSample(Path file, String json) {
        try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            writer.write(json);
        } catch (IOException e) {
            throw new IllegalStateException("舰船配置错误：无法写入 " + file, e);
        }
    }
}
