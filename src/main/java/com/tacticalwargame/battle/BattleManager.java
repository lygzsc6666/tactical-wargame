package com.tacticalwargame.battle;

import com.tacticalwargame.network.NetworkHandler;
import com.tacticalwargame.network.packet.S2C_BattleLogPacket;
import com.tacticalwargame.network.packet.S2C_BattleEndPacket;
import com.tacticalwargame.network.packet.S2C_ShellFiredPacket;
import com.tacticalwargame.network.packet.S2C_ShellImpactPacket;
import com.tacticalwargame.network.packet.S2CSyncShipPositionsPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 服务端战斗驱动器：每 tick 推进所有进行中的 BattleInstance，
 * 下发位置（每 2 tick）、战术日志、以及炮弹落点结算。
 */
public final class BattleManager {

    private static final Map<UUID, BattleInstance> BY_PLAYER = new HashMap<>();
    private static int syncCounter;

    private BattleManager() {
    }

    public static void start(BattleSession session, BattleInstance instance) {
        BY_PLAYER.put(session.getPlayerA(), instance);
        BY_PLAYER.put(session.getPlayerB(), instance);
        session.setStarted(true);
    }

    public static BattleInstance get(UUID playerId) {
        return playerId == null ? null : BY_PLAYER.get(playerId);
    }

    public static void remove(UUID playerId) {
        BattleInstance instance = BY_PLAYER.remove(playerId);
        if (instance != null) {
            BY_PLAYER.remove(instance.getPlayerA());
            BY_PLAYER.remove(instance.getPlayerB());
        }
    }

    public static void tick(MinecraftServer server) {
        if (BY_PLAYER.isEmpty()) {
            return;
        }
        double dt = 1.0D / 20.0D;
        // 战斗期间持续压住天气：雨天粒子会严重拖慢 MCEF 海图
        if (server.getTickCount() % 20 == 0) {
            for (net.minecraft.server.level.ServerLevel level : server.getAllLevels()) {
                level.setWeatherParameters(6000, 0, false, false);
            }
        }
        Set<BattleInstance> instances = new LinkedHashSet<>(BY_PLAYER.values());
        for (BattleInstance instance : instances) {
            instance.tick(dt);
            drainLogs(server, instance);
            drainImpacts(server, instance);
            drainTorpedoLaunches(server, instance);
            sendEndIfNeeded(server, instance);
        }

        syncCounter++;
        if (syncCounter % 2 != 0) {
            return;
        }
        for (BattleInstance instance : instances) {
            broadcast(server, instance);
        }
    }

    private static void drainLogs(MinecraftServer server, BattleInstance instance) {
        for (BattleInstance.BattleLog log : instance.drainLogs()) {
            if (log.recipient() == null) {
                // 公开战报（例如某舰沉没），双方都可见
                sendTo(server, instance.getPlayerA(), new S2C_BattleLogPacket(log.text()));
                sendTo(server, instance.getPlayerB(), new S2C_BattleLogPacket(log.text()));
            } else {
                // 指令型日志只发给所属方，敌方看不到
                sendTo(server, log.recipient(), new S2C_BattleLogPacket(log.text()));
            }
        }
    }

    private static void drainImpacts(MinecraftServer server, BattleInstance instance) {
        // 落点结算已在 tick 内完成，这里只负责广播
        for (BattleInstance.Impact impact : instance.drainImpacts()) {
            S2C_ShellImpactPacket packet = new S2C_ShellImpactPacket(impact.shellId(),
                    impact.x(), impact.y(), impact.hit(), impact.targetId(),
                    impact.damage(), impact.sunk());
            sendTo(server, instance.getPlayerA(), packet);
            sendTo(server, instance.getPlayerB(), packet);
        }
    }

    private static S2C_ShellFiredPacket buildTorpedoPacket(BattleInstance.TorpedoLaunch launch) {
        double endX = launch.startX() + launch.dirX() * launch.rangeM();
        double endY = launch.startY() + launch.dirY() * launch.rangeM();
        int ticks = (int) Math.ceil(launch.rangeM() / Math.max(0.5D, launch.speedMps()) * 20.0D);
        com.tacticalwargame.core.combat.WeaponProfile tp =
                com.tacticalwargame.combat.WeaponCatalog.get(launch.weaponId());
        double weak = tp == null ? 2900.0D : tp.torpedoWeakDetectM();
        double strong = tp == null ? 1015.0D : tp.torpedoStrongDetectM();
        double wake = tp == null ? 1.0D : tp.torpedoWakeScale();
        return new S2C_ShellFiredPacket(launch.id(), launch.attackerId(),
                launch.startX(), launch.startY(), endX, endY, Math.max(1, ticks), true, null,
                weak, strong, wake);
    }

