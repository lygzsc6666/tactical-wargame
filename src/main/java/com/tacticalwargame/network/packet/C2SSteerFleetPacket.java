package com.tacticalwargame.network.packet;

import com.tacticalwargame.server.PrepManager;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** 客户端拖出航向箭头后下发的编队指令。 */
public class C2SSteerFleetPacket {

    private final List<Integer> shipIds;
    private final double heading;
    private final double speed;

    public C2SSteerFleetPacket(List<Integer> shipIds, double heading, double speed) {
        this.shipIds = shipIds == null ? new ArrayList<>() : shipIds;
        this.heading = heading;
        this.speed = speed;
    }

    public C2SSteerFleetPacket(FriendlyByteBuf buf) {
        this.shipIds = buf.readList(FriendlyByteBuf::readVarInt);
        this.heading = buf.readDouble();
        this.speed = buf.readDouble();
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeCollection(this.shipIds, FriendlyByteBuf::writeVarInt);
        buf.writeDouble(this.heading);
        buf.writeDouble(this.speed);
    }

    public List<Integer> shipIds() {
        return this.shipIds;
    }

    public double heading() {
        return this.heading;
    }

    public double speed() {
        return this.speed;
    }

    public static void handle(C2SSteerFleetPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer sender = ctx.getSender();
            if (sender != null) {
                PrepManager.steerFleet(sender, msg.shipIds(), msg.heading(), msg.speed());
            }
        });
        ctx.setPacketHandled(true);
    }
}
