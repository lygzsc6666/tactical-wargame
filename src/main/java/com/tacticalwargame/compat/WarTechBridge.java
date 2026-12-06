package com.tacticalwargame.compat;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.lang.reflect.Method;

/**
 * 与 WarTech Research 的软联动：胜利奖励研发点与银狮。
 * 对方是闭源模组，这里全部用反射，未安装时静默跳过。
 */
public final class WarTechBridge {


    private static boolean resolved;
    private static Method addPoints;
    private static Method addSilver;

    private WarTechBridge() {
    }

    private static synchronized void resolve() {
        if (resolved) {
            return;
        }
        resolved = true;
        try {
            Class<?> data = Class.forName("cn.blockforge.generated.wartechresearch.ResearchData");
            addPoints = data.getMethod("addPoints", net.minecraft.world.entity.player.Player.class, int.class);
            addSilver = data.getMethod("addSilver", net.minecraft.world.entity.player.Player.class, int.class);
        } catch (Throwable ignored) {
            addPoints = null;
            addSilver = null;
        }
    }

    public static boolean isAvailable() {
        resolve();
        return addPoints != null && addSilver != null;
    }

    public static void reward(ServerPlayer player, boolean winner) {
        resolve();
        if (player == null || addPoints == null || addSilver == null) {
            return;
        }
        WarTechRewardConfig cfg = WarTechRewardConfig.get();
        int points = winner ? cfg.winPoints : cfg.lossPoints;
        int silver = winner ? cfg.winSilver : cfg.lossSilver;
        if (points == 0 && silver == 0) {
            return;
        }
        try {
            addPoints.invoke(null, player, points);
            addSilver.invoke(null, player, silver);
            player.sendSystemMessage(Component.literal(
                    "§6[战果] 研发点 +" + points + "，银狮 +" + silver));
        } catch (Throwable ignored) {
        }
    }
}
