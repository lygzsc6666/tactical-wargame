package com.tacticalwargame.network.packet;

import com.google.gson.reflect.TypeToken;
import com.tacticalwargame.client.ClientPacketHandlers;
import com.tacticalwargame.map.MapConfig;
import com.tacticalwargame.map.MapRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * 下发完整地图列表（含岛屿多边形）。为省事直接用一个 JSON 字符串承载，
 * 客户端再用 Gson 反序列化回 List&lt;MapConfig&gt;。
 */
public class S2CSyncMapsPacket {

    private static final Type LIST_TYPE = new TypeToken<List<MapConfig>>() {
    }.getType();
    private static final int MAX_JSON_LENGTH = 1 << 20;

    private final List<MapConfig> maps;

    public S2CSyncMapsPacket(List<MapConfig> maps) {
        this.maps = maps == null ? new ArrayList<>() : maps;
    }

    public S2CSyncMapsPacket(FriendlyByteBuf buf) {
        String json = buf.readUtf(MAX_JSON_LENGTH);
        List<MapConfig> parsed = MapRegistry.gson().fromJson(json, LIST_TYPE);
        this.maps = parsed == null ? new ArrayList<>() : parsed;
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeUtf(MapRegistry.gson().toJson(this.maps, LIST_TYPE), MAX_JSON_LENGTH);
    }

    public List<MapConfig> maps() {
        return this.maps;
    }

    public static void handle(S2CSyncMapsPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientPacketHandlers.handleSyncMaps(msg.maps())));
        ctx.setPacketHandled(true);
    }
}
