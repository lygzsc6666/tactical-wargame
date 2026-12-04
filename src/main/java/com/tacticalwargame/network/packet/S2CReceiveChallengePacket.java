package com.tacticalwargame.network.packet;

import com.tacticalwargame.client.ClientPacketHandlers;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class S2CReceiveChallengePacket {

    private final String challengerName;

    public S2CReceiveChallengePacket(String challengerName) {
        this.challengerName = challengerName;
    }

    public S2CReceiveChallengePacket(FriendlyByteBuf buf) {
        this.challengerName = buf.readUtf(64);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeUtf(this.challengerName, 64);
    }

    public String challengerName() {
        return this.challengerName;
    }

    public static void handle(S2CReceiveChallengePacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientPacketHandlers.handleReceiveChallenge(msg.challengerName())));
        ctx.setPacketHandled(true);
    }
}
