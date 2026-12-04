package com.tacticalwargame.network.packet;

import com.tacticalwargame.client.ClientPacketHandlers;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** 配兵校验结果：accepted + 原因。 */
public class S2C_FleetCompositionAckPacket {

    private final boolean accepted;
    private final String reason;

    public S2C_FleetCompositionAckPacket(boolean accepted, String reason) {
        this.accepted = accepted;
        this.reason = reason == null ? "" : reason;
    }

    public S2C_FleetCompositionAckPacket(FriendlyByteBuf buf) {
        this.accepted = buf.readBoolean();
        this.reason = buf.readUtf(256);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeBoolean(this.accepted);
        buf.writeUtf(this.reason, 256);
    }

    public boolean accepted() {
        return this.accepted;
    }

    public String reason() {
        return this.reason;
    }

    public static void handle(S2C_FleetCompositionAckPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientPacketHandlers.handleFleetCompositionAck(msg.accepted(), msg.reason())));
        ctx.setPacketHandled(true);
    }
}
