package com.tacticalwargame.server;

import com.mojang.logging.LogUtils;
import com.tacticalwargame.battle.BattleInstance;
import com.tacticalwargame.battle.BattleManager;
import com.tacticalwargame.battle.BattleSession;
import com.tacticalwargame.battle.SessionManager;
import com.tacticalwargame.map.MapConfig;
import com.tacticalwargame.map.MapRegistry;
import com.tacticalwargame.network.NetworkHandler;
import com.tacticalwargame.network.packet.S2CEnterFleetSelectPacket;
import com.tacticalwargame.network.packet.S2C_FleetCompositionAckPacket;
import com.tacticalwargame.network.packet.S2CPlayerReadyStatePacket;
import com.tacticalwargame.network.packet.C2S_LeaveBattlePacket;
import com.tacticalwargame.network.packet.S2CStartGamePrepPacket;
import com.tacticalwargame.network.packet.S2CStartBattlePacket;
import com.tacticalwargame.network.packet.S2CSyncMapSelectionPacket;
import com.tacticalwargame.ship.NationDef;
import com.tacticalwargame.combat.FireWeaponMode;
import com.tacticalwargame.combat.FireWeaponType;
import com.tacticalwargame.combat.ShellProjectile;
import com.tacticalwargame.network.packet.C2S_FireWeaponPacket;
import com.tacticalwargame.network.packet.C2S_FormationPacket;
import com.tacticalwargame.network.packet.S2C_FireResultPacket;
import com.tacticalwargame.network.packet.S2C_ShellFiredPacket;
import com.tacticalwargame.ship.FormationType;
import com.tacticalwargame.ship.FormationUtil;
import com.tacticalwargame.ship.SelectedShip;
import com.tacticalwargame.ship.ShipCatalog;
import com.tacticalwargame.ship.ShipClassDef;
import com.tacticalwargame.ship.ShipModelDef;
import com.tacticalwargame.network.packet.S2C_SyncShipCatalogPacket;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.server.ServerLifecycleHooks;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 准备阶段的服务端流程：选图 → 提交配兵 → 进入配兵 → 双方就绪 → 开局。
 * 只调用已有的 BattleSession / MapRegistry，不改动 LobbyManager。
 */
public final class PrepManager {

    private static final Logger LOGGER = LogUtils.getLogger();
    /** 单方舰船数量上限，防止有人提交 9999 艘。 */
    private static final int MAX_SHIPS_PER_SIDE = 40;

    private PrepManager() {
    }

    // ---------------------------------------------------------------- 选图

    public static void selectMap(ServerPlayer player, String mapId) {
        BattleSession session = SessionManager.get(player.getUUID());
        if (session == null) {
            player.sendSystemMessage(Component.literal("§c[战术兵棋] 没有进行中的对局"));
            return;
        }
        MapConfig map = MapRegistry.get(mapId);
        if (map == null) {
            player.sendSystemMessage(Component.literal("§c[战术兵棋] 地图不存在：" + mapId));
            return;
        }
        session.selectMap(player.getUUID(), mapId);
        if (session.isDebug()) {
            // 单人靶场：对手自动选同一张图
            session.selectMap(session.getPlayerB(), mapId);
        }
        broadcastSelection(session);
    }

    /** 双方选的必须是同一张图。 */
    public static boolean sameMapSelected(BattleSession session) {
        String a = session.getSelectedMapA();
        String b = session.getSelectedMapB();
        return a != null && a.equals(b);
    }

    private static void broadcastSelection(BattleSession session) {
        MapConfig mapA = MapRegistry.get(session.getSelectedMapA());
        MapConfig mapB = MapRegistry.get(session.getSelectedMapB());
        String nameA = mapA == null ? "" : mapA.getName();
        String nameB = mapB == null ? "" : mapB.getName();

        send(session.getPlayerA(), new S2CSyncMapSelectionPacket(
                session.getSelectedMapA(), nameA, session.getSelectedMapB(), nameB,
                session.bothSelected(), true));
        send(session.getPlayerB(), new S2CSyncMapSelectionPacket(
                session.getSelectedMapA(), nameA, session.getSelectedMapB(), nameB,
                session.bothSelected(), false));
    }

