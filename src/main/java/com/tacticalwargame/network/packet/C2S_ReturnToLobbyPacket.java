package com.tacticalwargame.network.packet;

import com.tacticalwargame.server.PrepManager;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** 战后结算点「返回大厅」：服务端销毁战斗实例并清理对局。 */
public class C2S_ReturnToLobbyPacket {

    public C2S_ReturnToLobbyPacket() {
    }

    public C2S_ReturnToLobbyPacket(FriendlyByteBuf buf) {
    }

    public void encode(FriendlyByteBuf buf) {
    }

    public static void handle(C2S_ReturnToLobbyPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer sender = ctx.getSender();
            if (sender != null) {
                PrepManager.returnToLobby(sender);
            }
        });
        ctx.setPacketHandled(true);
    }
}
