package com.tacticalwargame.network.packet;

import com.tacticalwargame.client.ClientPacketHandlers;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** 战斗结束：胜方 0=A / 1=B / -1=平局，附带双方战报。 */
public class S2C_BattleEndPacket {

    private final int winnerSide;
    private final String reason;
    private final int killsA;
    private final int killsB;
    private final double damageA;
    private final double damageB;

    public S2C_BattleEndPacket(int winnerSide, String reason,
                               int killsA, int killsB, double damageA, double damageB) {
        this.winnerSide = winnerSide;
        this.reason = reason == null ? "" : reason;
        this.killsA = killsA;
        this.killsB = killsB;
        this.damageA = damageA;
        this.damageB = damageB;
    }

    public S2C_BattleEndPacket(FriendlyByteBuf buf) {
        this.winnerSide = buf.readVarInt();
        this.reason = buf.readUtf(64);
        this.killsA = buf.readVarInt();
        this.killsB = buf.readVarInt();
        this.damageA = buf.readDouble();
        this.damageB = buf.readDouble();
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(this.winnerSide);
        buf.writeUtf(this.reason, 64);
        buf.writeVarInt(this.killsA);
        buf.writeVarInt(this.killsB);
        buf.writeDouble(this.damageA);
        buf.writeDouble(this.damageB);
    }

    public int winnerSide() {
        return this.winnerSide;
    }

    public String reason() {
        return this.reason;
    }

    public int killsA() {
        return this.killsA;
    }

    public int killsB() {
        return this.killsB;
    }

    public double damageA() {
        return this.damageA;
    }

    public double damageB() {
        return this.damageB;
    }

    public static void handle(S2C_BattleEndPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientPacketHandlers.handleBattleEnd(msg)));
        ctx.setPacketHandled(true);
    }
}
