package com.tacticalwargame.combat;

import com.mojang.logging.LogUtils;
import com.tacticalwargame.core.combat.WeaponProfile;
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
 * weapons.json 加载器（适配层，允许依赖 Forge 路径）。
 * 目录为空时写一份默认武器库，保证旧存档也能跑。
 */
public final class WeaponCatalogLoader {

    private static final Logger LOGGER = LogUtils.getLogger();

    private WeaponCatalogLoader() {
    }

    public static Path weaponsDirectory() {
        return FMLPaths.CONFIGDIR.get().resolve("tactical_wargame").resolve("weapons");
    }

    public static int loadFromDisk() {
        Path dir = weaponsDirectory();
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            LOGGER.error("[战术兵棋] 无法创建武器目录 {}", dir, e);
            WeaponCatalog.loadDefaults();
            return WeaponCatalog.size();
        }

        List<Path> files = listJson(dir);
        if (files.isEmpty()) {
            Path sample = dir.resolve("default_weapons.json");
            String bundled = null;
            try (java.io.InputStream in = WeaponCatalogLoader.class.getResourceAsStream(
                    "/assets/tactical_wargame/defaults/weapons.json")) {
                if (in != null) {
                    bundled = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                }
            } catch (IOException ignored) {
            }
            try (Writer writer = Files.newBufferedWriter(sample, StandardCharsets.UTF_8)) {
                writer.write(bundled == null ? WeaponConfig.sampleJson() : bundled);
            } catch (IOException e) {
                LOGGER.error("[战术兵棋] 无法写入默认武器库 {}", sample, e);
            }
            files = listJson(dir);
        }

        List<WeaponProfile> weapons = new ArrayList<>();
        for (Path file : files) {
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                char[] buffer = new char[8192];
                StringBuilder builder = new StringBuilder();
                int read;
                while ((read = reader.read(buffer)) > 0) {
                    builder.append(buffer, 0, read);
                }
                weapons.addAll(WeaponConfig.parse(builder.toString()));
            } catch (Exception e) {
                LOGGER.error("[战术兵棋] 解析武器 {} 失败", file.getFileName(), e);
            }
        }
        WeaponCatalog.loadDefinitions(weapons);
        PenetrationTables.load();
        LOGGER.info("[战术兵棋] 武器库加载完成：{} 件（目录 {}）", WeaponCatalog.size(), dir);
        return WeaponCatalog.size();
    }

    private static List<Path> listJson(Path dir) {
        try (Stream<Path> stream = Files.list(dir)) {
            return stream
                    .filter(path -> path.getFileName().toString().toLowerCase().endsWith(".json"))
                    .sorted()
                    .toList();
        } catch (IOException e) {
            LOGGER.error("[战术兵棋] 无法列出武器目录 {}", dir, e);
            return List.of();
        }
    }
}