    // ---------------------------------------------------------------- 进入配兵

    public static void enterFleetSelect(ServerPlayer player) {
        BattleSession session = SessionManager.get(player.getUUID());
        if (session == null) {
            player.sendSystemMessage(Component.literal("§c[战术兵棋] 没有进行中的对局"));
            return;
        }
        if (!session.bothSelected()) {
            player.sendSystemMessage(Component.literal("§e[战术兵棋] 双方都还没选好地图"));
            return;
        }
        if (!sameMapSelected(session)) {
            player.sendSystemMessage(Component.literal("§c[战术兵棋] 双方选择不一致，请协商后重选。"));
            broadcastSelection(session);
            return;
        }
        MapConfig map = MapRegistry.get(session.getSelectedMapA());
        if (map == null) {
            player.sendSystemMessage(Component.literal("§c[战术兵棋] 选中的地图已被移除"));
            return;
        }
        session.setMap(map);

        String json = MapRegistry.gson().toJson(map);
        S2CEnterFleetSelectPacket packet = new S2CEnterFleetSelectPacket(map.getMaxCapacity(), json);
        send(session.getPlayerA(), packet);
        send(session.getPlayerB(), packet);
    }

    // ---------------------------------------------------------------- 配兵提交 + 校验

    public static void submitFleet(ServerPlayer player, List<SelectedShip> selection) {
        BattleSession session = SessionManager.get(player.getUUID());
        if (session == null) {
            sendAck(player, false, "没有进行中的对局");
            return;
        }
        MapConfig map = session.getMap();
        if (map == null) {
            sendAck(player, false, "尚未选定战场");
            return;
        }

        String nationId = session.getNationOf(player.getUUID());
        List<String> fleet = new ArrayList<>();
        List<Double> ammoLoads = new ArrayList<>();
        int cost = 0;
        for (SelectedShip entry : selection) {
            if (entry.getCount() <= 0) {
                sendAck(player, false, "舰船数量必须为正数");
                return;
            }
            ShipModelDef model = ShipCatalog.getModel(entry.getModelId());
            if (model == null) {
                sendAck(player, false, "未知型号：" + entry.getModelId());
                return;
            }
            NationDef modelNation = ShipCatalog.getNationOfModel(entry.getModelId());
            if (modelNation != null && !nationId.isBlank()
                    && !modelNation.getNationId().equals(nationId)) {
                sendAck(player, false, "该型号不属于你的国家");
                return;
            }
            cost += ShipCatalog.getPointCost(model) * entry.getCount();
            if (cost > map.getMaxCapacity()) {
                sendAck(player, false, "超出容量：" + cost + " / " + map.getMaxCapacity());
                return;
            }
            if (fleet.size() + entry.getCount() > MAX_SHIPS_PER_SIDE) {
                sendAck(player, false, "舰船数量超过上限 " + MAX_SHIPS_PER_SIDE);
                return;
            }
            for (int i = 0; i < entry.getCount(); i++) {
                fleet.add(model.getModelId());
                ammoLoads.add(entry.getAmmoLoad());
            }
        }

        if (fleet.isEmpty()) {
            sendAck(player, false, "至少选择一艘战舰");
            return;
        }

        session.setFleet(player.getUUID(), fleet);
        session.setAmmoLoads(player.getUUID(), ammoLoads);
        session.setReady(player.getUUID(), false);
        sendAck(player, true, "配兵已确认");
    }

    private static void sendAck(ServerPlayer player, boolean accepted, String reason) {
        NetworkHandler.sendToPlayer(player, new S2C_FleetCompositionAckPacket(accepted, reason));
        if (!accepted) {
            player.sendSystemMessage(Component.literal("§c[战术兵棋] " + reason));
        }
    }

    // ---------------------------------------------------------------- 就绪

