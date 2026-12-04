package com.tacticalwargame.client.mcef;

import com.mojang.brigadier.CommandDispatcher;
import com.tacticalwargame.client.McefUiConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.common.MinecraftForge;

/**
 * MCEF 测试入口（只有 -Pmcef 构建才编译）。
 *
 * <p>用客户端命令 {@code /mcef} 打开测试界面，不占用任何按键，也不会影响现有键位。</p>
 */
public final class McefTestEntry {

    private McefTestEntry() {
    }

    /** 由 {@code TacticalWargame} 通过反射调用；未启用 MCEF 时不会被加载。 */
    public static void init() {
        MinecraftForge.EVENT_BUS.addListener(McefTestEntry::onRegisterCommands);
    }

    private static void onRegisterCommands(RegisterClientCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(Commands.literal("mcef").executes(context -> {
            Minecraft minecraft = Minecraft.getInstance();
            minecraft.execute(() -> minecraft.setScreen(new McefTestScreen()));
            return 1;
        }));

        // 灰度开关：/mcefui 切换「配兵界面走 MCEF 还是 Java」
        dispatcher.register(Commands.literal("mcefui").executes(context -> {
            boolean next = !McefUiConfig.isUseMcefUI();
            McefUiConfig.setUseMcefUI(next);
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.player != null) {
                minecraft.player.displayClientMessage(
                        Component.literal("[MCEF] Web 配兵界面：" + (next ? "开" : "关")), false);
            }
            return 1;
        }));

        // 单人预览：不经过对局流程，直接打开 Web 配兵界面（目录走默认国家）
        dispatcher.register(Commands.literal("mcefleet").executes(context -> {
            Minecraft minecraft = Minecraft.getInstance();
            minecraft.execute(() -> minecraft.setScreen(
                    new FleetSelectWebScreen(50, null)));
            return 1;
        }));
    }
}
