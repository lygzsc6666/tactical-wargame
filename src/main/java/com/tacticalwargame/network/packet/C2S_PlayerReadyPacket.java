package com.tacticalwargame.network.packet;

import com.tacticalwargame.server.PrepManager;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** “我已准备”——无参数，配兵内容由先前的 C2S_FleetCompositionPacket 提供。 */
public class C2S_PlayerReadyPacket {

    public C2S_PlayerReadyPacket() {
    }

    public C2S_PlayerReadyPacket(FriendlyByteBuf buf) {
    }

    public void encode(FriendlyByteBuf buf) {
    }

    public static void handle(C2S_PlayerReadyPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer sender = ctx.getSender();
            if (sender != null) {
                PrepManager.playerReady(sender);
            }
        });
        ctx.setPacketHandled(true);
    }
}
