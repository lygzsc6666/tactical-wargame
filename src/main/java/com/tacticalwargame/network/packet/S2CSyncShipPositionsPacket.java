package com.tacticalwargame.network.packet;

import com.tacticalwargame.client.ClientPacketHandlers;
import com.tacticalwargame.ship.ShipSnapshot;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** 服务端定期同步可见舰船位置。 */
public class S2CSyncShipPositionsPacket {

    private final List<ShipSnapshot> ships;

    public S2CSyncShipPositionsPacket(List<ShipSnapshot> ships) {
        this.ships = ships == null ? new ArrayList<>() : ships;
    }

    public S2CSyncShipPositionsPacket(FriendlyByteBuf buf) {
        int count = buf.readVarInt();
        List<ShipSnapshot> list = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            int id = buf.readVarInt();
            String modelId = buf.readUtf(64);
            boolean mine = buf.readBoolean();
            double x = buf.readDouble();
            double y = buf.readDouble();
            double heading = buf.readDouble();
            double speed = buf.readDouble();
            boolean grounded = buf.readBoolean();
            double hullLength = buf.readDouble();
            boolean hasTarget = buf.readBoolean();
            double targetX = buf.readDouble();
            double targetY = buf.readDouble();
            double hp = buf.readDouble();
            double maxHp = buf.readDouble();
            double buoyancy = buf.readDouble();
            double floodRate = buf.readDouble();
            int mainGunCooldown = buf.readVarInt();
            int mainGunAmmo = buf.readVarInt();
            int torpedoAmmo = buf.readVarInt();
            boolean ai = buf.readBoolean();
            int vis = buf.readVarInt();
            ShipSnapshot snap = new ShipSnapshot(id, modelId, mine, x, y, heading, speed, grounded, hullLength,
                    hasTarget, targetX, targetY, hp, maxHp,
                    mainGunCooldown, mainGunAmmo, torpedoAmmo, ai, vis, buoyancy, floodRate);
            snap.setFireCount(buf.readVarInt());
            snap.setTorpedoWeaponId(buf.readUtf(64));
            list.add(snap);
        }
        this.ships = list;
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(this.ships.size());
        for (ShipSnapshot ship : this.ships) {
            buf.writeVarInt(ship.getId());
            buf.writeUtf(ship.getModelId(), 64);
            buf.writeBoolean(ship.isMine());
            buf.writeDouble(ship.getX());
            buf.writeDouble(ship.getY());
            buf.writeDouble(ship.getHeading());
            buf.writeDouble(ship.getSpeed());
            buf.writeBoolean(ship.isGrounded());
            buf.writeDouble(ship.getHullLength());
            buf.writeBoolean(ship.hasFormationTarget());
            buf.writeDouble(ship.getFormationTargetX());
            buf.writeDouble(ship.getFormationTargetY());
            buf.writeDouble(ship.getHp());
            buf.writeDouble(ship.getMaxHp());
            buf.writeDouble(ship.getBuoyancy());
            buf.writeDouble(ship.getFloodRate());
            buf.writeVarInt(ship.getMainGunCooldown());
            buf.writeVarInt(ship.getMainGunAmmo());
            buf.writeVarInt(ship.getTorpedoAmmo());
            buf.writeBoolean(ship.isAi());
            buf.writeVarInt(ship.getVisibility());
            buf.writeVarInt(ship.getFireCount());
            buf.writeUtf(ship.getTorpedoWeaponId() == null ? "" : ship.getTorpedoWeaponId(), 64);
        }
    }

    public List<ShipSnapshot> ships() {
        return this.ships;
    }

    public static void handle(S2CSyncShipPositionsPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientPacketHandlers.handleSyncShipPositions(msg.ships())));
        ctx.setPacketHandled(true);
    }
}
