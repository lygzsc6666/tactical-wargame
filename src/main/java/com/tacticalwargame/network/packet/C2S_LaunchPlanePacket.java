package com.tacticalwargame.network.packet;

import com.tacticalwargame.server.PrepManager;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** 客户端请求放飞水上侦察机。 */
public class C2S_LaunchPlanePacket {

    private final int shipId;
    private final double x;
    private final double y;
    private final boolean highAltitude;

    public C2S_LaunchPlanePacket(int shipId, double x, double y, boolean highAltitude) {
        this.shipId = shipId;
        this.x = x;
        this.y = y;
        this.highAltitude = highAltitude;
    }

    public C2S_LaunchPlanePacket(FriendlyByteBuf buf) {
        this.shipId = buf.readVarInt();
        this.x = buf.readDouble();
        this.y = buf.readDouble();
        this.highAltitude = buf.readBoolean();
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(this.shipId);
        buf.writeDouble(this.x);
        buf.writeDouble(this.y);
        buf.writeBoolean(this.highAltitude);
    }

    public static void handle(C2S_LaunchPlanePacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer sender = ctx.getSender();
            if (sender != null) {
                PrepManager.launchPlane(sender, msg.shipId, msg.x, msg.y, msg.highAltitude);
            }
        });
        ctx.setPacketHandled(true);
    }
}
