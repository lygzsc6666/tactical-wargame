package com.tacticalwargame.network.packet;

import com.tacticalwargame.client.ClientPacketHandlers;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public class S2CSyncLobbyStatePacket {

    private final List<String> waitingPlayerNames;

    public S2CSyncLobbyStatePacket(List<String> waitingPlayerNames) {
        this.waitingPlayerNames = new ArrayList<>(waitingPlayerNames);
    }

    public S2CSyncLobbyStatePacket(FriendlyByteBuf buf) {
        this.waitingPlayerNames = buf.readList(b -> b.readUtf(64));
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeCollection(this.waitingPlayerNames, (b, name) -> b.writeUtf(name, 64));
    }

    public List<String> waitingPlayerNames() {
        return this.waitingPlayerNames;
    }

    public static void handle(S2CSyncLobbyStatePacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientPacketHandlers.handleSyncLobbyState(msg.waitingPlayerNames())));
        ctx.setPacketHandled(true);
    }
}
