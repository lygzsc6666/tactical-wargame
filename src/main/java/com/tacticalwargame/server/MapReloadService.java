package com.tacticalwargame.server;

import com.mojang.logging.LogUtils;
import com.tacticalwargame.map.MapConfig;
import com.tacticalwargame.map.MapRegistry;
import com.tacticalwargame.network.NetworkHandler;
import com.tacticalwargame.network.packet.S2CSyncMapsPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;

import java.util.List;

/**
 * 地图配置热加载：重扫 config/tactical_wargame/maps/*.json，并把最新列表推给所有在线玩家。
 *
 * <p>客户端只会在自己停留在 {@code MapSelectScreen} 时应用这份数据，
 * 所以“有玩家停留在选图界面就补发”在这里等价于广播给所有人。</p>
 */
public final class MapReloadService {

    private static final Logger LOGGER = LogUtils.getLogger();

    private MapReloadService() {
    }

    /**
     * @return 重载后的地图数量
     */
    public static synchronized int reloadMapConfigs(MinecraftServer server) {
        int count = MapRegistry.reload();
        List<MapConfig> maps = List.copyOf(MapRegistry.all());

        if (server != null) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                NetworkHandler.sendToPlayer(player, new S2CSyncMapsPacket(maps));
            }
        }
        LOGGER.info("[战术兵棋] 地图配置已重载，共加载 {} 张地图", count);
        return count;
    }

    /** 重载并把最新列表单独回给某个玩家（客户端点刷新时用）。 */
    public static synchronized int reloadAndSend(MinecraftServer server, ServerPlayer player) {
        int count = MapRegistry.reload();
        List<MapConfig> maps = List.copyOf(MapRegistry.all());
        NetworkHandler.sendToPlayer(player, new S2CSyncMapsPacket(maps));
        LOGGER.info("[战术兵棋] {} 请求刷新地图，当前 {} 张", player.getGameProfile().getName(), count);
        return count;
    }
}
