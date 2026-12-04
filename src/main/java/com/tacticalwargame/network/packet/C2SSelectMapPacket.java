package com.tacticalwargame.network.packet;

import com.tacticalwargame.server.PrepManager;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 客户端选定地图：服务端记录双方选择并广播 S2C_SyncMapSelectionPacket。
 */
public class C2SSelectMapPacket {

    private final String mapId;

    public C2SSelectMapPacket(String mapId) {
        this.mapId = mapId;
    }

    public C2SSelectMapPacket(FriendlyByteBuf buf) {
        this.mapId = buf.readUtf(64);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeUtf(this.mapId, 64);
    }

    public String mapId() {
        return this.mapId;
    }

    public static void handle(C2SSelectMapPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer sender = ctx.getSender();
            if (sender != null) {
                PrepManager.selectMap(sender, msg.mapId());
            }
        });
        ctx.setPacketHandled(true);
    }
}
