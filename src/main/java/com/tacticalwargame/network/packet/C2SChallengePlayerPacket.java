package com.tacticalwargame.network.packet;

import com.tacticalwargame.server.LobbyManager;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class C2SChallengePlayerPacket {

    private final String targetPlayerName;

    public C2SChallengePlayerPacket(String targetPlayerName) {
        this.targetPlayerName = targetPlayerName;
    }

    public C2SChallengePlayerPacket(FriendlyByteBuf buf) {
        this.targetPlayerName = buf.readUtf(64);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeUtf(this.targetPlayerName, 64);
    }

    public String targetPlayerName() {
        return this.targetPlayerName;
    }

    public static void handle(C2SChallengePlayerPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer sender = ctx.getSender();
            if (sender != null) {
                LobbyManager.challenge(sender, msg.targetPlayerName());
            }
        });
        ctx.setPacketHandled(true);
    }
}
