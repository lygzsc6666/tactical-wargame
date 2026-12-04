package com.tacticalwargame.network.packet;

import com.tacticalwargame.server.LobbyManager;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class C2SRespondChallengePacket {

    private final String challengerName;
    private final boolean accepted;

    public C2SRespondChallengePacket(String challengerName, boolean accepted) {
        this.challengerName = challengerName;
        this.accepted = accepted;
    }

    public C2SRespondChallengePacket(FriendlyByteBuf buf) {
        this.challengerName = buf.readUtf(64);
        this.accepted = buf.readBoolean();
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeUtf(this.challengerName, 64);
        buf.writeBoolean(this.accepted);
    }

    public String challengerName() {
        return this.challengerName;
    }

    public boolean isAccepted() {
        return this.accepted;
    }

    public static void handle(C2SRespondChallengePacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer sender = ctx.getSender();
            if (sender != null) {
                LobbyManager.respond(sender, msg.challengerName(), msg.isAccepted());
            }
        });
        ctx.setPacketHandled(true);
    }
}
