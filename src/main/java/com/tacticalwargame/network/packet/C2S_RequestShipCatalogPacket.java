package com.tacticalwargame.network.packet;

import com.tacticalwargame.server.PrepManager;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** 客户端请求舰船目录（打开配兵界面时发）。 */
public class C2S_RequestShipCatalogPacket {

    private final String nationId;

    public C2S_RequestShipCatalogPacket() {
        this("");
    }

    public C2S_RequestShipCatalogPacket(String nationId) {
        this.nationId = nationId == null ? "" : nationId;
    }

    public C2S_RequestShipCatalogPacket(FriendlyByteBuf buf) {
        this.nationId = buf.readUtf(32);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeUtf(this.nationId, 32);
    }

    public String nationId() {
        return this.nationId;
    }

    public static void handle(C2S_RequestShipCatalogPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer sender = ctx.getSender();
            if (sender != null) {
                PrepManager.sendCatalog(sender, msg.nationId());
            }
        });
        ctx.setPacketHandled(true);
    }
}
