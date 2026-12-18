package com.tacticalwargame.network.packet;

import com.tacticalwargame.server.PrepManager;
import com.tacticalwargame.ship.SelectedShip;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** 客户端提交配兵清单，等待服务端校验回 Ack。 */
public class C2S_FleetCompositionPacket {

    private final List<SelectedShip> ships;

    public C2S_FleetCompositionPacket(List<SelectedShip> ships) {
        this.ships = ships == null ? new ArrayList<>() : ships;
    }

    public C2S_FleetCompositionPacket(FriendlyByteBuf buf) {
        int count = buf.readVarInt();
        List<SelectedShip> list = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            list.add(new SelectedShip(buf.readUtf(64), buf.readVarInt(), buf.readDouble()));
        }
        this.ships = list;
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(this.ships.size());
        for (SelectedShip ship : this.ships) {
            buf.writeUtf(ship.getModelId(), 64);
            buf.writeVarInt(ship.getCount());
            buf.writeDouble(ship.getAmmoLoad());
        }
    }

    public List<SelectedShip> ships() {
        return this.ships;
    }

    public static void handle(C2S_FleetCompositionPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer sender = ctx.getSender();
            if (sender != null) {
                PrepManager.submitFleet(sender, msg.ships());
            }
        });
        ctx.setPacketHandled(true);
    }
}
