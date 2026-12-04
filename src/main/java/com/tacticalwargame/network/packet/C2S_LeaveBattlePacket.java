package com.tacticalwargame.network.packet;

import com.tacticalwargame.server.PrepManager;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** 玩家在战术海图点「放弃并退出」时发送：清掉战斗与对局记录。 */
public class C2S_LeaveBattlePacket {

    public C2S_LeaveBattlePacket() {
    }

    public C2S_LeaveBattlePacket(FriendlyByteBuf buf) {
    }

    public void encode(FriendlyByteBuf buf) {
    }

    public static void handle(C2S_LeaveBattlePacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer sender = ctx.getSender();
            if (sender != null) {
                PrepManager.leaveBattle(sender);
            }
        });
        ctx.setPacketHandled(true);
    }
}
