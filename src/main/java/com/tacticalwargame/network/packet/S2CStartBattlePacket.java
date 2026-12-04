package com.tacticalwargame.network.packet;

import com.tacticalwargame.client.ClientPacketHandlers;
import com.tacticalwargame.map.MapConfig;
import com.tacticalwargame.map.MapRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** 双方就绪：下发最终地图，客户端切到战术海图。 */
public class S2CStartBattlePacket {

    private static final int MAX_JSON = 1 << 20;

    private final MapConfig map;
    private final int side;

    public S2CStartBattlePacket(MapConfig map, int side) {
        this.map = map;
        this.side = side;
    }

    public S2CStartBattlePacket(FriendlyByteBuf buf) {
        this.map = MapRegistry.gson().fromJson(buf.readUtf(MAX_JSON), MapConfig.class);
        this.side = buf.readVarInt();
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeUtf(MapRegistry.gson().toJson(this.map), MAX_JSON);
        buf.writeVarInt(this.side);
    }

    public MapConfig map() {
        return this.map;
    }

    /** 0 = A 方（蓝），1 = B 方（红）。 */
    public int side() {
        return this.side;
    }

    public static void handle(S2CStartBattlePacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientPacketHandlers.handleStartBattle(msg.map(), msg.side())));
        ctx.setPacketHandled(true);
    }
}
