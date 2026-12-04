package com.tacticalwargame.network.packet;

import com.tacticalwargame.client.ClientPacketHandlers;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** 炮弹落点结算：水柱 / 命中 / 击沉。 */
public class S2C_ShellImpactPacket {

    private final long shellId;
    private final double x;
    private final double y;
    private final boolean hit;
    private final int targetId;
    private final double damage;
    private final boolean sunk;

    public S2C_ShellImpactPacket(long shellId, double x, double y, boolean hit,
                                 int targetId, double damage, boolean sunk) {
        this.shellId = shellId;
        this.x = x;
        this.y = y;
        this.hit = hit;
        this.targetId = targetId;
        this.damage = damage;
        this.sunk = sunk;
    }

    public S2C_ShellImpactPacket(FriendlyByteBuf buf) {
        this.shellId = buf.readVarLong();
        this.x = buf.readDouble();
        this.y = buf.readDouble();
        this.hit = buf.readBoolean();
        this.targetId = buf.readVarInt();
        this.damage = buf.readDouble();
        this.sunk = buf.readBoolean();
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarLong(this.shellId);
        buf.writeDouble(this.x);
        buf.writeDouble(this.y);
        buf.writeBoolean(this.hit);
        buf.writeVarInt(this.targetId);
        buf.writeDouble(this.damage);
        buf.writeBoolean(this.sunk);
    }

    public long shellId() {
        return this.shellId;
    }

    public double x() {
        return this.x;
    }

    public double y() {
        return this.y;
    }

    public boolean hit() {
        return this.hit;
    }

    public int targetId() {
        return this.targetId;
    }

    public double damage() {
        return this.damage;
    }

    public boolean sunk() {
        return this.sunk;
    }

    public static void handle(S2C_ShellImpactPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientPacketHandlers.handleShellImpact(msg)));
        ctx.setPacketHandled(true);
    }
}