    private static void drainTorpedoLaunches(MinecraftServer server, BattleInstance instance) {
        // 发射包只发给发射方；敌方在鱼雷进入弱发现距离时才收到揭示包
        for (BattleInstance.TorpedoLaunch launch : instance.drainTorpedoLaunches()) {
            S2C_ShellFiredPacket packet = buildTorpedoPacket(launch);
            if (launch.ownerId().equals(instance.getPlayerA())) {
                sendTo(server, instance.getPlayerA(), packet);
            } else if (launch.ownerId().equals(instance.getPlayerB())) {
                sendTo(server, instance.getPlayerB(), packet);
            }
        }
        for (BattleInstance.TorpedoLaunch reveal : instance.drainEnemyTorpedoReveals(instance.getPlayerA())) {
            sendTo(server, instance.getPlayerA(), buildTorpedoPacket(reveal));
        }
        for (BattleInstance.TorpedoLaunch reveal : instance.drainEnemyTorpedoReveals(instance.getPlayerB())) {
            sendTo(server, instance.getPlayerB(), buildTorpedoPacket(reveal));
        }
    }

    private static void sendEndIfNeeded(MinecraftServer server, BattleInstance instance) {
        BattleInstance.BattleReport report = instance.pollReport();
        if (report == null) {
            return;
        }
        S2C_BattleEndPacket packet = new S2C_BattleEndPacket(report.winnerSide(), report.reason(),
                report.killsA(), report.killsB(), report.damageA(), report.damageB());
        sendTo(server, instance.getPlayerA(), packet);
        sendTo(server, instance.getPlayerB(), packet);

        // WarTech 联动：按胜负发放研发点与银狮
        ServerPlayer a = server.getPlayerList().getPlayer(instance.getPlayerA());
        ServerPlayer b = server.getPlayerList().getPlayer(instance.getPlayerB());
        if (a != null) {
            com.tacticalwargame.compat.WarTechBridge.reward(a, report.winnerSide() == 0);
        }
        if (b != null) {
            com.tacticalwargame.compat.WarTechBridge.reward(b, report.winnerSide() == 1);
        }
    }

    /** 立刻给双方各发一次快照（开局时用）。 */
    public static void broadcastNow(MinecraftServer server, BattleInstance instance) {
        broadcast(server, instance);
    }

    private static void broadcast(MinecraftServer server, BattleInstance instance) {
        sendSnapshot(server, instance, instance.getPlayerA());
        sendSnapshot(server, instance, instance.getPlayerB());
        sendPlanes(server, instance);
    }

    private static void sendPlanes(MinecraftServer server, BattleInstance instance) {
        if (instance.getPlanes().isEmpty()) {
            return;
        }
        for (java.util.UUID id : new java.util.UUID[]{instance.getPlayerA(), instance.getPlayerB()}) {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player == null) {
                continue;
            }
            java.util.List<com.tacticalwargame.network.packet.S2C_SyncPlanesPacket.Entry> list =
                    new java.util.ArrayList<>();
            for (com.tacticalwargame.battle.ReconPlane plane : instance.getPlanes()) {
                list.add(new com.tacticalwargame.network.packet.S2C_SyncPlanesPacket.Entry(
                        plane.getId(), plane.getX(), plane.getY(), plane.isHighAltitude(),
                        (int) plane.remainingTicks(instance.getTicks()),
                        plane.getOwner().equals(id)));
            }
            NetworkHandler.sendToPlayer(player,
                    new com.tacticalwargame.network.packet.S2C_SyncPlanesPacket(list));
        }
    }

    private static void sendSnapshot(MinecraftServer server, BattleInstance instance, UUID playerId) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerId);
        if (player == null) {
            return;
        }
        NetworkHandler.sendToPlayer(player,
                new S2CSyncShipPositionsPacket(instance.snapshotsFor(playerId)));
    }

    private static void sendTo(MinecraftServer server, UUID playerId, Object packet) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerId);
        if (player == null) {
            return;
        }
        NetworkHandler.sendToPlayer(player, packet);
    }
}
