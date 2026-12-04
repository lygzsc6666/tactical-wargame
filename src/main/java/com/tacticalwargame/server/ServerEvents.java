package com.tacticalwargame.server;

import com.mojang.brigadier.CommandDispatcher;
import com.tacticalwargame.battle.BattleManager;
import com.tacticalwargame.map.MapRegistry;
import com.tacticalwargame.ship.ShipCatalogLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.server.ServerLifecycleHooks;

@Mod.EventBusSubscriber(modid = com.tacticalwargame.TacticalWargame.MOD_ID,
        bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ServerEvents {

    private ServerEvents() {
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        // 武器库必须先于舰船目录加载（ships 的 defaultWeapons 依赖它）
        com.tacticalwargame.combat.WeaponCatalogLoader.loadFromDisk();
        // 配置非法时这里会抛异常，直接阻止服务器启动
        ShipCatalogLoader.loadFromDisk();
        MapRegistry.loadFromDisk();
    }

    /**
     * /tacticalwargame reloadmap —— OP 权限 2 可用。
     */
    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(Commands.literal("tacticalwargame")
                .then(Commands.literal("debug")
                        .requires(source -> source.hasPermission(2))
                        .executes(context -> {
                            ServerPlayer player = context.getSource().getPlayerOrException();
                            PrepManager.startDebug(player);
                            return 1;
                        }))
                .then(Commands.literal("reloadmap")
                        .requires(source -> source.hasPermission(2))
                        .executes(context -> {
                            MinecraftServer server = context.getSource().getServer();
                            int count = MapReloadService.reloadMapConfigs(server);
                            context.getSource().sendSuccess(
                                    () -> Component.literal("地图配置已重载，共加载 " + count + " 张地图。"), true);
                            return count;
                        })));
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            BattleManager.tick(server);
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer serverPlayer) {
            LobbyManager.handleLogout(serverPlayer);
            BattleManager.remove(serverPlayer.getUUID());
        }
    }
}
