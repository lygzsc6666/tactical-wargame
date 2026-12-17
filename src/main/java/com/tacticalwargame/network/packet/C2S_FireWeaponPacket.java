package com.tacticalwargame.network.packet;

import com.tacticalwargame.combat.FireWeaponMode;
import com.tacticalwargame.combat.FireStrategy;
import com.tacticalwargame.combat.FireWeaponType;
import com.tacticalwargame.server.PrepManager;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * 开火指令：attackers 只包含本次框选的舰船。
 *
 * <p>AUTO：带 targets 列表，服务端自动分配目标并算提前量。<br>
 * MANUAL：targets 为空，aimX/aimY 就是玩家点击的海面落点。</p>
 */
public class C2S_FireWeaponPacket {

    private final List<Integer> attackers;
    private final List<Integer> targets;
    private final FireWeaponMode mode;
    private final FireStrategy strategy;
    private final FireWeaponType weapon;
    private final double aimX;
    private final double aimY;
    private final double torpedoDepth;
    private final double torpedoRange;

    public C2S_FireWeaponPacket(List<Integer> attackers, List<Integer> targets,
                                FireWeaponMode mode, FireStrategy strategy, FireWeaponType weapon,
                                double aimX, double aimY) {
        this(attackers, targets, mode, strategy, weapon, aimX, aimY, 0.0D, 0.0D);
    }

    public C2S_FireWeaponPacket(List<Integer> attackers, List<Integer> targets,
                                FireWeaponMode mode, FireStrategy strategy, FireWeaponType weapon,
                                double aimX, double aimY, double torpedoDepth, double torpedoRange) {
        this.attackers = attackers == null ? new ArrayList<>() : attackers;
        this.targets = targets == null ? new ArrayList<>() : targets;
        this.mode = mode == null ? FireWeaponMode.AUTO : mode;
        this.strategy = strategy == null ? FireStrategy.NEAREST : strategy;
        this.weapon = weapon == null ? FireWeaponType.MAIN_GUN : weapon;
        this.aimX = aimX;
        this.aimY = aimY;
        this.torpedoDepth = torpedoDepth;
        this.torpedoRange = torpedoRange;
    }

    public C2S_FireWeaponPacket(FriendlyByteBuf buf) {
        this.attackers = readIds(buf);
        this.targets = readIds(buf);
        this.mode = FireWeaponMode.byId(buf.readUtf(16));
        this.strategy = FireStrategy.byId(buf.readUtf(32));
        this.weapon = FireWeaponType.byId(buf.readUtf(16));
        this.aimX = buf.readDouble();
        this.aimY = buf.readDouble();
        this.torpedoDepth = buf.readDouble();
        this.torpedoRange = buf.readDouble();
    }

    private static List<Integer> readIds(FriendlyByteBuf buf) {
        int count = buf.readVarInt();
        List<Integer> ids = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            ids.add(buf.readVarInt());
        }
        return ids;
    }

    private static void writeIds(FriendlyByteBuf buf, List<Integer> ids) {
        buf.writeVarInt(ids.size());
        for (Integer id : ids) {
            buf.writeVarInt(id == null ? 0 : id);
        }
    }

    public void encode(FriendlyByteBuf buf) {
        writeIds(buf, this.attackers);
        writeIds(buf, this.targets);
        buf.writeUtf(this.mode.getId(), 16);
        buf.writeUtf(this.strategy.getId(), 32);
        buf.writeUtf(this.weapon.getId(), 16);
        buf.writeDouble(this.aimX);
        buf.writeDouble(this.aimY);
        buf.writeDouble(this.torpedoDepth);
        buf.writeDouble(this.torpedoRange);
    }

    public List<Integer> attackers() {
        return this.attackers;
    }

    public List<Integer> targets() {
        return this.targets;
    }

    public FireWeaponMode mode() {
        return this.mode;
    }

    public FireStrategy strategy() {
        return this.strategy;
    }

    public FireWeaponType weapon() {
        return this.weapon;
    }

    public double aimX() {
        return this.aimX;
    }

    public double aimY() {
        return this.aimY;
    }

    public double torpedoDepth() {
        return this.torpedoDepth;
    }

    public double torpedoRange() {
        return this.torpedoRange;
    }

    public static void handle(C2S_FireWeaponPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer sender = ctx.getSender();
            if (sender != null) {
                PrepManager.handleFire(sender, msg);
            }
        });
        ctx.setPacketHandled(true);
    }
}
