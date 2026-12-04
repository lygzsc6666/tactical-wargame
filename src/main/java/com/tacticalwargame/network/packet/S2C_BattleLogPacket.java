package com.tacticalwargame.network.packet;

import com.tacticalwargame.client.ClientPacketHandlers;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** 单行战术日志（阵型 / 击沉 / 跨射等）。 */
public class S2C_BattleLogPacket {

    private final String line;

    public S2C_BattleLogPacket(String line) {
        this.line = line == null ? "" : line;
    }

    public S2C_BattleLogPacket(FriendlyByteBuf buf) {
        this.line = buf.readUtf(192);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeUtf(this.line, 192);
    }

    public String line() {
        return this.line;
    }

    public static void handle(S2C_BattleLogPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientPacketHandlers.handleBattleLog(msg.line())));
        ctx.setPacketHandled(true);
    }
}
