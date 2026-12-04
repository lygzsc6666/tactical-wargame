package com.tacticalwargame.network.packet;

import com.tacticalwargame.client.ClientPacketHandlers;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class S2CStartGamePrepPacket {

    private final String challengerName;
    private final String targetName;

    public S2CStartGamePrepPacket(String challengerName, String targetName) {
        this.challengerName = challengerName;
        this.targetName = targetName;
    }

    public S2CStartGamePrepPacket(FriendlyByteBuf buf) {
        this.challengerName = buf.readUtf(64);
        this.targetName = buf.readUtf(64);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeUtf(this.challengerName, 64);
        buf.writeUtf(this.targetName, 64);
    }

    public String challengerName() {
        return this.challengerName;
    }

    public String targetName() {
        return this.targetName;
    }

    public static void handle(S2CStartGamePrepPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientPacketHandlers.handleStartGamePrep(msg.challengerName(), msg.targetName())));
        ctx.setPacketHandled(true);
    }
}
