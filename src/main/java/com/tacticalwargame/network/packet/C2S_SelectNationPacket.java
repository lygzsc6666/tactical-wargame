package com.tacticalwargame.network.packet;

import com.tacticalwargame.server.PrepManager;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 预留：选择国家。当前 UI 未开放，服务端收到后会记录到 BattleSession，
 * 供后续 NationSelectScreen 使用。
 */
public class C2S_SelectNationPacket {

    private final String nationId;

    public C2S_SelectNationPacket(String nationId) {
        this.nationId = nationId == null ? "" : nationId;
    }

    public C2S_SelectNationPacket(FriendlyByteBuf buf) {
        this.nationId = buf.readUtf(64);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeUtf(this.nationId, 64);
    }

    public String nationId() {
        return this.nationId;
    }

    public static void handle(C2S_SelectNationPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer sender = ctx.getSender();
            if (sender != null) {
                PrepManager.selectNation(sender, msg.nationId());
            }
        });
        ctx.setPacketHandled(true);
    }
}
