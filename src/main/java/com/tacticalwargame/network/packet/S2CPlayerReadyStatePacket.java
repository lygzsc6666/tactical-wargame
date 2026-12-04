package com.tacticalwargame.network.packet;

import com.tacticalwargame.client.ClientPacketHandlers;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** 就绪状态同步。 */
public class S2CPlayerReadyStatePacket {

    private final boolean selfReady;
    private final boolean opponentReady;

    public S2CPlayerReadyStatePacket(boolean selfReady, boolean opponentReady) {
        this.selfReady = selfReady;
        this.opponentReady = opponentReady;
    }

    public S2CPlayerReadyStatePacket(FriendlyByteBuf buf) {
        this.selfReady = buf.readBoolean();
        this.opponentReady = buf.readBoolean();
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeBoolean(this.selfReady);
        buf.writeBoolean(this.opponentReady);
    }

    public boolean selfReady() {
        return this.selfReady;
    }

    public boolean opponentReady() {
        return this.opponentReady;
    }

    public static void handle(S2CPlayerReadyStatePacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientPacketHandlers.handleReadyState(msg.selfReady(), msg.opponentReady())));
        ctx.setPacketHandled(true);
    }
}