    public static void playerReady(ServerPlayer player) {
        BattleSession session = SessionManager.get(player.getUUID());
        if (session == null) {
            player.sendSystemMessage(Component.literal("§c[战术兵棋] 没有进行中的对局"));
            return;
        }
        MapConfig map = session.getMap();
        if (map == null) {
            player.sendSystemMessage(Component.literal("§c[战术兵棋] 还没选好地图"));
            return;
        }
        if (!session.hasFleet(player.getUUID())) {
            player.sendSystemMessage(Component.literal("§c[战术兵棋] 请先提交配兵清单"));
            return;
        }

        session.setReady(player.getUUID());

        if (session.isDebug()) {
            // 单人靶场：伪造对手配兵并直接就绪
            UUID bot = session.getPlayerB();
            session.setFleet(bot, generateDummyFleet(6));
            session.setReady(bot);
        }

        sendReadyState(session);

        if (session.bothReady() && !session.isStarted()) {
            startBattle(session, map);
        }
    }

    private static void sendReadyState(BattleSession session) {
        S2CPlayerReadyStatePacket toA = new S2CPlayerReadyStatePacket(
                session.isReady(session.getPlayerA()), session.isReady(session.getPlayerB()));
        send(session.getPlayerA(), toA);

        S2CPlayerReadyStatePacket toB = new S2CPlayerReadyStatePacket(
                session.isReady(session.getPlayerB()), session.isReady(session.getPlayerA()));
        send(session.getPlayerB(), toB);
    }

