package com.tacticalwargame.network.packet;

import com.tacticalwargame.client.ClientPacketHandlers;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** 开火结果：成功的船与失败原因分别回给客户端。 */
public class S2C_FireResultPacket {

    private final List<Integer> fired;
    private final List<String> failures;

    public S2C_FireResultPacket(List<Integer> fired, List<String> failures) {
        this.fired = fired == null ? new ArrayList<>() : fired;
        this.failures = failures == null ? new ArrayList<>() : failures;
    }

    public S2C_FireResultPacket(FriendlyByteBuf buf) {
        int firedCount = buf.readVarInt();
        List<Integer> f = new ArrayList<>(firedCount);
        for (int i = 0; i < firedCount; i++) {
            f.add(buf.readVarInt());
        }
        this.fired = f;

        int failCount = buf.readVarInt();
        List<String> fails = new ArrayList<>(failCount);
        for (int i = 0; i < failCount; i++) {
            fails.add(buf.readUtf(128));
        }
        this.failures = fails;
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(this.fired.size());
        for (Integer id : this.fired) {
            buf.writeVarInt(id == null ? 0 : id);
        }
        buf.writeVarInt(this.failures.size());
        for (String reason : this.failures) {
            buf.writeUtf(reason, 128);
        }
    }

    public List<Integer> fired() {
        return this.fired;
    }

    public List<String> failures() {
        return this.failures;
    }

    public static void handle(S2C_FireResultPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientPacketHandlers.handleFireResult(msg.fired(), msg.failures())));
        ctx.setPacketHandled(true);
    }
}
