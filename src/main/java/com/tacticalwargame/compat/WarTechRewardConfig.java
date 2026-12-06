package com.tacticalwargame.compat;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.logging.LogUtils;
import net.minecraftforge.fml.loading.FMLPaths;
import org.slf4j.Logger;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** WarTech 联动奖励配置：数值不写死，全部来自 config/tactical_wargame/wartech_rewards.json。 */
public final class WarTechRewardConfig {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public int winPoints = 0;
    public int winSilver = 0;
    public int lossPoints = 0;
    public int lossSilver = 0;

    private static WarTechRewardConfig cached;

    public static WarTechRewardConfig get() {
        if (cached == null) {
            cached = load();
        }
        return cached;
    }

    private static Path file() {
        return FMLPaths.CONFIGDIR.get().resolve("tactical_wargame").resolve("wartech_rewards.json");
    }

    private static WarTechRewardConfig load() {
        Path path = file();
        if (!Files.exists(path)) {
            WarTechRewardConfig sample = new WarTechRewardConfig();
            sample.write(path);
            return sample;
        }
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            WarTechRewardConfig cfg = GSON.fromJson(reader, WarTechRewardConfig.class);
            return cfg == null ? new WarTechRewardConfig() : cfg;
        } catch (Exception e) {
            LOGGER.error("[战术兵棋] 读取 WarTech 奖励配置失败：{}", path, e);
            return new WarTechRewardConfig();
        }
    }

    private void write(Path path) {
        try {
            Files.createDirectories(path.getParent());
            try (Writer writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
                GSON.toJson(this, writer);
            }
        } catch (IOException e) {
            LOGGER.error("[战术兵棋] 写入 WarTech 奖励配置失败：{}", path, e);
        }
    }
}
