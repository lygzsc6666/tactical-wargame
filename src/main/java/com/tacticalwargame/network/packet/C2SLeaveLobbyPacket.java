package com.tacticalwargame.network.packet;

import com.tacticalwargame.server.LobbyManager;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class C2SLeaveLobbyPacket {

    public C2SLeaveLobbyPacket() {
    }

    public C2SLeaveLobbyPacket(FriendlyByteBuf buf) {
    }

    public void encode(FriendlyByteBuf buf) {
    }

    public static void handle(C2SLeaveLobbyPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer sender = ctx.getSender();
            if (sender != null) {
                LobbyManager.leave(sender);
            }
        });
        ctx.setPacketHandled(true);
    }
}
