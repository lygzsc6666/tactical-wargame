package com.tacticalwargame.network.packet;

import com.tacticalwargame.client.ClientPacketHandlers;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 炮弹发射（只发一次）：客户端自己按 flightTicks 插值，绝不逐 tick 同步坐标。
 */
public class S2C_ShellFiredPacket {

    private final long shellId;
    private final int attackerId;
    private final double startX;
    private final double startY;
    private final double targetX;
    private final double targetY;
    private final int flightTicks;
    private final boolean torpedo;
    private final float[] curve;
    private final double weakM;
    private final double strongM;
    private final double wakeScale;

    public S2C_ShellFiredPacket(long shellId, int attackerId, double startX, double startY,
                                double targetX, double targetY, int flightTicks, boolean torpedo,
                                float[] curve) {
        this(shellId, attackerId, startX, startY, targetX, targetY, flightTicks, torpedo, curve,
                0.0D, 0.0D, 1.0D);
    }

    public S2C_ShellFiredPacket(long shellId, int attackerId, double startX, double startY,
                                double targetX, double targetY, int flightTicks, boolean torpedo,
                                float[] curve, double weakM, double strongM, double wakeScale) {
        this.shellId = shellId;
        this.attackerId = attackerId;
        this.startX = startX;
        this.startY = startY;
        this.targetX = targetX;
        this.targetY = targetY;
        this.flightTicks = flightTicks;
        this.torpedo = torpedo;
        this.curve = curve == null ? new float[]{0.25f, 0.5f, 0.75f, 1.0f} : curve;
        this.weakM = weakM;
        this.strongM = strongM;
        this.wakeScale = wakeScale;
    }

    public S2C_ShellFiredPacket(FriendlyByteBuf buf) {
        this.shellId = buf.readVarLong();
        this.attackerId = buf.readVarInt();
        this.startX = buf.readDouble();
        this.startY = buf.readDouble();
        this.targetX = buf.readDouble();
        this.targetY = buf.readDouble();
        this.flightTicks = buf.readVarInt();
        this.torpedo = buf.readBoolean();
        int curveLen = buf.readVarInt();
        this.curve = new float[Math.max(0, Math.min(16, curveLen))];
        for (int i = 0; i < this.curve.length; i++) {
            this.curve[i] = buf.readFloat();
        }
        this.weakM = buf.readDouble();
        this.strongM = buf.readDouble();
        this.wakeScale = buf.readDouble();
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarLong(this.shellId);
        buf.writeVarInt(this.attackerId);
        buf.writeDouble(this.startX);
        buf.writeDouble(this.startY);
        buf.writeDouble(this.targetX);
        buf.writeDouble(this.targetY);
        buf.writeVarInt(this.flightTicks);
        buf.writeBoolean(this.torpedo);
        buf.writeVarInt(this.curve.length);
        for (float v : this.curve) {
            buf.writeFloat(v);
        }
        buf.writeDouble(this.weakM);
        buf.writeDouble(this.strongM);
        buf.writeDouble(this.wakeScale);
    }

    public long shellId() {
        return this.shellId;
    }

    public int attackerId() {
        return this.attackerId;
    }

    public double startX() {
        return this.startX;
    }

    public double startY() {
        return this.startY;
    }

    public double targetX() {
        return this.targetX;
    }

    public double targetY() {
        return this.targetY;
    }

    public int flightTicks() {
        return this.flightTicks;
    }

    public float[] curve() {
        return this.curve;
    }

    public boolean torpedo() {
        return this.torpedo;
    }

    public double weakM() {
        return this.weakM;
    }

    public double strongM() {
        return this.strongM;
    }

    public double wakeScale() {
        return this.wakeScale;
    }

    public static void handle(S2C_ShellFiredPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientPacketHandlers.handleShellFired(msg)));
        ctx.setPacketHandled(true);
    }
}
