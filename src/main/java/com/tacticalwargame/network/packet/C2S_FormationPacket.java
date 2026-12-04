package com.tacticalwargame.network.packet;

import com.tacticalwargame.server.PrepManager;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** 结阵指令：只对本次框选的船生效。 */
public class C2S_FormationPacket {

    private final List<Integer> shipIds;
    private final String formationType;
    private final int flagshipId;
    private final double anchorX;
    private final double anchorY;
    private final double heading;

    public C2S_FormationPacket(List<Integer> shipIds, String formationType, int flagshipId,
                               double anchorX, double anchorY, double heading) {
        this.shipIds = shipIds == null ? new ArrayList<>() : shipIds;
        this.formationType = formationType == null ? "" : formationType;
        this.flagshipId = flagshipId;
        this.anchorX = anchorX;
        this.anchorY = anchorY;
        this.heading = heading;
    }

    public C2S_FormationPacket(FriendlyByteBuf buf) {
        int count = buf.readVarInt();
        List<Integer> ids = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            ids.add(buf.readVarInt());
        }
        this.shipIds = ids;
        this.formationType = buf.readUtf(32);
        this.flagshipId = buf.readVarInt();
        this.anchorX = buf.readDouble();
        this.anchorY = buf.readDouble();
        this.heading = buf.readDouble();
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(this.shipIds.size());
        for (Integer id : this.shipIds) {
            buf.writeVarInt(id == null ? 0 : id);
        }
        buf.writeUtf(this.formationType, 32);
        buf.writeVarInt(this.flagshipId);
        buf.writeDouble(this.anchorX);
        buf.writeDouble(this.anchorY);
        buf.writeDouble(this.heading);
    }

    public List<Integer> shipIds() {
        return this.shipIds;
    }

    public String formationType() {
        return this.formationType;
    }

    public int flagshipId() {
        return this.flagshipId;
    }

    public double anchorX() {
        return this.anchorX;
    }

    public double anchorY() {
        return this.anchorY;
    }

    public double heading() {
        return this.heading;
    }

    public static void handle(C2S_FormationPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer sender = ctx.getSender();
            if (sender != null) {
                PrepManager.handleFormation(sender, msg);
            }
        });
        ctx.setPacketHandled(true);
    }
}
