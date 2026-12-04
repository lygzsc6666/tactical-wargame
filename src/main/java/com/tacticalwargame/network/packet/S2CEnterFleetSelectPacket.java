package com.tacticalwargame.network.packet;

import com.tacticalwargame.client.ClientPacketHandlers;
import com.tacticalwargame.map.MapConfig;
import com.tacticalwargame.map.MapRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** 服务端确认进入配兵：下发容量与最终地图。 */
public class S2CEnterFleetSelectPacket {

    private static final int MAX_JSON = 1 << 20;

    private final int maxCapacity;
    private final MapConfig map;

    public S2CEnterFleetSelectPacket(int maxCapacity, String mapJson) {
        this.maxCapacity = maxCapacity;
        this.map = MapRegistry.gson().fromJson(mapJson, MapConfig.class);
    }

    public S2CEnterFleetSelectPacket(int maxCapacity, MapConfig map) {
        this.maxCapacity = maxCapacity;
        this.map = map;
    }

    public S2CEnterFleetSelectPacket(FriendlyByteBuf buf) {
        this.maxCapacity = buf.readVarInt();
        this.map = MapRegistry.gson().fromJson(buf.readUtf(MAX_JSON), MapConfig.class);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(this.maxCapacity);
        buf.writeUtf(MapRegistry.gson().toJson(this.map), MAX_JSON);
    }

    public int maxCapacity() {
        return this.maxCapacity;
    }

    public MapConfig map() {
        return this.map;
    }

    public static void handle(S2CEnterFleetSelectPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientPacketHandlers.handleEnterFleetSelect(msg.maxCapacity(), msg.map())));
        ctx.setPacketHandled(true);
    }
}