    private static void startBattle(BattleSession session, MapConfig map) {
        UUID a = session.getPlayerA();
        UUID b = session.getPlayerB();

        // 清掉上一局残留的实例，避免旧实例继续广播同 id 的船
        BattleManager.remove(a);
        BattleManager.remove(b);

        BattleInstance instance;
        try {
            if (session.isDebug()) {
                instance = BattleInstance.createDebug(map, a,
                        new ArrayList<>(session.getFleetA()), 6, System.nanoTime());
            } else {
                instance = BattleInstance.create(
                        map, a, new ArrayList<>(session.getFleetA()), b, new ArrayList<>(session.getFleetB()),
                        System.nanoTime());
            }
        } catch (IllegalStateException e) {
            // 出生点兜底也失败（圆内全陆），不能开局
            LOGGER.error("[战术兵棋] 开局失败：{}", e.getMessage());
            session.setReady(a, false);
            session.setReady(b, false);
            send(a, new S2C_FleetCompositionAckPacket(false, e.getMessage()));
            send(b, new S2C_FleetCompositionAckPacket(false, e.getMessage()));
            return;
        }

        instance.applyAmmoLoads(a, session.getAmmoLoadsA());
        instance.applyAmmoLoads(b, session.getAmmoLoadsB());

        for (String warning : instance.getWarnings()) {
            LOGGER.warn("[战术兵棋] {}", warning);
        }

        // 战斗开始清天气：雨天粒子会严重拖慢 MCEF 海图渲染
        net.minecraft.server.MinecraftServer ms =
                net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer();
        if (ms != null) {
            for (net.minecraft.server.level.ServerLevel level : ms.getAllLevels()) {
                level.setWeatherParameters(6000, 0, false, false);
            }
        }        BattleManager.start(session, instance);

        send(a, new S2CStartBattlePacket(map, 0));
        send(b, new S2CStartBattlePacket(map, 1));

        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            BattleManager.broadcastNow(server, instance);
        }
    }

    // ---------------------------------------------------------------- 单人靶场 / 退出

    /** /tacticalwargame debug：伪造一个单人会话并打开选图界面。 */
    public static void startDebug(ServerPlayer player) {
        BattleManager.remove(player.getUUID());
        SessionManager.remove(player.getUUID());

        UUID bot = UUID.randomUUID();
        BattleSession session = SessionManager.createDebug(player.getUUID(), bot);

        player.sendSystemMessage(Component.literal("§a[战术兵棋] 已进入单人调试靶场。"));
        player.sendSystemMessage(Component.literal("§7流程照常：选图 → 配兵 → 准备，对手会自动就绪。"));
        NetworkHandler.sendToPlayer(player, new S2CStartGamePrepPacket(
                player.getGameProfile().getName(), "DEBUG-靶场"));
    }

    /** 随机生成一批靶船型号。 */
    private static List<String> generateDummyFleet(int count) {
        List<String> fleet = new ArrayList<>();
        java.util.List<ShipModelDef> pool = new ArrayList<>();
        for (NationDef nation : ShipCatalog.getNations()) {
            pool.addAll(nation.getModels());
        }
        if (pool.isEmpty()) {
            return fleet;
        }
        java.util.Random random = new java.util.Random();
        for (int i = 0; i < count; i++) {
            fleet.add(pool.get(random.nextInt(pool.size())).getModelId());
        }
        return fleet;
    }

    /** 玩家放弃本局：清掉战斗与对局记录。 */
    public static void leaveBattle(ServerPlayer player) {
        BattleManager.remove(player.getUUID());
        SessionManager.remove(player.getUUID());
        player.sendSystemMessage(Component.literal("§e[战术兵棋] 你已放弃本局，返回大厅。"));
    }

    /** 战后结算点「返回大厅」：销毁战斗实例并清理对局。 */
    public static void returnToLobby(ServerPlayer player) {
        BattleManager.remove(player.getUUID());
        SessionManager.remove(player.getUUID());
        player.sendSystemMessage(Component.literal("§a[战术兵棋] 已返回大厅。"));
    }

    // ---------------------------------------------------------------- 阵型 / 开火

    public static void handleFormation(ServerPlayer player, C2S_FormationPacket msg) {
        BattleInstance instance = BattleManager.get(player.getUUID());
        if (instance == null) {
            return;
        }
        FormationType type = FormationType.byId(msg.formationType());
        if (type == null) {
            player.sendSystemMessage(Component.literal("§c[阵型] 未知阵型：" + msg.formationType()));
            return;
        }
        // heading < 0：由服务端决定（行进中保持当前航速，静止则原地列阵）
        double speedOverride = -1.0D;
        String error = instance.applyFormation(player.getUUID(), msg.shipIds(), type,
                msg.flagshipId(), FormationUtil.DEFAULT_SPACING, speedOverride);
        if (error != null) {
            player.sendSystemMessage(Component.literal("§c[阵型] " + error));
        }
    }

    public static void handleFire(ServerPlayer player, C2S_FireWeaponPacket msg) {
        BattleInstance instance = BattleManager.get(player.getUUID());
        if (instance == null) {
            return;
        }
        FireWeaponType weapon = msg.weapon();
        BattleInstance.FireResult result = instance.fire(player.getUUID(), msg.attackers(),
                msg.targets(), msg.mode(), msg.strategy(), weapon, msg.aimX(), msg.aimY(),
                msg.torpedoDepth(), msg.torpedoRange());

        NetworkHandler.sendToPlayer(player,
                new S2C_FireResultPacket(result.fired(), result.failures()));

        // 炮弹只广播一次：起点、落点、飞行总 tick
        for (ShellProjectile shell : result.shells()) {
            S2C_ShellFiredPacket packet = new S2C_ShellFiredPacket(shell.getId(), shell.getAttackerId(),
                    shell.getStartX(), shell.getStartY(), shell.getImpactX(), shell.getImpactY(),
                    shell.getFlightTicks(), shell.getWeapon() == FireWeaponType.TORPEDO,
                    shell.getCurve());
            NetworkHandler.sendToPlayer(player, packet);
            UUID opponent = instance.opponentOf(player.getUUID());
            if (opponent != null) {
                send(opponent, packet);
            }
        }
    }
    // ---------------------------------------------------------------- 舰船目录 / 国家

    /** 下发当前玩家可选的国家与型号（只含 UI 需要的四个字段）。 */
    public static void sendCatalog(ServerPlayer player) {
        sendCatalog(player, "");
    }

    public static void sendCatalog(ServerPlayer player, String requestedNation) {
        BattleSession session = SessionManager.get(player.getUUID());
        // 没有对局会话（比如单人直接打开配兵预览）时也下发默认国家的目录，
        // 否则界面永远是空的；真正提交配兵仍会因为没有会话而被拒绝。
        if (session != null && requestedNation != null && !requestedNation.isEmpty()) {
            session.setNation(player.getUUID(), requestedNation);
        }
        String nationId = requestedNation == null || requestedNation.isEmpty()
                ? (session == null ? null : session.getNationOf(player.getUUID()))
                : requestedNation;
        NationDef nation = ShipCatalog.getNation(nationId);
        if (nation == null) {
            List<NationDef> all = new ArrayList<>(ShipCatalog.getNations());
            if (all.isEmpty()) {
                return;
            }
            nation = all.get(0);
            nationId = nation.getNationId();
            if (session != null) {
                session.setNation(player.getUUID(), nationId);
            }
        }

        MapConfig battleMap = session == null ? null : session.getMap();
        java.util.Set<String> allowed = new java.util.HashSet<>();
        if (battleMap != null) {
            allowed.addAll(battleMap.getAllowedClasses());
        }

        List<S2C_SyncShipCatalogPacket.Entry> entries = new ArrayList<>();
        for (ShipModelDef model : nation.getModels()) {
            if (!allowed.isEmpty() && !allowed.contains(model.getClassId())) {
                continue;
            }
            ShipClassDef def = nation.findClass(model.getClassId());
            String classDisplayName = def == null ? model.getClassId() : def.getDisplayName();

            List<String> weaponLines = new ArrayList<>();
            for (com.tacticalwargame.core.combat.WeaponProfile weapon
                    : com.tacticalwargame.combat.LoadoutResolver.resolve(model.getModelId())) {
                StringBuilder line = new StringBuilder();
                line.append(weapon.name()).append(" (射程: ")
                        .append(Math.round(weapon.range() / 1000.0D)).append("km");
                if (weapon.isTorpedo() && weapon.salvoCount() > 1) {
                    line.append(", 齐射: ").append(weapon.salvoCount());
                }
                line.append(')');
                weaponLines.add(line.toString());
            }

            entries.add(new S2C_SyncShipCatalogPacket.Entry(
                    model.getModelId(), model.getDisplayName(), model.getClassId(),
                    classDisplayName, ShipCatalog.getPointCost(model), weaponLines));
        }
        NetworkHandler.sendToPlayer(player,
                new S2C_SyncShipCatalogPacket(nationId, nation.getNationName(), entries));
        LOGGER.info("[战术兵棋] sendCatalog：国家={}，下发 {} 个型号给 {}",
                nationId, entries.size(), player.getGameProfile().getName());
    }

    /** 预留接口：客户端选国家（暂时没有 UI，服务端只记录）。 */
    public static void selectNation(ServerPlayer player, String nationId) {
        BattleSession session = SessionManager.get(player.getUUID());
        if (session == null) {
            return;
        }
        NationDef nation = ShipCatalog.getNation(nationId);
        if (nation == null) {
            player.sendSystemMessage(Component.literal("§c[战术兵棋] 未知国家：" + nationId));
            return;
        }
        session.setNation(player.getUUID(), nationId);
        player.sendSystemMessage(Component.literal("§a[战术兵棋] 已选择国家：" + nation.getNationName()));
        sendCatalog(player);
    }
    // ---------------------------------------------------------------- 操舵

    public static void launchPlane(ServerPlayer player, int shipId, double x, double y, boolean high) {
        com.tacticalwargame.battle.BattleInstance instance =
                com.tacticalwargame.battle.BattleManager.get(player.getUUID());
        if (instance == null) {
            return;
        }
        System.out.println("[战术兵棋] launchPlane ship=" + shipId + " x=" + x + " y=" + y + " high=" + high);
        String error = instance.launchPlane(player.getUUID(), shipId, x, y, high);
        if (error != null) {
            player.sendSystemMessage(Component.literal("§c[水侦] " + error));
        }
    }

    public static void steerFleet(ServerPlayer player, List<Integer> shipIds, double heading, double speed) {
        BattleInstance instance = BattleManager.get(player.getUUID());
        if (instance == null) {
            return;
        }
        double limit = instance.minMaxSpeedOf(player.getUUID(), shipIds);
        double clamped = Math.max(0.0D, Math.min(speed, limit));
        // 搁浅舰船在 BattleInstance.orderFleet 里被跳过
        instance.orderFleet(player.getUUID(), shipIds, heading, clamped);
    }

    // ---------------------------------------------------------------- 工具

    private static void send(UUID playerId, Object packet) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null || playerId == null) {
            return;
        }
        ServerPlayer player = server.getPlayerList().getPlayer(playerId);
        if (player != null) {
            NetworkHandler.sendToPlayer(player, packet);
        }
    }
}
