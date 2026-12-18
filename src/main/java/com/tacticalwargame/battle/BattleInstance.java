package com.tacticalwargame.battle;

import com.tacticalwargame.combat.FireStrategy;
import com.tacticalwargame.combat.FireWeaponMode;
import com.tacticalwargame.combat.FireWeaponType;
import com.tacticalwargame.combat.LoadoutResolver;
import com.tacticalwargame.combat.ShellProjectile;
import com.tacticalwargame.combat.TorpedoProjectile;
import com.tacticalwargame.core.combat.TorpedoSpecs;
import com.tacticalwargame.combat.WeaponCatalog;
import com.tacticalwargame.core.combat.CombatMath;
import com.tacticalwargame.core.combat.WeaponProfile;
import com.tacticalwargame.core.math.SimplePoint;
import com.tacticalwargame.core.math.SimplePose;
import com.tacticalwargame.map.MapGeometry;
import com.tacticalwargame.map.MapConfig;
import com.tacticalwargame.map.AiShipDef;
import com.tacticalwargame.ship.FormationType;
import com.tacticalwargame.ship.FormationUtil;
import com.tacticalwargame.ship.Ship;
import com.tacticalwargame.ship.ShipCatalog;
import com.tacticalwargame.ship.ShipModelDef;
import com.tacticalwargame.ship.ShipPhysics;
import com.tacticalwargame.ship.ShipSnapshot;
import com.tacticalwargame.ship.ShipStats;

import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * 一局海战的实时演算状态：地图（战场坐标系）+ 双方舰船 + 阵型 + 在飞炮弹。
 * 完全不含 Minecraft 依赖，服务端只负责驱动与网络同步。
 */
public class BattleInstance {

    /**
     * 一条战报。recipient 为 null 表示双方都该看到；否则只发给该玩家。
     * 阵型/航行/开火这类指令型日志一律单发，避免战术泄露。
     */
    public record BattleLog(UUID recipient, String text) {
    }

    /** 一轮齐射的命中结果，交给 BattleManager 广播。 */
    public record Impact(long shellId, int targetId, double x, double y,
                         boolean hit, double damage, boolean sunk) {
    }

    /** 开火结果：成功的船 + 失败原因（每条对应一艘船）。 */
    public record FireResult(List<Integer> fired, List<String> failures, List<ShellProjectile> shells) {
    }

    private static class FormationOrder {
        private final UUID owner;
        private final FormationType type;
        private final int flagshipId;
        private double fleetSpeed;
        private final Set<Integer> remaining = new LinkedHashSet<>();
        private final int total;
        private boolean completed;
        private long startTick;
        private final java.util.ArrayDeque<double[]> trail = new java.util.ArrayDeque<>();
        private final java.util.List<Integer> chain = new java.util.ArrayList<>();

        private FormationOrder(UUID owner, FormationType type, int flagshipId,
                               List<Integer> shipIds, double fleetSpeed) {
            this.owner = owner;
            this.type = type;
            this.flagshipId = flagshipId;
            this.fleetSpeed = fleetSpeed;
            this.remaining.addAll(shipIds);
            this.total = shipIds.size();
        }
    }

    private final UUID playerA;
    private final UUID playerB;
    private final MapConfig map;
    private final List<Ship> ships = new ArrayList<>();

    private static final java.util.concurrent.atomic.AtomicInteger GLOBAL_SHIP_ID =
            new java.util.concurrent.atomic.AtomicInteger(1);
    private int nextShipId = 1;
    private long ticks;
    private final List<String> warnings = new ArrayList<>();

    private final List<ShellProjectile> shells = new ArrayList<>();
    private final List<TorpedoProjectile> torpedoes = new ArrayList<>();
    private long nextTorpedoId = 1L;
    private final List<Impact> impacts = new ArrayList<>();
    private final List<BattleLog> pendingLogs = new ArrayList<>();
    private final Map<Long, FormationOrder> formationOrders = new LinkedHashMap<>();
    private long nextFormationOrderId = 1L;
    private long nextSalvoId = 1L;
    private final java.util.Map<Long, SalvoTracker> salvos = new java.util.HashMap<>();

    private static final class SalvoTracker {
        private int total;
        private int resolved;
        private int hits;
        private int shorts;
        private int overs;
    }

    private void recordSalvo(ShellProjectile shell, boolean hit, Boolean farSide) {
        SalvoTracker tracker = this.salvos.get(shell.getSalvoId());
        if (tracker == null) {
            return;
        }
        tracker.resolved++;
        if (hit) {
            tracker.hits++;
        } else if (farSide != null) {
            if (farSide) {
                tracker.overs++;
            } else {
                tracker.shorts++;
            }
        }
        if (tracker.resolved < tracker.total) {
            return;
        }
        this.salvos.remove(shell.getSalvoId());
        if (tracker.hits == 0 && tracker.shorts > 0 && tracker.overs > 0) {
            this.logTo(shell.getOwnerId(), "[炮击] 跨射！近弹与远弹夹叉，修正后应能命中。");
        } else if (tracker.hits == 0 && tracker.overs > 0 && tracker.shorts == 0) {
            this.logTo(shell.getOwnerId(), "[炮击] 全远弹，需缩短射程。");
        } else if (tracker.hits == 0 && tracker.shorts > 0 && tracker.overs == 0) {
            this.logTo(shell.getOwnerId(), "[炮击] 全近弹，需增加射程。");
        }
    }

    private long nextShellId = 1L;
    /** 阵型整齐判定：所有船距阵位 50 米以内。 */
    private static final double FORMATION_TIGHT = 50.0D;

    /** 战报：胜方 0=A / 1=B / -1=平局。 */
    public record BattleReport(int winnerSide, String reason, int killsA, int killsB,
                               double damageA, double damageB) {
    }

    /** 战斗时长上限（tick）：1800 秒。 */
    public static final int TICK_LIMIT = 1800 * 20;

    private boolean ended;
    private BattleReport report;
    private boolean reportSent;
    private int aiTransportTotal;
    private final AiFormationController aiFormation = new AiFormationController();
    private final java.util.List<ReconPlane> planes = new java.util.ArrayList<>();
    private final java.util.Map<UUID, java.util.Map<Integer, Long>> lastSent = new java.util.HashMap<>();

    /** AI 编队：跟随旗舰历史轨迹，列队航行。 */
    private void updateAiFormation() {
        this.aiFormation.update(this.ships, this.ticks);
    }
    private int killsA;
    private int killsB;
    private double damageA;
    private double damageB;
    private final Random random;
    /** 单人靶场：关闭迷雾，方便测试射击。 */
    private boolean debugMode;

    public BattleInstance(UUID playerA, UUID playerB, MapConfig map, long seed) {
        this.playerA = playerA;
        this.playerB = playerB;
        this.map = map;
        this.random = new Random(seed);
        com.tacticalwargame.core.math.BallisticsTable.warmUp(
                com.tacticalwargame.combat.WeaponCatalog.allMainGuns());
    }

    /**
     * 用双方配兵生成舰船：A 在蓝方出生范围，B 在红方出生范围，朝向互相面对。
     *
     * @param fleetA 型号 id 列表（必须存在于 {@link ShipCatalog}）
     */
    public static BattleInstance create(MapConfig rawMap, UUID playerA, List<String> fleetA,
                                        UUID playerB, List<String> fleetB, long seed) {
        BattleInstance battle = new BattleInstance(playerA, playerB, rawMap.battleView(), seed);
        Random spawnRandom = new Random(seed);

        Point2D.Double spawnA = battle.map.randomSpawn(true, spawnRandom);
        Point2D.Double spawnB = battle.map.randomSpawn(false, spawnRandom);

        // 航向 0 = 北 / -Y
        double headingA = FormationUtil.headingFromVector(spawnB.x - spawnA.x, spawnB.y - spawnA.y);
        double headingB = Ship.normalizeAngle(headingA + 180.0D);

        battle.spawnFleet(playerA, fleetA, spawnA, headingA);
        battle.spawnFleet(playerB, fleetB, spawnB, headingB);
        battle.spawnMapAiShips(rawMap);
        return battle;
    }

    /**
     * 单人调试靶场：玩家在 A 方出生点，B 方是环绕玩家的静止靶船。
     * 靶船被标记为 dummy，不进移动、只挨打。
     */
    public static BattleInstance createDebug(MapConfig rawMap, UUID player, List<String> fleet,
                                             int dummyCount, long seed) {
        UUID dummyOwner = UUID.fromString("00000000-0000-0000-0000-00000000deb6");
        BattleInstance battle = new BattleInstance(player, dummyOwner, rawMap.battleView(), seed);
        battle.debugMode = true;

        Random r = new Random(seed);
        // 固定用 A 方出生点作为锚点：randomSpawn 可能落在岛边，
        // 导致 shrinkIntoWater 全部失败、第二局一个靶船都生成不出来
        Point2D.Double anchor = new Point2D.Double(
                battle.map.getSpawnAX(), battle.map.getSpawnAY());
        // 玩家舰队：单纵阵，沿 X 轴（朝向敌阵）
        if (fleet != null) {
            for (int i = 0; i < fleet.size(); i++) {
                String modelId = fleet.get(i);
                if (ShipCatalog.getModel(modelId) == null) {
                    continue;
                }
                double px = anchor.x - i * 500.0D;
                double[] safe = battle.shrinkIntoWater(px, anchor.y, anchor.x, anchor.y);
                if (safe == null) {
                    safe = battle.findFallbackWater(anchor.x, anchor.y);
                }
                if (safe == null) {
                    continue;
                }
                battle.ships.add(battle.createShip(modelId, player, safe[0], safe[1], 90.0D));
            }
        }

        List<ShipModelDef> pool = new ArrayList<>();
        for (ShipModelDef model : ShipCatalog.getModelsByNation(
                ShipCatalog.getNations().iterator().next().getNationId())) {
            pool.add(model);
        }

        // 敌阵：5/10/15/20 km 各一列（单纵阵，沿 Y 排开，包含所有型号）
        int columns = 4;
        for (int c = 0; c < columns; c++) {
            double ex = anchor.x + 5000.0D * (c + 1);
            for (int j = 0; j < pool.size(); j++) {
                double ey = anchor.y + (j - (pool.size() - 1) / 2.0D) * 1000.0D;
                double[] safe = battle.shrinkIntoWater(ex, ey, anchor.x, anchor.y);
                if (safe == null) {
                    continue;
                }
                Ship dummyShip = battle.createShip(pool.get(j).getModelId(), dummyOwner,
                        safe[0], safe[1], 0.0D);
                dummyShip.setDummy(true);
                battle.ships.add(dummyShip);
            }
        }
        battle.spawnMapAiShips(rawMap);
        return battle;
    }

    /** 造一艘船（规格要求的入口）。 */
    /** 生成地图自带的 AI 舰船：固定航向、固定航速直线航行。 */
    private void spawnMapAiShips(MapConfig rawMap) {
        for (AiShipDef def : rawMap.getAiShips()) {
            UUID owner = "B".equalsIgnoreCase(def.getSide()) ? this.playerB : this.playerA;
            double[] safe = this.shrinkIntoWater(def.getX(), def.getY(), def.getX(), def.getY());
            if (safe == null) {
                continue;
            }
            Ship ship = this.createShip(def.getClassId(), owner, safe[0], safe[1], def.getHeading());
            ship.setAi(true);
            ship.setAiRole(def.getRole());
            ship.order(def.getHeading(), Math.max(0.0D, def.getSpeed()));
            this.ships.add(ship);
            if (AiShipDef.ROLE_TRANSPORT.equals(def.getRole())) {
                this.aiTransportTotal++;
            }
        }
    }

    public int getAiTransportTotal() {
        return this.aiTransportTotal;
    }

    public int aiTransportsAlive() {
        int alive = 0;
        for (Ship ship : this.ships) {
            if (ship.isAlive() && ship.isAi()
                    && AiShipDef.ROLE_TRANSPORT.equals(ship.getAiRole())) {
                alive++;
            }
        }
        return alive;
    }

    /** 每艘搭载水上侦察机的舰船起飞一架，默认绕舰队中心盘旋。 */
    private void spawnReconPlanes() {
        for (UUID owner : new UUID[]{this.playerA, this.playerB}) {
            double cx = 0.0D;
            double cy = 0.0D;
            int count = 0;
            for (Ship ship : this.ships) {
                if (ship.getOwnerId().equals(owner) && ship.isAlive() && !ship.isAi()) {
                    cx += ship.getPosX();
                    cy += ship.getPosY();
                    count++;
                }
            }
            if (count == 0) {
                continue;
            }
            cx /= count;
            cy /= count;
            for (Ship ship : this.ships) {
                if (!ship.getOwnerId().equals(owner) || !ship.isAlive()) {
                    continue;
                }
                com.tacticalwargame.ship.ShipModelDef model =
                        ShipCatalog.getModel(ship.getModelId());
                if (model != null && model.getFloatplanes() > 0) {
                    this.planes.add(new ReconPlane(owner, ship.getId(), ship.getPosX(), ship.getPosY(),
                            cx, cy, this.ticks, false));
                }
            }
        }
    }

    public String launchPlane(UUID owner, int shipId, double x, double y, boolean highAltitude) {
        Ship ship = this.shipById(shipId);
        if (ship == null || !ship.getOwnerId().equals(owner)) {
            return "无效舰船";
        }
        if (!ship.isAlive()) {
            return "该舰已被击沉";
        }
        ShipModelDef model = ShipCatalog.getModel(ship.getModelId());
        if (model == null || model.getFloatplanes() <= 0) {
            return "该舰未搭载水上侦察机";
        }
        int flying = 0;
        for (ReconPlane plane : this.planes) {
            if (plane.isAlive() && plane.getOriginShipId() == shipId) {
                flying++;
            }
        }
        if (flying >= model.getFloatplanes()) {
            return "该舰水侦已全部起飞（" + model.getFloatplanes() + " 架）";
        }
        this.planes.add(new ReconPlane(owner, shipId, ship.getPosX(), ship.getPosY(),
                x, y, this.ticks, highAltitude));
        return null;
    }

    public java.util.List<ReconPlane> getPlanes() {
        return this.planes;
    }

    public Ship createShip(String modelId, UUID ownerId, double spawnX, double spawnY, double heading) {
        ShipModelDef model = ShipCatalog.getModel(modelId);
        if (model == null) {
            throw new IllegalArgumentException("未知舰船型号：" + modelId);
        }
        ShipStats stats = ShipCatalog.resolveStats(model);
        double hullLength = ShipCatalog.hullLengthOf(model);
        double hitRadius = ShipCatalog.hitRadiusOf(model);
        int salvo = ShipCatalog.salvoCountOf(model);
        Ship ship = new Ship(GLOBAL_SHIP_ID.getAndIncrement(), ownerId, modelId, model.getClassId(),
                model.getDisplayName(), stats, hullLength, hitRadius, salvo,
                LoadoutResolver.resolve(modelId), spawnX, spawnY, heading);
        ship.setBeamWidth(model.getBeam());
        ship.setDraft(model.getDraft());
        java.util.List<double[]> torpMounts = new java.util.ArrayList<>();
        for (com.tacticalwargame.ship.ShipModelDef.TorpedoMount em : model.getTorpedoMounts()) {
            torpMounts.add(new double[]{em.getX(), em.getY(), em.getTubes(),
                    em.getArcFrom(), em.getArcTo()});
        }
        ship.setTorpedoMounts(torpMounts);
        ship.setDeckHeight(model.getDeckHeight());
        ship.setTurretHeight(model.getTurretHeight());
        ship.setCtHeight(model.getCtHeight());
        ship.setWaterlineBeltTop(model.getWaterlineBeltTop());
        ship.setUpperBelt(model.getUpperBeltArmor(), model.getUpperBeltStart(),
                model.getUpperBeltEnd(), model.getUpperBeltIncline());
        ship.setReserveBuoyancy(model.getReserveBuoyancy());
        ship.setResistanceLevel(model.getResistanceLevel());
        ship.setFloodResistance(model.getFloodResistance());
        ship.setTorpedoBulge(model.getTorpedoBulge());
        ship.setTorpedoBulgeDefense(model.getTorpedoBulgeCap(),
                model.getTorpedoBulgeHp(), model.getTorpedoBulgeTons());
        ship.setMaxCrew(model.getCrewCount());
        ship.setDeckArmor(model.getDeckArmor());
        ship.setDeckIncline(model.getDeckIncline());
        ship.setDcPower(model.getDcPower());
        ship.setBeltArmor(model.getBeltArmor());
        java.util.List<double[]> deckLayers = new java.util.ArrayList<>();
        for (com.tacticalwargame.ship.ShipModelDef.DeckLayer layer : model.getDeckLayers()) {
            deckLayers.add(new double[]{layer.getThickness(), layer.getHeight()});
        }
        deckLayers.sort((a, b) -> Double.compare(b[1], a[1]));
        ship.setDeckLayers(deckLayers);
        java.util.List<double[]> beltZones = new java.util.ArrayList<>();
        for (com.tacticalwargame.ship.ShipModelDef.BeltZone zone : model.getBeltZones()) {
            beltZones.add(new double[]{zone.getFrom(), zone.getTo(),
                    zone.getArmor(), zone.getIncline(), zone.getHeight()});
        }
        ship.setBeltZones(beltZones);
        java.util.List<double[]> magazineArmorZones = new java.util.ArrayList<>();
        for (com.tacticalwargame.ship.ShipModelDef.BeltZone zone : model.getMagazineArmorZones()) {
            magazineArmorZones.add(new double[]{zone.getFrom(), zone.getTo(),
                    zone.getArmor(), zone.getIncline(), zone.getHeight()});
        }
        ship.setMagazineArmorZones(magazineArmorZones);
        ship.setBeltIncline(model.getBeltIncline());
        ship.setModules(model.getTurretPositions(), model.getCtPosition(),
                model.getTurretArmor(), model.getCtArmor());
        ship.setArmorFactor(model.getArmorFactor());
        ship.setArmorType(model.getArmorType());
        ship.setArmorObliquityBonus(model.getArmorObliquityBonus());
        java.util.List<String[]> internalModules = new java.util.ArrayList<>();
        for (com.tacticalwargame.ship.ShipModelDef.InternalModule module : model.getInternalModules()) {
            internalModules.add(new String[]{module.getType(),
                    String.valueOf(module.getFrom()), String.valueOf(module.getTo()),
                    String.valueOf(module.getHeightFrom()), String.valueOf(module.getHeightTo()),
                    String.valueOf(module.getLateralFrom()), String.valueOf(module.getLateralTo())});
        }
        ship.setInternalModules(internalModules);
        ship.setHullPolygon(model.getHullPoints());
        ship.setSuperstructures(model.getSuperstructures());
        if (model.getCitadelEnd() > model.getCitadelStart()) {
            ship.setCitadel(model.getCitadelStart(), model.getCitadelEnd());
        }
        return ship;
    }

    public Ship createShip(String modelId, UUID ownerId, double spawnX, double spawnY) {
        return createShip(modelId, ownerId, spawnX, spawnY, 0.0D);
    }

    /** 按配兵选择的带弹量为某方舰船设置初始备弹（顺序与出生编队一致）。 */
    public void applyAmmoLoads(UUID ownerId, java.util.List<Double> loads) {
        if (loads == null || loads.isEmpty()) {
            return;
        }
        int idx = 0;
        for (Ship ship : this.ships) {
            if (!ship.getOwnerId().equals(ownerId)) {
                continue;
            }
            if (idx < loads.size() && loads.get(idx) != null) {
                ship.applyAmmoLoad(loads.get(idx));
            }
            idx++;
        }
    }

    private void spawnFleet(UUID owner, List<String> fleet, Point2D.Double anchor, double heading) {
        if (fleet == null) {
            return;
        }
        double rad = Math.toRadians(heading);
        double forwardX = Math.sin(rad);
        double forwardY = -Math.cos(rad);
        double lateralX = Math.cos(rad);
        double lateralY = Math.sin(rad);

        for (int i = 0; i < fleet.size(); i++) {
            String modelId = fleet.get(i);
            if (ShipCatalog.getModel(modelId) == null) {
                this.warnings.add("未知型号 " + modelId + "，已跳过 1 艘");
                continue;
            }
            int row = i / 3;
            int col = i % 3;
            double offsetX = lateralX * (col - 1) * 500.0D - forwardX * row * 450.0D;
            double offsetY = lateralY * (col - 1) * 500.0D - forwardY * row * 450.0D;

            double[] safe = shrinkIntoWater(anchor.x + offsetX, anchor.y + offsetY, anchor.x, anchor.y);
            if (safe == null) {
                safe = this.findFallbackWater(anchor.x, anchor.y);
            }
            if (safe == null) {
                this.warnings.add("编队位 (" + Math.round(anchor.x + offsetX) + ", "
                        + Math.round(anchor.y + offsetY) + ") 落在岛屿内，已跳过 1 艘 " + modelId);
                continue;
            }
            this.ships.add(this.createShip(modelId, owner, safe[0], safe[1], heading));
        }
    }

    /** 出生点兜底：指定位置不行时，在锚点周围逐圈找远离已有舰船的水面。 */
    private double[] findFallbackWater(double anchorX, double anchorY) {
        for (int ring = 1; ring <= 20; ring++) {
            double radius = ring * 200.0D;
            for (int k = 0; k < 24; k++) {
                double a = Math.PI * 2.0D * k / 24.0D;
                double px = anchorX + Math.cos(a) * radius;
                double py = anchorY + Math.sin(a) * radius;
                if (MapGeometry.isPointInAnyIsland(this.map, px, py)) {
                    continue;
                }
                boolean tooClose = false;
                for (Ship other : this.ships) {
                    if (Math.hypot(other.getPosX() - px, other.getPosY() - py) < 120.0D) {
                        tooClose = true;
                        break;
                    }
                }
                if (!tooClose) {
                    return new double[]{px, py};
                }
            }
        }
        return null;
    }

    private double[] shrinkIntoWater(double x, double y, double anchorX, double anchorY) {
        double px = x;
        double py = y;
        for (int attempt = 0; attempt <= 10; attempt++) {
            if (!MapGeometry.isPointInAnyIsland(this.map, px, py)) {
                return new double[]{px, py};
            }
            px += (anchorX - px) * 0.2D;
            py += (anchorY - py) * 0.2D;
        }
        return null;
    }

    // ---------------------------------------------------------------- 演算

    public void tick(double dt) {
        if (this.ended) {
            return;
        }
        this.ticks++;
        for (Ship ship : this.ships) {
            ship.clearArrivedFlag();
            ship.tickCombatTimers();
            ship.tickFlooding(this.ticks, dt);
            int fireEvent = ship.tickFires(this.ticks, dt);
            if (fireEvent == 2) {
                this.logTo(ship.getOwnerId(), "[起火] " + ship.getDisplayName()
                        + " 的火势烧到弹药库，弹药库殉爆！");
            } else if (fireEvent == 1) {
                this.logTo(ship.getOwnerId(), "[损管] " + ship.getDisplayName()
                        + " 扑灭了一处起火。");
            }
        }
        for (ReconPlane plane : this.planes) {
            plane.tick(this.ticks, dt);
        }
        this.planes.removeIf(p -> !p.isAlive());
        this.updateAiFormation();
        this.updateFormationTargets();
        for (Ship ship : this.ships) {
            ShipPhysics.step(ship, this.map, dt, this.ticks);
        }
        this.tickShells();
        this.tickTorpedoes(dt);
        this.checkBattleEnd();
    }

    /** 每 20 tick 检查一次胜负：一方全灭，或到达时间上限按剩余血量百分比判定。 */
    private void checkBattleEnd() {
        if (this.ended || this.ticks % 20 != 0) {
            return;
        }
        int missionWinner = MissionRules.winner(this.map.getVictory(),
                this.aiTransportTotal, this.aiTransportsAlive(), this.ticks);
        if (missionWinner >= 0) {
            this.finishBattle(missionWinner, MissionRules.reason(this.map.getVictory(),
                    this.aiTransportTotal, this.aiTransportsAlive()));
            return;
        }
        int aliveA = 0;
        int aliveB = 0;
        double hpA = 0.0D;
        double hpB = 0.0D;
        for (Ship ship : this.ships) {
            if (!ship.isAlive()) {
                continue;
            }
            if (ship.getOwnerId().equals(this.playerA)) {
                aliveA++;
                hpA += ship.getHp();
            } else if (ship.getOwnerId().equals(this.playerB)) {
                aliveB++;
                hpB += ship.getHp();
            }
        }

        if (aliveA == 0 || aliveB == 0) {
            int winner = aliveA > 0 ? 0 : (aliveB > 0 ? 1 : -1);
            this.finishBattle(winner, "全歼");
        } else if (this.ticks >= TICK_LIMIT) {
            this.finishBattle(hpA >= hpB ? 0 : 1, "时间到");
        }
    }

    private void finishBattle(int winnerSide, String reason) {
        if (this.ended) {
            return;
        }
        this.ended = true;
        this.report = new BattleReport(winnerSide, reason, this.killsA, this.killsB,
                this.damageA, this.damageB);
        if (winnerSide < 0) {
            this.log("[战果] 双方战平（" + reason + "）。");
        } else {
            UUID winner = winnerSide == 0 ? this.playerA : this.playerB;
            this.logTo(winner, "[战果] 我方获胜（" + reason + "）。");
            this.logTo(this.opponentOf(winner), "[战果] 我方战败（" + reason + "）。");
        }
    }

    /** 取一次战报；重复调用返回 null。 */
    public BattleReport pollReport() {
        if (this.report == null || this.reportSent) {
            return null;
        }
        this.reportSent = true;
        return this.report;
    }

    public boolean isEnded() {
        return this.ended;
    }

    /**
     * 动态锚点：每 tick 用旗舰的最新位置/航向重算所有成员的阵位世界坐标。
     */
    /** 在航迹上取“距排头 N 米”的点，返回 {x, y, heading}。 */
    private static double[] trailPointAt(java.util.ArrayDeque<double[]> trail, double distance) {
        double[] prev = null;
        double remaining = distance;
        for (double[] p : trail) {
            if (prev == null) {
                prev = p;
                continue;
            }
            double seg = Math.hypot(prev[0] - p[0], prev[1] - p[1]);
            if (seg > 1.0E-6D && seg >= remaining) {
                double t = remaining / seg;
                double x = prev[0] + (p[0] - prev[0]) * t;
                double y = prev[1] + (p[1] - prev[1]) * t;
                double heading = Math.toDegrees(Math.atan2(prev[0] - x, -(prev[1] - y)));
                return new double[]{x, y, heading};
            }
            remaining -= seg;
            prev = p;
        }
        return null;
    }

    private void updateFormationTargets() {
        for (Iterator<FormationOrder> iterator = this.formationOrders.values().iterator(); iterator.hasNext(); ) {
            FormationOrder order = iterator.next();
            Ship flagship = this.shipById(order.flagshipId);
            if (flagship == null || !flagship.isAlive()) {
                iterator.remove();
                for (Integer id : order.remaining) {
                    Ship ship = this.shipById(id);
                    if (ship != null) {
                        ship.clearFormationTarget();
                    }
                }
                this.logTo(order.owner, "[阵型] 旗舰失联，编队解散。");
                continue;
            }

            if (!order.completed && this.ticks - order.startTick > 400L) {
                order.completed = true;
                this.logTo(order.owner, "[阵型] 编队形成，转入保持队形。");
            }
            boolean allClose = true;
            if (order.type == FormationType.LINE_AHEAD && !order.completed) {
                // 阶段一：先按旗舰正后方排成等距纵队
                double rad = Math.toRadians(flagship.getHeading());
                double fx = Math.sin(rad);
                double fy = -Math.cos(rad);
                double spacing = 300.0D;
                int k = 1;
                double maxGap = 0.0D;
                double slowestMax = order.fleetSpeed;
                for (Integer id : order.chain) {
                    Ship ship = this.shipById(id);
                    if (ship == null || !ship.isAlive() || !ship.isInFormation() || ship == flagship) {
                        continue;
                    }
                    double tx = flagship.getPosX() - fx * spacing * k;
                    double ty = flagship.getPosY() - fy * spacing * k;
                    ship.updateFormationTarget(tx, ty, flagship.getHeading());
                    ship.setFormationReady(false);
                    ship.setFormationFleetSpeed(order.fleetSpeed);
                    double gap = Math.hypot(tx - ship.getPosX(), ty - ship.getPosY());
                    maxGap = Math.max(maxGap, gap);
                    slowestMax = Math.min(slowestMax, ship.getStats().getMaxSpeed());
                    if (gap > FORMATION_TIGHT) {
                        allClose = false;
                    }
                    k++;
                }
                if (maxGap > 120.0D && order.fleetSpeed > 1.0D) {
                    // 队列没排好：旗舰降速等后面，避免慢船永远追不上
                    double formSpeed = Math.max(6.0D, Math.min(order.fleetSpeed, slowestMax) * 0.6D);
                    flagship.order(flagship.getTargetHeading(), formSpeed);
                }
            } else if (order.type == FormationType.LINE_AHEAD) {
                // 阶段二：排好后，每艘保持与前一艘 300 米的距离
                double spacing = 300.0D;
                Ship leader = flagship;
                for (Integer id : order.chain) {
                    Ship ship = this.shipById(id);
                    if (ship == null || !ship.isAlive() || !ship.isInFormation() || ship == flagship) {
                        continue;
                    }
                    double dx = ship.getPosX() - leader.getPosX();
                    double dy = ship.getPosY() - leader.getPosY();
                    double d = Math.hypot(dx, dy);
                    double ux;
                    double uy;
                    if (d < 1.0E-3D) {
                        double rad = Math.toRadians(leader.getHeading());
                        ux = Math.sin(rad);
                        uy = -Math.cos(rad);
                    } else {
                        ux = dx / d;
                        uy = dy / d;
                    }
                    // 跟舰模式：目标点就是领导者，按距离保持
                    double toLeaderX = leader.getPosX() - ship.getPosX();
                    double toLeaderY = leader.getPosY() - ship.getPosY();
                    double bearingToLeader = Math.toDegrees(
                            Math.atan2(toLeaderX, -toLeaderY));
                    ship.setFormationFollowStation(true);
                    ship.setFormationReady(order.completed);
                    ship.updateFormationTarget(leader.getPosX(), leader.getPosY(), bearingToLeader);
                    ship.setFormationFleetSpeed(order.fleetSpeed);
                    leader = ship;
                }
            } else {
                for (Integer id : order.remaining) {
                    Ship ship = this.shipById(id);
                    if (ship == null || !ship.isAlive() || !ship.isInFormation()) {
                        continue;
                    }
                    SimplePose flagshipPose = new SimplePose(flagship.getPosX(), flagship.getPosY(),
                            flagship.getHeading(), flagship.getSpeed());
                    SimplePoint world = FormationUtil.toWorld(flagshipPose,
                            ship.getFormationOffsetX(), ship.getFormationOffsetY());
                    ship.updateFormationTarget(world.x(), world.y(), flagship.getHeading());
                    ship.setFormationFleetSpeed(order.fleetSpeed);
                    if (world.distanceTo(new SimplePoint(ship.getPosX(), ship.getPosY())) > FORMATION_TIGHT) {
                        allClose = false;
                    }
                }
            }
            if (allClose && !order.completed) {
                order.completed = true;
                this.logTo(order.owner, "[阵型] 编队完成。");
            }
        }
    }

    private void tickTorpedoes(double dt) {
        for (int i = this.torpedoes.size() - 1; i >= 0; i--) {
            TorpedoProjectile torp = this.torpedoes.get(i);
            if (torp.getDelayTicks() > 0) {
                torp.decrementDelay();
                if (torp.getDelayTicks() == 0) {
                    torp.launchFromShip(this.shipById(torp.getAttackerId()));
                    this.addTorpedoLaunchEvent(torp);
                }
                continue;
            }
            boolean expired = torp.tick(dt);
            Ship hit = null;
            for (Ship ship : this.ships) {
                if (!ship.isAlive() || ship.getOwnerId().equals(torp.getOwnerId())) {
                    continue;
                }
                if (torp.getDepthM() > ship.getDraft() + 0.2D) {
                    continue;
                }
                if (MapGeometry.isPointInHull(torp.getX(), torp.getY(), ship)) {
                    hit = ship;
                    break;
                }
            }
            if (hit != null) {
                Ship attacker = this.shipById(torp.getAttackerId());
                WeaponProfile profile = attacker == null ? null : attacker.findWeapon(torp.getWeaponId());
                if (profile == null) {
                    profile = WeaponCatalog.get(torp.getWeaponId());
                }
                if (profile != null) {
                    this.resolveTorpedoHit(hit, torp, profile);
                }
                this.torpedoes.remove(i);
                continue;
            }
            if (expired) {
                this.torpedoes.remove(i);
            }
        }
    }

    private void resolveTorpedoHit(Ship target, TorpedoProjectile torp, WeaponProfile profile) {
        double warhead = Math.max(1.0D, torp.getWarheadKg());
        double[] bulge = target.hitTorpedoBulge(warhead);
        if (bulge != null) {
            warhead = warhead * (1.0D - bulge[0]);
            this.logTo(torp.getOwnerId(), "[防雷鼓包] " + target.getDisplayName()
                    + " 鼓包削减鱼雷当量 " + Math.round(bulge[0] * 100.0D) + "%，耐久 -"
                    + Math.round(bulge[1]) + "，浮力 -" + Math.round(bulge[2]) + " t");
        }
        double damage = Math.min(target.getMaxHp() * 0.35D, warhead * 0.4D);
        boolean sunkBefore = target.isAlive();
        target.damage(damage);
        // 鱼雷爆炸冲击内构模块：爆炸半径随当量增大
        double torpAlong = target.alongFraction(torp.getX(), torp.getY());
        double torpHRad = Math.toRadians(target.getHeading());
        double tBeamX = Math.cos(torpHRad), tBeamY = Math.sin(torpHRad);
        double torpLatM = (torp.getX() - target.getPosX()) * tBeamX
                + (torp.getY() - target.getPosY()) * tBeamY;
        double tHalfBeam = target.getBeamWidth() * 0.5D;
        double torpBlastRadiusM = 6.0D + Math.cbrt(Math.max(1.0D, warhead)) * 4.0D;
        boolean torpDetonated = false;
        for (int mi = 0; mi < target.getInternalModules().size() && target.isAlive(); mi++) {
            String[] mm = target.getInternalModules().get(mi);
            if (!("magazine".equals(mm[0]) || "engine".equals(mm[0]) || "boiler".equals(mm[0]))) {
                continue;
            }
            double from = Double.parseDouble(mm[1]);
            double to = Double.parseDouble(mm[2]);
            double gapAlong = torpAlong < from ? (from - torpAlong) * target.getHullLength()
                    : (torpAlong > to ? (torpAlong - to) * target.getHullLength() : 0.0D);
            double latFrom = mm.length >= 7 ? Double.parseDouble(mm[5]) * tHalfBeam : -tHalfBeam;
            double latTo = mm.length >= 7 ? Double.parseDouble(mm[6]) * tHalfBeam : tHalfBeam;
            double gapLat = torpLatM < latFrom ? latFrom - torpLatM
                    : (torpLatM > latTo ? torpLatM - latTo : 0.0D);
            if (Math.hypot(gapAlong, gapLat) > torpBlastRadiusM) {
                continue;
            }
            if ("magazine".equals(mm[0])) {
                target.forceMagazineExplosion(mi, this.ticks);
                torpDetonated = true;
                this.logTo(torp.getOwnerId(), "[殉爆] " + target.getDisplayName()
                        + " 弹药库被鱼雷爆炸引爆！");
                break;
            }
            target.damageInternalModule(mi, warhead * 1.5D, this.ticks);
        }
        if (!target.isAlive() && !torpDetonated) {
            this.logTo(torp.getOwnerId(), "[鱼雷] " + target.getDisplayName() + " 动力舱被毁，失去浮力/动力。");
        }
        boolean sunk = sunkBefore && !target.isAlive();
        if (target.isAlive() && warhead > 0.0D) {
            double fireProb = 0.10D + this.random.nextDouble() * 0.30D;
            if (this.random.nextDouble() < fireProb) {
                boolean nearMag = target.magazineNear(torpAlong, 0.04D);
                double fireSeconds = 60.0D + this.random.nextDouble() * 120.0D;
                target.addFire(nearMag, this.ticks, fireSeconds);
                this.logTo(target.getOwnerId(), "[起火] " + target.getDisplayName() + " 中雷起火（"
                        + (nearMag ? "弹药库附近" : "其他舱室") + "，预计 " + Math.round(fireSeconds) + " 秒）");
            }
        }
        boolean attackerIsA = torp.getOwnerId().equals(this.playerA);
        if (attackerIsA) {
            this.damageA += damage;
        } else {
            this.damageB += damage;
        }
        if (sunk) {
            if (attackerIsA) {
                this.killsA++;
            } else {
                this.killsB++;
            }
        }
        double diameter = 0.6D * Math.cbrt(Math.max(1.0D, warhead));
        double area = Math.PI * diameter * diameter / 4.0D;
        target.addBreach(area, Math.max(1.0D, torp.getDepthM()), target.breachCapacity(), this.ticks);
        this.impacts.add(new Impact(torp.getId(), target.getId(), torp.getX(), torp.getY(),
                true, damage, sunk));
        this.logTo(torp.getOwnerId(), "[鱼雷] 命中敌舰 " + target.getDisplayName() + "，定深 "
                + Math.round(torp.getDepthM()) + " m，伤害 " + Math.round(damage)
                + "，破口直径约 " + String.format("%.1f", diameter) + " m，"
                + (sunk ? "击沉。" : "造成进水。"));
        this.logTo(target.getOwnerId(), "[战损] 我方 " + target.getDisplayName() + " 被鱼雷命中，损失 "
                + Math.round(damage) + " 人。");
    }

    private void tickShells() {
        Iterator<ShellProjectile> iterator = this.shells.iterator();
        while (iterator.hasNext()) {
            ShellProjectile shell = iterator.next();
            if (!shell.tick()) {
                continue;
            }
            this.resolveImpact(shell);
            iterator.remove();
        }
    }

    private void resolveImpact(ShellProjectile shell) {
        if (MapGeometry.isPointInAnyIsland(this.map, shell.getImpactX(), shell.getImpactY())) {
            shell.resolve(false, 0.0D);
            this.recordSalvo(shell, false, null);
            this.impacts.add(new Impact(shell.getId(), -1, shell.getWaterX(), shell.getWaterY(), false, 0.0D, false));
            return;
        }

        // 长条形命中：落点到舰体中线的距离 ≤ 半宽
        Ship target = null;
        double[] bestEntry = null;
        double best = Double.MAX_VALUE;
        for (Ship ship : this.ships) {
            if (!ship.isAlive() || ship.getOwnerId().equals(shell.getOwnerId())) {
                continue;
            }
            double[] entry = MapGeometry.findEntry(shell.getStartX(), shell.getStartY(),
                    shell.getImpactX(), shell.getImpactY(), shell.getImpactAngleDeg(), ship);
            if (entry == null) {
                continue;
            }
            double dist = Math.hypot(ship.getPosX() - entry[0], ship.getPosY() - entry[1]);
            if (dist < best) {
                best = dist;
                target = ship;
                bestEntry = entry;
            }
        }
        if (target != null && bestEntry != null) {
            shell.setEntry(bestEntry[0], bestEntry[1], bestEntry[2] > 0.5D, bestEntry[3]);
        }

        if (target == null) {
            shell.resolve(false, 0.0D);
            Ship shooter = this.shipById(shell.getAttackerId());
            Ship reference = null;
            double refDist = Double.MAX_VALUE;
            for (Ship ship : this.ships) {
                if (!ship.isAlive() || ship.getOwnerId().equals(shell.getOwnerId())) {
                    continue;
                }
                double d = Math.hypot(ship.getPosX() - shell.getImpactX(),
                        ship.getPosY() - shell.getImpactY());
                if (d < refDist) {
                    refDist = d;
                    reference = ship;
                }
            }
            String missKind = "未命中";
            Boolean farSide = null;
            if (reference != null) {
                boolean far = false;
                if (shooter != null) {
                    far = Math.hypot(shell.getImpactX() - shooter.getPosX(),
                            shell.getImpactY() - shooter.getPosY())
                            > Math.hypot(reference.getPosX() - shooter.getPosX(),
                            reference.getPosY() - shooter.getPosY());
                }
                farSide = far;
                if (refDist < 80.0D) {
                    missKind = "近失弹";
                } else if (refDist > 1000.0D) {
                    missKind = far ? "严重脱靶（偏远）" : "严重脱靶（偏近）";
                } else if (refDist > 300.0D) {
                    missKind = far ? "大偏远" : "大偏近";
                } else {
                    missKind = far ? "远弹" : "近弹";
                }
            }
            this.recordSalvo(shell, false, farSide);
            String refText = reference == null ? "附近无敌舰"
                    : "最近敌舰 " + Math.round(refDist) + " 米";
            this.logTo(shell.getOwnerId(), "[炮击] " + missKind + "，未命中（" + refText
                    + "，落角 " + Math.round(shell.getImpactAngleDeg()) + "°）。");
            this.impacts.add(new Impact(shell.getId(), -1, shell.getWaterX(), shell.getWaterY(), false, 0.0D, false));
            this.notifyNearMiss(shell);
            return;
        }
        Ship hitAttacker = this.shipById(shell.getAttackerId());
        WeaponProfile hitProfile = hitAttacker == null ? null : hitAttacker.findWeapon(shell.getWeaponId());
        if (hitProfile == null && hitAttacker != null) {
            hitProfile = hitAttacker.findFirstWeapon(false);
        }
        if (hitProfile == null) {
            hitProfile = WeaponCatalog.defaultGun();
        }
        double fallAngle = shell.getImpactAngleDeg();
        boolean deckHit = shell.isForcedDeck();
        double alongForHit = target.alongFraction(shell.getImpactX(), shell.getImpactY());
        boolean insideCitadelForHit = target.getCitadelEnd() <= target.getCitadelStart()
                || (alongForHit >= target.getCitadelStart() && alongForHit <= target.getCitadelEnd());
        double[] magazineZoneForHit = null;
        for (double[] mz : target.getMagazineArmorZones()) {
            if (alongForHit >= mz[0] && alongForHit <= mz[1]) {
                magazineZoneForHit = mz;
                break;
            }
        }
        boolean inMagazineArmor = magazineZoneForHit != null;
        boolean protectedForDeck = insideCitadelForHit || inMagazineArmor;

        // 水平方向：判断命中舰艏 / 舰艉 / 舷侧
        double inDx = shell.getImpactX() - shell.getStartX();
        double inDy = shell.getImpactY() - shell.getStartY();
        double inLen = Math.max(1.0E-6D, Math.hypot(inDx, inDy));
        double hRad = Math.toRadians(target.getHeading());
        double fwdX = Math.sin(hRad);
        double fwdY = -Math.cos(hRad);
        // 落点相对舰体中心的纵向位置：+1 = 舰艏，-1 = 舰艉
        double along = 1.0D - 2.0D * alongForHit;
        // 水平入射角：弹道水平方向与舷侧法线的夹角
        double beamX = -fwdY;
        double beamY = fwdX;
        double lateralCos = Math.abs((inDx / inLen) * beamX + (inDy / inLen) * beamY);
        lateralCos = Math.max(0.0D, Math.min(1.0D, lateralCos));
        double lateralAngle = Math.toDegrees(Math.acos(lateralCos));
        double cosFall = Math.cos(Math.toRadians(Math.max(0.0D, Math.min(90.0D, fallAngle))));
        double sideIncidence = Math.toDegrees(Math.acos(
                Math.max(0.0D, Math.min(1.0D, cosFall * lateralCos))));
        // 上层建筑命中：弹道从落水点倒推，检查是否先穿过甲板以上的炮塔/指挥塔命中框
        boolean superstructureHit = false;
        String structAspect = null;
        int structTurretIndex = -1;
        double structArmor = 0.0D;
        double scanTan = Math.tan(Math.toRadians(Math.max(0.05D, Math.min(85.0D, fallAngle))));
        if (fallAngle > 0.1D && scanTan > 0.0001D) {
            double backDx = shell.getStartX() - shell.getWaterX();
            double backDy = shell.getStartY() - shell.getWaterY();
            double backLen = Math.hypot(backDx, backDy);
            if (backLen > 1.0D) {
                backDx /= backLen;
                backDy /= backLen;
                double maxSuperH = 0.0D;
                for (com.tacticalwargame.ship.ShipModelDef.Superstructure st : target.getSuperstructures()) {
                    maxSuperH = Math.max(maxSuperH, st.getHeight());
                }
                double maxBoxH = Math.max(Math.max(target.getTurretHeight(), target.getCtHeight()), maxSuperH);
                double sMax = (target.getDeckHeight() + maxBoxH) / scanTan;
                sMax = Math.min(sMax, 3000.0D);
                for (double s = sMax; s >= 0.0D; s -= 0.5D) {
                    double h = s * scanTan;
                    if (h < target.getDeckHeight()) {
                        break;
                    }
                    if (h > target.getDeckHeight() + maxBoxH + 0.01D) {
                        continue;
                    }
                    double px = shell.getWaterX() + backDx * s;
                    double py = shell.getWaterY() + backDy * s;
                    double aF = target.alongFraction(px, py);
                    if (aF < 0.0D || aF > 1.0D) {
                        continue;
                    }
                    double latM = (px - target.getPosX()) * beamX + (py - target.getPosY()) * beamY;
                    double halfBeamTarget = target.getBeamWidth() * 0.5D;
                    if ((target.getTurretArmor() > 0.0D && h <= target.getDeckHeight() + target.getTurretHeight())
                            && Math.abs((aF - 0.5D) * target.getHullLength() - 0.0D) >= 0.0D) {
                        for (int ti = 0; ti < target.getTurretPositions().size(); ti++) {
                            double tp = target.getTurretPositions().get(ti);
                            if (Math.abs((aF - tp) * target.getHullLength()) < 7.0D
                                    && Math.abs(latM) < halfBeamTarget * 0.35D) {
                                superstructureHit = true;
                                structAspect = "炮塔";
                                structTurretIndex = ti;
                                structArmor = target.getTurretArmor();
                                break;
                            }
                        }
                    }
                    if (superstructureHit) {
                        break;
                    }
                    if (target.getCtPosition() > 0.0D && target.getCtArmor() > 0.0D
                            && h <= target.getDeckHeight() + target.getCtHeight()
                            && Math.abs((aF - target.getCtPosition()) * target.getHullLength()) < 5.0D
                            && Math.abs(latM) < Math.min(6.0D, halfBeamTarget)) {
                        superstructureHit = true;
                        structAspect = "指挥塔";
                        structArmor = target.getCtArmor();
                        break;
                    }
                    if (!superstructureHit) {
                        for (com.tacticalwargame.ship.ShipModelDef.Superstructure st
                                : target.getSuperstructures()) {
                            if (h > target.getDeckHeight() + st.getHeight() + 0.01D) {
                                continue;
                            }
                            double[][] pts = st.getPoints();
                            if (pts == null || pts.length < 3) {
                                continue;
                            }
                            double yNorm = latM / target.getHullLength();
                            boolean inside = false;
                            for (int pi = 0, pj = pts.length - 1; pi < pts.length; pj = pi++) {
                                double xi = pts[pi][0], yi = pts[pi][1];
                                double xj = pts[pj][0], yj = pts[pj][1];
                                if (((yi > yNorm) != (yj > yNorm))
                                        && (aF < (xj - xi) * (yNorm - yi) / (yj - yi) + xi)) {
                                    inside = !inside;
                                }
                            }
                            if (inside) {
                                superstructureHit = true;
                                structAspect = st.getName();
                                structArmor = st.getArmor();
                                break;
                            }
                        }
                    }
                    if (superstructureHit) {
                        break;
                    }
                }
            }
        }
        if (superstructureHit) {
            deckHit = false;
        }

        String aspect;
        double armorMm;
        double beltIncline = 0.0D;
        if (superstructureHit) {
            aspect = structAspect;
            armorMm = structArmor / Math.cos(Math.toRadians(Math.min(85.0D, sideIncidence)));
        } else if (deckHit) {
            aspect = "甲板";
            double rawDeckArmor = protectedForDeck ? target.getDeckArmor() : 12.0D;
            // 甲板安装倾角：等效入射角 = 落角 + deckIncline；把余弦比预补偿后，
            // 后面 CombatMath/表格仍按原 fallAngle 做甲板折算，结果等效为 raw/cos(落角+倾角)
            double deckAng = Math.min(85.0D, Math.max(0.0D,
                    fallAngle + target.getDeckIncline()));
            double plainCos = Math.cos(Math.toRadians(Math.max(0.0D, Math.min(89.0D, fallAngle))));
            armorMm = rawDeckArmor * plainCos / Math.max(0.05D, Math.cos(Math.toRadians(deckAng)));
        } else {
            aspect = along > 0.86D ? "舰艏" : (along < -0.86D ? "舰艉" : "舷侧");
            double entryHeight = shell.getEntryHeight();
            boolean upperZone = target.getUpperBeltArmor() > 0.0D
                    && entryHeight > target.getWaterlineBeltTop()
                    && entryHeight <= target.getDeckHeight() + 0.01D
                    && alongForHit >= target.getUpperBeltStart()
                    && alongForHit <= target.getUpperBeltEnd();
            if (inMagazineArmor) {
                // 弹药库专用装甲区优先于普通舷侧装甲/上层带
                armorMm = magazineZoneForHit[2];
                beltIncline = magazineZoneForHit[3];
            } else if (upperZone) {
                armorMm = target.getUpperBeltArmor();
                beltIncline = target.getUpperBeltIncline();
            } else if (!target.getBeltZones().isEmpty()) {
                if (insideCitadelForHit && target.getBeltArmor() > 0.0D) {
                    // 装甲盒内、水线带以下：用主带 beltArmor（金刚 203 mm）
                    armorMm = target.getBeltArmor();
                    beltIncline = target.getBeltIncline();
                } else {
                    // 盒外（艏艉端）也允许匹配 beltZones 中的端部装甲带，例如金刚艏艉 76 mm
                    armorMm = 12.0D;
                    for (double[] zone : target.getBeltZones()) {
                        if (alongForHit >= zone[0] && alongForHit <= zone[1]) {
                            armorMm = zone[2];
                            beltIncline = zone[3];
                            break;
                        }
                    }
                }
            } else {
                armorMm = along > 0.86D || along < -0.86D
                        ? Math.max(10.0D, target.getBeltArmor() * 0.4D)
                        : target.getBeltArmor();
                beltIncline = target.getBeltIncline();
            }
            armorMm = armorMm / Math.cos(Math.toRadians(
                    Math.min(85.0D, sideIncidence + beltIncline)));
        }
        // 模块命中：炮塔 / 指挥塔（按高度区分）
        String moduleName = superstructureHit ? structAspect : null;
        int turretIndex = superstructureHit ? structTurretIndex : -1;
        boolean aboveDeck = shell.getEntryHeight() > target.getDeckHeight();
        if (!superstructureHit && !deckHit && aboveDeck) {
            double len = Math.max(1.0D, target.getHullLength());
            double axial = (alongForHit - 0.5D) * len;
            double lateral = Math.abs((shell.getImpactX() - target.getPosX()) * beamX
                    + (shell.getImpactY() - target.getPosY()) * beamY);
            double halfBeam = target.getBeamWidth() * 0.35D;
            if (shell.getEntryHeight() <= target.getDeckHeight() + target.getTurretHeight()
                    && !target.getTurretPositions().isEmpty()) {
                for (int ti = 0; ti < target.getTurretPositions().size(); ti++) {
                    double tp = target.getTurretPositions().get(ti);
                    if (Math.abs(axial - (tp - 0.5D) * len) < 7.0D && lateral < halfBeam) {
                        moduleName = "炮塔";
                        turretIndex = ti;
                        armorMm = target.getTurretArmor() / Math.cos(Math.toRadians(
                                Math.min(85.0D, sideIncidence)));
                        break;
                    }
                }
            }
            if (moduleName == null && target.getCtPosition() > 0.0D
                    && shell.getEntryHeight() <= target.getDeckHeight() + target.getCtHeight()
                    && Math.abs(axial - (target.getCtPosition() - 0.5D) * len) < 5.0D
                    && lateral < Math.min(6.0D, halfBeam)) {
                moduleName = "指挥塔";
                armorMm = target.getCtArmor() / Math.cos(Math.toRadians(
                        Math.min(85.0D, sideIncidence)));
            }
        }
        double obliquityAngle = deckHit ? Math.min(85.0D, fallAngle + target.getDeckIncline())
                : sideIncidence;
        armorMm *= target.getArmorFactor() * target.obliquityArmorFactor(obliquityAngle);
        CombatMath.Penetration pen = CombatMath.penetration(hitProfile, shell.getImpactSpeed(),
                fallAngle, deckHit, armorMm);
        // 有实测穿深表时优先查表
        double tableDistance = Math.hypot(target.getPosX() - shell.getStartX(),
                target.getPosY() - shell.getStartY());
        com.tacticalwargame.combat.PenetrationTables.Entry penTable =
                com.tacticalwargame.combat.PenetrationTables.get(hitProfile.id());
        if (penTable != null) {
            // 表里的角度是“与装甲法线的夹角”：舷侧法线水平，甲板法线垂直
            double incidence = deckHit ? (90.0D - fallAngle) : sideIncidence;
            double kinetic = com.tacticalwargame.combat.PenetrationTables
                    .kineticPen(penTable, tableDistance, incidence);
            if (kinetic >= 0.0D) {
                // 超过表尾：按落速比衰减外推
                double tableMax = penTable.ranges[penTable.ranges.length - 1];
                if (tableDistance > tableMax) {
                    double[] atMax = com.tacticalwargame.core.math.BallisticsTable
                            .of(hitProfile).lookup(tableMax);
                    if (atMax[2] > 1.0D) {
                        kinetic *= Math.pow(shell.getImpactSpeed() / atMax[2], 1.2D);
                    }
                }
                // 动能击穿只看动能；爆炸穿甲另由 blastPenetrated 判定
                double total = kinetic;
                // 跳弹按实际入射角（甲板为 90°−落角，舷侧为合成水平入射角）
                double ricochetChance = com.tacticalwargame.combat.PenetrationTables
                        .ricochetChance(penTable, incidence);
                boolean ricochet = ricochetChance >= 1.0D
                        || (ricochetChance > 0.0D && this.random.nextDouble() < ricochetChance);
                double effective = pen.effectiveArmorMm();
                boolean penetrated = !ricochet && total >= effective;
                boolean partial = !penetrated && !ricochet && total >= effective * 0.7D;
                pen = new CombatMath.Penetration(penetrated, partial, ricochet, total, effective);
            }
        }
        // 横向舱壁：仅当入舰点在装甲盒/弹药库保护范围之外时，检查进入端面
        if (!deckHit && !insideCitadelForHit && !inMagazineArmor) {
            double bdx = shell.getWaterX() - shell.getStartX();
            double bdy = shell.getWaterY() - shell.getStartY();
            double bl = Math.max(1.0E-6D, Math.hypot(bdx, bdy));
            bdx /= bl;
            bdy /= bl;
            double bChord = com.tacticalwargame.map.MapGeometry.pathThroughHull(
                    target, shell.getImpactX(), shell.getImpactY(), bdx, bdy);
            if (bChord > 0.5D) {
                double exitT = target.alongFraction(
                        shell.getImpactX() + bdx * bChord, shell.getImpactY() + bdy * bChord);
                double entryT = alongForHit;
                boolean towardStern = exitT > entryT;
                double bestDist = Double.MAX_VALUE;
                double bestArmor = 0.0D;
                double bestIncline = 0.0D;
                java.util.List<double[]> bulkZones = new java.util.ArrayList<>();
                if (target.getCitadelEnd() > target.getCitadelStart() && target.getBeltArmor() > 0.0D) {
                    bulkZones.add(new double[]{target.getCitadelStart(), target.getCitadelEnd(),
                            target.getBeltArmor(), target.getBeltIncline()});
                }
                for (double[] mz : target.getMagazineArmorZones()) {
                    if (mz[2] > 0.0D) {
                        bulkZones.add(new double[]{mz[0], mz[1], mz[2], mz[3]});
                    }
                }
                // 核心内构（弹药库/动力/锅炉）：没有单独舱壁数据时，端面按主带厚度兜底
                String[] coreTypes = new String[]{"magazine", "engine", "boiler"};
                for (String[] module : target.getInternalModules()) {
                    boolean core = false;
                    for (String ct : coreTypes) {
                        if (ct.equals(module[0])) {
                            core = true;
                            break;
                        }
                    }
                    if (!core || target.getBeltArmor() <= 0.0D) {
                        continue;
                    }
                    bulkZones.add(new double[]{Double.parseDouble(module[1]),
                            Double.parseDouble(module[2]), target.getBeltArmor(), target.getBeltIncline()});
                }
                for (double[] zone : bulkZones) {
                    double boundary = -1.0D;
                    if (towardStern) {
                        if (entryT < zone[0] - 1.0E-4D && exitT >= zone[0] - 1.0E-4D) {
                            boundary = zone[0];
                        }
                    } else if (entryT > zone[1] + 1.0E-4D && exitT <= zone[1] + 1.0E-4D) {
                        boundary = zone[1];
                    }
                    if (boundary < 0.0D) {
                        continue;
                    }
                    double dist = Math.abs(boundary - entryT);
                    if (dist < bestDist) {
                        bestDist = dist;
                        bestArmor = zone[2];
                        bestIncline = zone[3];
                    }
                }
                if (bestArmor > 0.0D && bestDist < Double.MAX_VALUE) {
                    double shipHRad = Math.toRadians(target.getHeading());
                    double shipFwdX = Math.sin(shipHRad);
                    double shipFwdY = -Math.cos(shipHRad);
                    double longCos = Math.abs(bdx * shipFwdX + bdy * shipFwdY);
                    longCos = Math.max(0.0D, Math.min(1.0D, longCos));
                    double longAngle = Math.toDegrees(Math.acos(longCos));
                    double bulkEff = bestArmor * target.getArmorFactor()
                            / Math.cos(Math.toRadians(Math.min(85.0D, longAngle + bestIncline)));
                    if (pen.penMm() < bulkEff) {
                        boolean bulkPartial = pen.penMm() >= bulkEff * 0.7D;
                        pen = new CombatMath.Penetration(false, bulkPartial, false, pen.penMm(), bulkEff);
                        armorMm = bestArmor;
                        aspect = "舱壁";
                    }
                }
            }
        }
        // 多层水平装甲：逐层消耗穿深
        if (deckHit && protectedForDeck && !target.getDeckLayers().isEmpty()) {
            double remaining = pen.penMm();
            double cos = Math.cos(Math.toRadians(Math.min(85.0D, Math.max(0.0D,
                    fallAngle + target.getDeckIncline()))));
            double cumulative = 0.0D;
            boolean all = true;
            boolean partial = false;
            for (double[] layer : target.getDeckLayers()) {
                double eff = layer[0] / Math.max(0.15D, cos);
                cumulative += eff;
                if (remaining >= eff) {
                    remaining -= eff * 0.8D;
                } else {
                    all = false;
                    partial = remaining >= eff * 0.7D;
                    break;
                }
            }
            pen = new CombatMath.Penetration(all, !all && partial, false, pen.penMm(), cumulative);
        }

        // 过穿：引信未起爆，或贯穿两侧船壳
        double entryArmor = armorMm;
        double exitArmor = armorMm;
        double dirLen = Math.max(1.0E-6D, Math.hypot(shell.getWaterX() - shell.getStartX(),
                shell.getWaterY() - shell.getStartY()));
        double shellDirX = (shell.getWaterX() - shell.getStartX()) / dirLen;
        double shellDirY = (shell.getWaterY() - shell.getStartY()) / dirLen;
        double chord = com.tacticalwargame.map.MapGeometry.pathThroughHull(
                target, shell.getImpactX(), shell.getImpactY(), shellDirX, shellDirY);
        double internalArmor = Math.max(5.0D, chord * 1.5D);
        boolean fuzeArmed = hitProfile.fuzeSensitivity() <= 0.0D
                || entryArmor >= hitProfile.fuzeSensitivity();
        boolean throughBoth = pen.penetrated()
                && !"HE".equalsIgnoreCase(hitProfile.shellType())
                && pen.penMm() >= entryArmor + exitArmor + internalArmor;
        // 击穿装甲后的剩余速度：穿深余量越大越快
        double armorRatio = pen.penMm() > 0.0D ? armorMm / pen.penMm() : 1.0D;
        double residualFactor = Math.sqrt(Math.max(0.0D, 1.0D - armorRatio * armorRatio));
        double internalSpeed = shell.getImpactSpeed() * Math.max(0.1D, residualFactor);
        // 引信延时：起爆前是否已经飞出舰体
        double travelBeforeBurst = internalSpeed * Math.max(0.0D, hitProfile.fuzeDelay());
        double pathInside = Math.max(3.0D, chord);
        boolean lateBurst = pen.penetrated() && fuzeArmed
                && travelBeforeBurst > pathInside;
        boolean torpedoShell = hitProfile.isTorpedo();
        double torpedoEffectiveWarhead = 0.0D;
        boolean overpen = !torpedoShell && pen.penetrated() && (!fuzeArmed || lateBurst);
        String overpenText = !overpen ? ""
                : (lateBurst ? "（引信延迟）" : "（未起爆）");	
        String penText;
        if (pen.penetrated()) {
            penText = "击穿" + aspect + overpenText;
        } else if (pen.partial()) {
            penText = "半穿" + aspect;
        } else if (pen.bounced()) {
            penText = "跳弹";
        } else {
            penText = "未击穿";
        }
        double damageMultiplierModule = 1.0D;
        boolean canHitInternal = !superstructureHit && (deckHit || shell.getEntryHeight() <= target.getDeckHeight() + 0.01D);
        double burstTravel = Math.min(Math.max(0.0D, travelBeforeBurst), chord);
        double burstX = shell.getImpactX() + shellDirX * burstTravel;
        double burstY = shell.getImpactY() + shellDirY * burstTravel;
        double burstAlong = target.alongFraction(burstX, burstY);
        double tanFallForModules = Math.tan(Math.toRadians(Math.min(85.0D,
                Math.max(0.0D, fallAngle))));
        double burstHeight = shell.getEntryHeight() - tanFallForModules * burstTravel;
        double halfBeamForModule = Math.max(1.0D, target.getBeamWidth() * 0.5D);
        double entryLatMeters = (shell.getImpactX() - target.getPosX()) * beamX
                + (shell.getImpactY() - target.getPosY()) * beamY;
        double entryLatFraction = entryLatMeters / halfBeamForModule;
        double burstLatFraction = ((burstX - target.getPosX()) * beamX
                + (burstY - target.getPosY()) * beamY) / halfBeamForModule;
        int entryModule = canHitInternal
                ? target.internalModuleIndexAt(alongForHit, shell.getEntryHeight(),
                        entryLatFraction) : -1;
        int burstModule = canHitInternal && !overpen
                ? target.internalModuleIndexAt(burstAlong, burstHeight, burstLatFraction) : -1;
        int internalIndex = overpen ? entryModule : burstModule;
        String internalType = internalIndex >= 0
                ? target.getInternalModules().get(internalIndex)[0] : null;
        boolean isApShellRaw = "AP".equalsIgnoreCase(hitProfile.shellType());
        boolean isSapShell = "SAP".equalsIgnoreCase(hitProfile.shellType());
        boolean isHeShell = "HE".equalsIgnoreCase(hitProfile.shellType());
        // SAP 动能穿透后按 APHE 结算
        boolean isApShellForDamage = isApShellRaw || (isSapShell && pen.penetrated());
        // 成员损伤：APHE 按口径分档；SAP/HE 看装药
        
        // 核心内构命中时用大值，但按舰船人数封顶，避免小船被一发带走
        double baseCrew;
        if (hitProfile.caliber() <= 152.0D) {
            baseCrew = 35.0D;
        } else if (hitProfile.caliber() <= 203.0D) {
            baseCrew = 50.0D;
        } else if (hitProfile.caliber() <= 300.0D) {
            baseCrew = 80.0D;
        } else if (hitProfile.caliber() <= 356.0D) {
            baseCrew = 120.0D;
        } else {
            baseCrew = 150.0D;
        }
        boolean blastPenetrated = (isSapShell || isHeShell) && !pen.penetrated() && !pen.bounced()
                && (penTable != null ? penTable.blast : hitProfile.explosiveMass() * 10.0D) >= armorMm;
        boolean coreModule = "engine".equals(internalType) || "boiler".equals(internalType)
                || "magazine".equals(internalType);
        if (coreModule && pen.penetrated()) {
            baseCrew = Math.min(600.0D, target.getMaxHp() * 0.45D);
        }
        double rawDamage;
        if (torpedoShell) {
            double warhead = Math.max(1.0D, hitProfile.explosiveMass());
            double[] bulge = target.hitTorpedoBulge(warhead);
            if (bulge != null) {
                warhead = warhead * (1.0D - bulge[0]);
                this.logTo(shell.getOwnerId(), "[防雷鼓包] " + target.getDisplayName()
                        + " 鼓包削减鱼雷当量 " + Math.round(bulge[0] * 100.0D)
                        + "%，耐久 -" + Math.round(bulge[1])
                        + "，浮力 -" + Math.round(bulge[2]) + " t");
            }
            torpedoEffectiveWarhead = warhead;
            baseCrew = Math.min(target.getMaxHp() * 0.35D, warhead * 0.4D);
            rawDamage = baseCrew;
        } else if (isApShellForDamage) {
            rawDamage = baseCrew * CombatMath.falloff(tableDistance, hitProfile.range());
        } else {
            double explosive = hitProfile.explosiveMass();
            rawDamage = (coreModule && pen.penetrated() ? baseCrew
                    : (explosive > 0.0D ? explosive * 8.0D : baseCrew))
                    * CombatMath.falloff(tableDistance, hitProfile.range());
        }
        if (moduleName != null && pen.penetrated()) {
            damageMultiplierModule = 1.3D;
        }
        boolean isApShell = "AP".equalsIgnoreCase(hitProfile.shellType());
        if (torpedoShell && pen.penetrated()) {
            double w = Math.max(1.0D, torpedoEffectiveWarhead);
            double diameter = 0.6D * Math.cbrt(w);
            double area = Math.PI * diameter * diameter / 4.0D;
            target.addBreach(area, 4.0D, target.breachCapacity(), this.ticks);
            this.logTo(shell.getOwnerId(), "[损管] " + target.getDisplayName()
                    + " 中雷，破口直径约 " + String.format("%.1f", diameter) + " m");
        }
        if (!deckHit && (pen.penetrated() || blastPenetrated)) {
            if (!isApShell) {
                // 高爆/半穿命中船壳：只有接近水线的命中才可能进水
                double entryH = shell.getEntryHeight();
                if (entryH <= 1.5D && this.random.nextDouble() < 0.32D) {
                    double armorFactor = armorMm < 25.0D ? 1.0D : 0.6D;
                    double w = Math.max(0.5D, hitProfile.explosiveMass());
                    double diameter = 0.35D * Math.cbrt(w) * armorFactor;
                    double area = Math.PI * diameter * diameter / 4.0D;
                    double cap = target.breachCapacity() * 0.5D;
                    double depth = Math.max(0.2D, 1.0D - entryH * 0.5D);
                    target.addBreach(area, depth, cap, this.ticks);
                    this.logTo(shell.getOwnerId(), "[损管] " + target.getDisplayName()
                            + " 水线附近破口，直径约 " + String.format("%.2f", diameter) + " m");
                }
            }
            if (pen.penetrated() && isApShell
                    && ("engine".equals(internalType) || "boiler".equals(internalType))) {
                double w = Math.max(0.5D, hitProfile.explosiveMass());
                double diameter = 0.5D * Math.cbrt(w);
                double area = Math.PI * diameter * diameter / 4.0D;
                target.addBreach(area, 2.0D, target.breachCapacity(), this.ticks);
                this.logTo(shell.getOwnerId(), "[损管] " + target.getDisplayName()
                        + " 动力舱被击穿，破口直径约 " + String.format("%.2f", diameter) + " m");
            }
        }
        if (blastPenetrated) {
            penText = "炸穿" + (deckHit ? "甲板" : "船壳");
        }
        // 过穿只算动能伤害：0.05 × 弹重 × 落速² / 1e6
        double kineticOverpen = 0.05D * hitProfile.shellMass()
                * internalSpeed * internalSpeed / 1.0E6D;
        if (blastPenetrated) {
            double explosive = hitProfile.explosiveMass();
            rawDamage = (explosive > 0.0D ? explosive * 8.0D : rawDamage)
                    * CombatMath.falloff(tableDistance, hitProfile.range());
        }
        double nonPenMul = isApShellForDamage ? 0.15D : 0.05D;
        double normalDamage = (pen.penetrated() ? rawDamage
                : (blastPenetrated ? rawDamage * 0.5D
                : (pen.partial() ? rawDamage * 0.5D : (pen.bounced() ? 0.0D : rawDamage * nonPenMul))));
        double overpenCrew = Math.min(10.0D, Math.max(2.0D,
                hitProfile.caliber() / 30.0D * (internalType != null ? 1.5D : 1.0D)));
        double damage = overpen ? overpenCrew
                : normalDamage * damageMultiplierModule;
        // 模块伤害：路径经过的模块吃动能，炸点模块吃爆炸
        double moduleKinetic;
        if (hitProfile.caliber() > 150.0D && internalSpeed >= 300.0D) {
            moduleKinetic = 100.0D;
        } else {
            moduleKinetic = Math.min(100.0D, (internalSpeed / 300.0D)
                    * (hitProfile.caliber() / 150.0D) * 15.0D);
        }
        double moduleExplosive = hitProfile.explosiveMass() * 8.0D;
        double entryAlong = alongForHit;
        double pathLo = Math.min(entryAlong, overpen ? target.alongFraction(
                shell.getImpactX() + shellDirX * chord,
                shell.getImpactY() + shellDirY * chord) : burstAlong);
        double pathHi = Math.max(entryAlong, overpen ? target.alongFraction(
                shell.getImpactX() + shellDirX * chord,
                shell.getImpactY() + shellDirY * chord) : burstAlong);
        boolean anyDetonation = false;
        if (!superstructureHit && (deckHit || shell.getEntryHeight() <= target.getDeckHeight() + 0.01D)) {
            if (pen.penetrated()) {
                // 路径上的模块（沿舰长 + 弹道高度同时匹配）
                double pathEndTravel = overpen ? chord : burstTravel;
                double endAlongForModule = overpen
                        ? target.alongFraction(shell.getImpactX() + shellDirX * chord,
                                shell.getImpactY() + shellDirY * chord)
                        : burstAlong;
                double alongPerMeter = (endAlongForModule - alongForHit) / Math.max(0.001D, chord);
                double latPerMeter = shellDirX * beamX + shellDirY * beamY;
                for (int mi = 0; mi < target.getInternalModules().size(); mi++) {
                    String[] mm = target.getInternalModules().get(mi);
                    double from = Double.parseDouble(mm[1]);
                    double to = Double.parseDouble(mm[2]);
                    double modHFrom = mm.length >= 5 ? Double.parseDouble(mm[3]) : -1000.0D;
                    double modHTo = mm.length >= 5 ? Double.parseDouble(mm[4]) : 1000.0D;
                    double sLo = 0.0D, sHi = pathEndTravel;
                    if (Math.abs(alongPerMeter) < 1.0E-9D) {
                        if (alongForHit < from || alongForHit > to) {
                            continue;
                        }
                    } else {
                        double sA = (from - alongForHit) / alongPerMeter;
                        double sB = (to - alongForHit) / alongPerMeter;
                        sLo = Math.max(sLo, Math.min(sA, sB));
                        sHi = Math.min(sHi, Math.max(sA, sB));
                        if (sHi < sLo - 1.0E-6D) {
                            continue;
                        }
                    }
                    double modLatFrom = mm.length >= 7 ? Double.parseDouble(mm[5]) * halfBeamForModule : -1000.0D;
                    double modLatTo = mm.length >= 7 ? Double.parseDouble(mm[6]) * halfBeamForModule : 1000.0D;
                    if (Math.abs(latPerMeter) < 1.0E-9D) {
                        if (entryLatMeters < modLatFrom || entryLatMeters > modLatTo) {
                            continue;
                        }
                    } else {
                        double latA = (modLatFrom - entryLatMeters) / latPerMeter;
                        double latB = (modLatTo - entryLatMeters) / latPerMeter;
                        sLo = Math.max(sLo, Math.min(latA, latB));
                        sHi = Math.min(sHi, Math.max(latA, latB));
                        if (sHi < sLo - 1.0E-6D) {
                            continue;
                        }
                    }
                    double hLo = shell.getEntryHeight() - tanFallForModules * sHi;
                    double hHi = shell.getEntryHeight() - tanFallForModules * sLo;
                    if (hLo > modHTo || hHi < modHFrom) {
                        continue;
                    }
                    double dmg = moduleKinetic;
                    if (anyDetonation |= target.damageInternalModule(mi, dmg, this.ticks)) {
                        this.logTo(shell.getOwnerId(), "[殉爆] " + target.getDisplayName() + " 弹药库殉爆，被击沉！");
                    }
                }
                if (!overpen && burstModule >= 0) {
                    if (anyDetonation |= target.damageInternalModule(
                            burstModule, moduleExplosive, this.ticks)) {
                        this.logTo(shell.getOwnerId(), "[殉爆] " + target.getDisplayName() + " 弹药库殉爆，被击沉！");
                    }
                }
            } else if (blastPenetrated && entryModule >= 0) {
                if (anyDetonation |= target.damageInternalModule(
                        entryModule, moduleExplosive * 0.5D, this.ticks)) {
                    this.logTo(shell.getOwnerId(), "[殉爆] " + target.getDisplayName() + " 弹药库殉爆，被击沉！");
                }
            }
            if (turretIndex >= 0 && pen.penetrated()) {
                double turretDmg = moduleKinetic + (overpen ? 0.0D : moduleExplosive);
                target.damageTurret(turretIndex, turretDmg, this.ticks);
            }
        }
        boolean sunkBefore = target.isAlive();
        target.damage(damage);
        boolean sunk = sunkBefore && !target.isAlive();
        boolean attackerIsA = shell.getOwnerId().equals(this.playerA);
        if (attackerIsA) {
            this.damageA += damage;
        } else {
            this.damageB += damage;
        }
        if (sunk) {
            if (attackerIsA) {
                this.killsA++;
            } else {
                this.killsB++;
            }
        }
        if (target.isAlive() && hitProfile.explosiveMass() > 0.0D && damage > 0.0D) {
            double fireProb = 0.10D + this.random.nextDouble() * 0.30D;
            if (this.random.nextDouble() < fireProb) {
                boolean nearMag = target.magazineNear(burstAlong, 0.04D);
                double fireSeconds = 60.0D + this.random.nextDouble() * 120.0D;
                target.addFire(nearMag, this.ticks, fireSeconds);
                this.logTo(target.getOwnerId(), "[起火] " + target.getDisplayName() + " 被炮弹击中起火（"
                        + (nearMag ? "弹药库附近" : "其他舱室") + "，预计 " + Math.round(fireSeconds) + " 秒）");
            }
        }
        shell.resolve(true, damage);
        this.impacts.add(new Impact(shell.getId(), target.getId(), shell.getWaterX(), shell.getWaterY(),
                true, damage, sunk));
        String targetName = target.getDisplayName();
        if (sunk) {
            this.logTo(shell.getOwnerId(), "[战果] 击沉敌方 " + targetName + "。");
            this.logTo(target.getOwnerId(), "[战损] 我方 " + targetName + " 被击沉。");
            this.log("[战况] 一艘战舰沉没。");
        } else if (damage > 0.0D) {
            this.recordSalvo(shell, true, null);
            this.logTo(shell.getOwnerId(), "[炮击] 命中敌舰 " + targetName + "，" + penText + "，伤害 " + Math.round(damage) + "（" + (moduleName == null ? "" : moduleName + "，") + hitProfile.name() + " " + Math.round(hitProfile.caliber()) + "mm，穿深 " + Math.round(pen.penMm()) + " / 等效 " + Math.round(pen.effectiveArmorMm()) + " mm，落角 " + Math.round(shell.getImpactAngleDeg()) + "°）。");
            this.logTo(target.getOwnerId(), "[战损] 我方 " + targetName + " 被击中，损失 " + Math.round(damage) + "。");
        } else {
            this.recordSalvo(shell, true, null);
            this.logTo(shell.getOwnerId(), "[炮击] 命中敌舰 " + targetName + "，" + penText + "（" + hitProfile.name() + "，穿深 " + Math.round(pen.penMm()) + " / 等效 " + Math.round(pen.effectiveArmorMm()) + " mm）。");
            this.logTo(target.getOwnerId(), "[战损] 我方 " + targetName + " 被命中，装甲挡下了这一发。");
        }
    }

    /** 落点附近有敌舰时，只给那一方发警报（不暴露开火方是谁）。 */
    private void notifyNearMiss(ShellProjectile shell) {
        for (Ship ship : this.ships) {
            if (!ship.isAlive() || ship.getOwnerId().equals(shell.getOwnerId())) {
                continue;
            }
            double dist = Math.hypot(ship.getPosX() - shell.getImpactX(), ship.getPosY() - shell.getImpactY());
            if (dist <= 600.0D) {
                this.logTo(ship.getOwnerId(), "[警报] 我方 " + ship.getDisplayName()
                        + " 遭到敌方炮击，弹着点距离约 " + Math.round(dist) + " 米。");
            }
        }
    }

    /**
     * 穿深阶梯：穿深 >= 装甲*1.5 重创，>= 装甲 中创，>= 装甲*0.6 轻伤，否则跳弹。
     */
    private double computeDamage(ShellProjectile shell, Ship target) {
        Ship attacker = this.shipById(shell.getAttackerId());
        if (attacker == null) {
            return 0.0D;
        }
        WeaponProfile profile = attacker.findWeapon(shell.getWeaponId());
        if (profile == null) {
            // 攻击方已沉没或武器被移除：用默认主炮兜底，绝不 NPE
            profile = WeaponCatalog.defaultGun();
        }
        double distance = Math.hypot(target.getPosX() - shell.getStartX(), target.getPosY() - shell.getStartY());
        return CombatMath.penetrationDamage(profile, target.getStats().getArmor(), distance);
    }

    /**
     * 穿深阶梯结算（纯函数，便于单测）。
     *
     * <p>穿深 = 火力 × 距离衰减 ×（鱼雷 1.6）。穿深 ≥ 装甲×1.5 重创 240；
     * ≥ 装甲 中创 120；≥ 装甲×0.6 轻伤 45；否则跳弹 0。鱼雷再 ×1.4。</p>
     */
    public static double penetrationDamage(double firepower, double armor, FireWeaponType weapon,
                                           double distance, double range) {
        double falloff = range <= 0.0D ? 1.0D : Math.max(0.55D, 1.0D - 0.25D * (distance / range));
        double penetration = firepower * falloff * (weapon == FireWeaponType.TORPEDO ? 1.6D : 1.0D);
        double safeArmor = Math.max(1.0D, armor);

        double base;
        if (penetration >= safeArmor * 1.5D) {
            base = 240.0D;
        } else if (penetration >= safeArmor) {
            base = 120.0D;
        } else if (penetration >= safeArmor * 0.6D) {
            base = 45.0D;
        } else {
            base = 0.0D;
        }
        return base * (weapon == FireWeaponType.TORPEDO ? 1.4D : 1.0D);
    }

    /** 落点是否落在舰船碰撞圆内（纯函数）。 */
    public static boolean isHit(double impactX, double impactY, double shipX, double shipY, double hitRadius) {
        return Math.hypot(impactX - shipX, impactY - shipY) <= hitRadius;
    }

    // ---------------------------------------------------------------- 阵型

    /**
     * 给一组船下达阵型指令。
     *
     * @return null 表示成功；否则是失败原因
     */
    public String applyFormation(UUID owner, List<Integer> shipIds, FormationType type,
                                 int flagshipId, double spacing) {
        return applyFormation(owner, shipIds, type, flagshipId, spacing, -1.0D);
    }

    /**
     * @param speedOverride 大于等于 0 时强制使用该舰队速度（0 = 原地列阵）
     */
    public String applyFormation(UUID owner, List<Integer> shipIds, FormationType type,
                                 int flagshipId, double spacing, double speedOverride) {
        if (type == null) {
            return "未知阵型";
        }
        List<Ship> selected = new ArrayList<>();
        for (Integer id : shipIds) {
            Ship ship = this.shipById(id);
            if (ship == null || !ship.getOwnerId().equals(owner) || !ship.isAlive()) {
                return "存在不属于你的舰船";
            }
            selected.add(ship);
        }
        if (selected.isEmpty()) {
            return "没有可编队的舰船";
        }
        if (!type.allows(selected.size())) {
            return type.getDisplayName() + " 至少需要 " + type.getMinShips() + " 艘舰船";
        }

        Ship flagship = this.shipById(flagshipId);
        if (flagship == null || !selected.contains(flagship)) {
            flagship = selected.get(0);
        }

        // 速度：行进中保持旗舰当前航速，静止时原地列阵
        double slowest = Double.MAX_VALUE;
        for (Ship ship : selected) {
            slowest = Math.min(slowest, ship.getStats().getMaxSpeed());
        }
        if (slowest == Double.MAX_VALUE) {
            slowest = 0.0D;
        }
        double fleetSpeed;
        if (speedOverride >= 0.0D) {
            fleetSpeed = speedOverride;
        } else if (flagship.getSpeed() > 1.0D) {
            fleetSpeed = Math.min(flagship.getSpeed(), slowest);
        } else {
            fleetSpeed = 0.0D;
        }

        double heading = flagship.getHeading();
        SimplePose flagshipPose = new SimplePose(flagship.getPosX(), flagship.getPosY(),
                heading, flagship.getSpeed());
        List<SimplePose> poses = new ArrayList<>();
        int flagshipIndex = selected.indexOf(flagship);
        for (Ship ship : selected) {
            poses.add(new SimplePose(ship.getPosX(), ship.getPosY(), ship.getHeading(), ship.getSpeed()));
        }
        List<SimplePoint> slots = FormationUtil.assign(type, poses, flagshipIndex, spacing);

        long orderId = this.nextFormationOrderId++;
        List<Integer> ids = new ArrayList<>();
        for (int i = 0; i < selected.size(); i++) {
            Ship ship = selected.get(i);
            SimplePoint slot = slots.get(i);
            if (slot == null) {
                continue;
            }
            SimplePoint offset = FormationUtil.localOffset(flagshipPose, slot);
            ship.setFormationOrder(offset.x(), offset.y(), heading, type, orderId, fleetSpeed);
            ship.order(heading, fleetSpeed);
            ship.updateFormationTarget(slot.x(), slot.y(), heading);
            ids.add(ship.getId());
        }
        if (ids.isEmpty()) {
            return "阵位计算失败";
        }
        // 同一玩家只保留一条编队，避免旧编队继续更新同一批船
        this.formationOrders.entrySet().removeIf(entry -> entry.getValue().owner.equals(owner));
        FormationOrder order = new FormationOrder(owner, type, flagship.getId(), ids, fleetSpeed);
        order.startTick = this.ticks;
        order.chain.add(flagship.getId());
        java.util.List<Integer> followers = new java.util.ArrayList<>();
        for (Integer id : ids) {
            if (id != flagship.getId()) {
                followers.add(id);
            }
        }
        double frad = Math.toRadians(heading);
        double ffx = Math.sin(frad);
        double ffy = -Math.cos(frad);
        double fbx = flagship.getPosX();
        double fby = flagship.getPosY();
        followers.sort((a, b) -> {
            Ship sa = this.shipById(a);
            Ship sb = this.shipById(b);
            double pa = sa == null ? 0.0D : (sa.getPosX() - fbx) * ffx + (sa.getPosY() - fby) * ffy;
            double pb = sb == null ? 0.0D : (sb.getPosX() - fbx) * ffx + (sb.getPosY() - fby) * ffy;
            return Double.compare(pb, pa);
        });
        order.chain.addAll(followers);
        this.formationOrders.put(orderId, order);
        this.logTo(owner, "[阵型] 我方 " + selected.size() + " 艘舰船开始编队："
                + type.getDisplayName() + "（旗舰 " + flagship.getDisplayName() + "，航速上限 "
                + Math.round(fleetSpeed) + "）。");
        return null;
    }

    /** 玩家拖拽新航向时调用：立即解散这些船的阵型。 */    /** 玩家拖拽新航向时调用：立即解散这些船的阵型。 */
    public void clearFormationTargets(UUID owner, List<Integer> shipIds) {
        for (Ship ship : this.ships) {
            if (!ship.getOwnerId().equals(owner)) {
                continue;
            }
            if (shipIds != null && !shipIds.isEmpty() && !shipIds.contains(ship.getId())) {
                continue;
            }
            ship.clearFormationTarget();
        }
        // 只把这几艘船从订单里摘掉，未框选的船继续跟随旗舰
        for (Iterator<FormationOrder> it = this.formationOrders.values().iterator(); it.hasNext(); ) {
            FormationOrder order = it.next();
            if (!order.owner.equals(owner)) {
                continue;
            }
            if (shipIds != null) {
                order.remaining.removeAll(shipIds);
            }
            if (order.remaining.isEmpty()) {
                it.remove();
            }
        }
    }

    // ---------------------------------------------------------------- 开火

    /**
     * 开火：对每艘被框选的舰船分别结算。
     *
     * <p>AUTO：从 targets 里挑一个可见且在射程内的目标，服务端算提前量（迭代两次），
     * 散布半径 ×2 作为惩罚。MANUAL：直接用客户端给的瞄准点，散布固定 15 米。</p>
     */
    /**
     * 开火：对每艘被框选的舰船分别结算。
     *
     * <p>AUTO：先按策略把 attackers 分配到 targets（集火），再对各自目标算提前量，
     * 散布 ×2 作为惩罚。MANUAL：直接用客户端给的瞄准点，散布固定 15 米。</p>
     */
    public FireResult fire(UUID owner, List<Integer> attackers, List<Integer> targets,
                           FireWeaponMode mode, FireStrategy strategy, FireWeaponType weapon,
                           double aimX, double aimY) {
        return this.fire(owner, attackers, targets, mode, strategy, weapon, aimX, aimY, 0.0D, 0.0D);
    }

    public FireResult fire(UUID owner, List<Integer> attackers, List<Integer> targets,
                           FireWeaponMode mode, FireStrategy strategy, FireWeaponType weapon,
                           double aimX, double aimY, double torpedoDepthM, double torpedoRangeM) {
        List<Integer> fired = new ArrayList<>();
        List<String> failures = new ArrayList<>();
        List<ShellProjectile> spawned = new ArrayList<>();
        if (this.ended) {
            failures.add("战斗已结束");
            return new FireResult(fired, failures, spawned);
        }

        Map<Integer, Ship> assignment = new LinkedHashMap<>();
        if (mode == FireWeaponMode.AUTO) {
            List<Ship> candidates = this.collectCandidates(owner, targets);
            if (candidates.isEmpty()) {
                failures.add("没有可攻击的敌方目标");
                return new FireResult(fired, failures, spawned);
            }
            assignment = this.assignTargets(owner, attackers, candidates, strategy, weapon);
        }

        Map<Integer, Integer> focusCount = new LinkedHashMap<>();
        Map<Integer, String> focusName = new LinkedHashMap<>();

        for (Integer attackerId : attackers) {
            Ship attacker = this.shipById(attackerId);
            if (attacker == null || !attacker.getOwnerId().equals(owner)) {
                failures.add("舰船 " + attackerId + " 不属于你");
                continue;
            }
            WeaponProfile profile = this.resolveWeapon(attacker, weapon);
            if (profile == null) {
                failures.add(attacker.getDisplayName() + "：未挂载" + weapon.getDisplayName());
                continue;
            }
            String error = this.validateCommon(attacker, profile);
            if (error != null) {
                failures.add(attacker.getDisplayName() + "：" + error);
                continue;
            }

            double range = profile.range();
            if (profile.isTorpedo()) {
                if (profile.torpedoMaxRange() > range) {
                    range = profile.torpedoMaxRange();
                }
                if (torpedoRangeM > range) {
                    range = torpedoRangeM;
                }
            }
            double weaponSpeed = profile.projectileSpeed();

            double centerX;
            double centerY;
            int assignedTargetId = -1;

            if (mode == FireWeaponMode.AUTO) {
                Ship target = assignment.get(attackerId);
                if (target == null || !target.isAlive()) {
                    failures.add(attacker.getDisplayName() + "：没有射程内且可见的目标");
                    continue;
                }
                double targetDist = Math.hypot(target.getPosX() - attacker.getPosX(),
                        target.getPosY() - attacker.getPosY());
                if (targetDist > range) {
                    failures.add(attacker.getDisplayName() + "：目标超出射程（"
                            + Math.round(targetDist) + " / " + Math.round(range) + " 米）");
                    continue;
                }
                if (!this.isSpottedBy(owner, target)) {
                    failures.add(attacker.getDisplayName() + "：目标不可见");
                    continue;
                }
                // 提前量：用“实际飞行时间”迭代，而不是拿初速直接除距离
                double rad = Math.toRadians(target.getHeading());
                double vx = Math.sin(rad) * target.getSpeed();
                double vy = -Math.cos(rad) * target.getSpeed();
                double px = target.getPosX();
                double py = target.getPosY();
                for (int iter = 0; iter < 4; iter++) {
                    double d = Math.hypot(px - attacker.getPosX(), py - attacker.getPosY());
                    double seconds = CombatMath.ballisticFlightTicks(profile, d) / 20.0D;
                    px = target.getPosX() + vx * seconds;
                    py = target.getPosY() + vy * seconds;
                }
                centerX = px;
                centerY = py;
                assignedTargetId = target.getId();
                focusCount.merge(target.getId(), 1, Integer::sum);
                focusName.put(target.getId(), target.getDisplayName());
            } else {
                double distance = Math.hypot(aimX - attacker.getPosX(), aimY - attacker.getPosY());
                if (distance > range) {
                    failures.add(attacker.getDisplayName() + "：瞄准点超出射程（"
                            + Math.round(distance) + " / " + Math.round(range) + " 米）");
                    continue;
                }
                centerX = aimX;
                centerY = aimY;
            }

            double distanceToCenter = Math.hypot(centerX - attacker.getPosX(), centerY - attacker.getPosY());
            double radius = CombatMath.spreadRadius(profile, distanceToCenter,
                    mode == FireWeaponMode.MANUAL);
            double torpBaseX = 0.0D, torpBaseY = 0.0D;
            int torpBaseN = 0;
            for (Integer aid : attackers) {
                Ship aship = this.shipById(aid);
                if (aship != null) {
                    torpBaseX += aship.getPosX();
                    torpBaseY += aship.getPosY();
                    torpBaseN++;
                }
            }
            if (torpBaseN > 0) {
                torpBaseX /= torpBaseN;
                torpBaseY /= torpBaseN;
            }

            int salvo = Math.max(1, profile.salvoCount());
            // 主炮塔逐座过滤已在 resolveWeapon 内完成，这里不再按整体比例缩减
            java.util.List<double[]> tubeStarts = new java.util.ArrayList<>();
            if (profile.isTorpedo()) {
                double torpH = Math.toRadians(attacker.getHeading());
                double torpFX = Math.sin(torpH), torpFY = -Math.cos(torpH);
                double torpBX = Math.cos(torpH), torpBY = Math.sin(torpH);
                double aimDeg = Math.toDegrees(Math.atan2(centerX - attacker.getPosX(),
                        -(centerY - attacker.getPosY())));
                double rel = ((aimDeg - attacker.getHeading()) % 360.0D + 540.0D) % 360.0D - 180.0D;
                java.util.List<double[]> eligibleMounts = new java.util.ArrayList<>();
                for (int mi = 0; mi < attacker.getTorpedoMounts().size(); mi++) {
                    double[] mount = attacker.getTorpedoMounts().get(mi);
                    double arcFrom = mount[3], arcTo = mount[4];
                    boolean inArc = arcFrom <= arcTo
                            ? (rel >= arcFrom && rel <= arcTo)
                            : (rel >= arcFrom || rel <= arcTo);
                    if (inArc) {
                        double[] copy = java.util.Arrays.copyOf(mount, 6);
                        copy[5] = mi;
                        eligibleMounts.add(copy);
                    }
                }
                int eligibleCount = eligibleMounts.size();
                for (int em = 0; em < eligibleCount; em++) {
                    double[] mount = eligibleMounts.get(em);
                    double along = (mount[0] - 0.5D) * attacker.getHullLength();
                    double lat = mount[1] * attacker.getBeamWidth() * 0.5D;
                    double mx = attacker.getPosX() + torpFX * along + torpBX * lat;
                    double my = attacker.getPosY() + torpFY * along + torpBY * lat;
                    int tubes = Math.max(1, (int) Math.round(mount[2]));
                    int originalMount = (int) mount[5];
                    double mountAngle = attacker.getTorpedoAngle(originalMount);
                    for (int ti = 0; ti < tubes; ti++) {
                        double off = (ti - (tubes - 1) / 2.0D) * 2.4D;
                        tubeStarts.add(new double[]{mx + torpBX * off, my + torpBY * off,
                                ti, tubes, em, eligibleCount, originalMount, mountAngle,
                                off, mount[0], mount[1]});
                    }
                }
                if (tubeStarts.isEmpty()) {
                    failures.add(attacker.getDisplayName() + "：鱼雷射界不支持（方位 "
                            + Math.round(rel) + "°）");
                    continue;
                }
                salvo = Math.min(salvo, tubeStarts.size());
            }
            salvo = Math.min(salvo, Math.max(1, attacker.ammoOf(profile.id())));
            attacker.consumeWeapon(profile.id(), salvo);

            long salvoId = this.nextSalvoId++;
            SalvoTracker salvoTracker = new SalvoTracker();
            salvoTracker.total = salvo;
            this.salvos.put(salvoId, salvoTracker);

            int predictedTicks = CombatMath.ballisticFlightTicks(profile, distanceToCenter);
            java.util.Set<Integer> usedTorpMounts = new java.util.HashSet<>();
            int shipFireDelay = profile.isTorpedo() ? this.random.nextInt(30) : 0;

            for (int i = 0; i < salvo; i++) {
                double u = this.random.nextDouble();
                double r = radius * Math.sqrt(-2.0D * Math.log(1.0D - u));
                double theta = Math.PI * 2.0D * this.random.nextDouble();
                double impactX = centerX + Math.cos(theta) * r;
                double impactY = centerY + Math.sin(theta) * r;

                if (profile.isTorpedo()) {
                    double torpRange = torpedoRangeM > 0.0D
                            ? Math.min(torpedoRangeM, profile.torpedoMaxRange() > 0.0D
                                    ? profile.torpedoMaxRange() : profile.range())
                            : (profile.torpedoMaxRange() > 0.0D ? Math.min(profile.range(), profile.torpedoMaxRange()) : profile.range());
                    if (torpRange <= 0.0D) {
                        torpRange = profile.range();
                    }
                    double speedKnots = profile.torpedoSpeedKnots(torpRange);
                    if (speedKnots <= 0.0D) {
                        speedKnots = 48.0D;
                    }
                    double speedMps = speedKnots * 0.514444D;
                    double depth = torpedoDepthM > 0.0D ? torpedoDepthM : TorpedoSpecs.defaultDepth(profile.id());
                    double dirX = centerX - (torpBaseN > 0 ? torpBaseX : attacker.getPosX());
                    double dirY = centerY - (torpBaseN > 0 ? torpBaseY : attacker.getPosY());
                    if (Math.hypot(dirX, dirY) < 1.0D) {
                        dirX = 1.0D;
                        dirY = 0.0D;
                    }
                    double startX = attacker.getPosX();
                    double startY = attacker.getPosY();
                    double tubeIdx = 0.0D, tubeCnt = 1.0D;
                    double torpSpreadDeg = 0.0D;
                    if (i < tubeStarts.size()) {
                        startX = tubeStarts.get(i)[0];
                        startY = tubeStarts.get(i)[1];
                        tubeIdx = tubeStarts.get(i)[2];
                        tubeCnt = tubeStarts.get(i)[3];
                        torpSpreadDeg = tubeStarts.get(i)[7];
                        usedTorpMounts.add((int) tubeStarts.get(i)[6]);
                    }
                    double baseAng = Math.toDegrees(Math.atan2(dirX, -dirY));
                    double spreadRad = Math.toRadians(baseAng + torpSpreadDeg);
                    double dirLen0 = Math.hypot(dirX, dirY);
                    dirX = Math.sin(spreadRad) * dirLen0;
                    dirY = -Math.cos(spreadRad) * dirLen0;
                    int delayTicks = shipFireDelay + (int) Math.round(tubeIdx) * 20;
                    double tubeOffM = 0.0D, mountFracX = 0.5D, mountFracY = 0.0D;
                    if (i < tubeStarts.size()) {
                        tubeOffM = tubeStarts.get(i)[8];
                        mountFracX = tubeStarts.get(i)[9];
                        mountFracY = tubeStarts.get(i)[10];
                    }
                    TorpedoProjectile torp = new TorpedoProjectile(this.nextTorpedoId++, attacker.getId(),
                            owner, profile.id(), salvoId, startX, startY,
                            dirX, dirY, speedMps, torpRange, depth, profile.explosiveMass(), delayTicks);
                    torp.setLaunchGeometry(mountFracX, mountFracY, tubeOffM,
                            baseAng - attacker.getHeading() + torpSpreadDeg);
                    torp.launchFromShip(attacker);
                    this.torpedoes.add(torp);
                    if (delayTicks == 0) {
                        this.addTorpedoLaunchEvent(torp);
                    }
                    if (i == 0) {
                        this.logTo(owner, "[鱼雷] " + attacker.getDisplayName() + " 发射 " + profile.name()
                                + "，航速 " + Math.round(speedKnots) + " 节，射程 " + Math.round(torpRange)
                                + " m，定深 " + Math.round(depth) + " m，出雷 " + salvo + " 枚。");
                    }
                    continue;
                }                int flightTicks = CombatMath.ballisticFlightTicks(profile,
                        Math.hypot(impactX - attacker.getPosX(), impactY - attacker.getPosY()));
                ShellProjectile shell = new ShellProjectile(this.nextShellId++, attacker.getId(), owner,
                        assignedTargetId, weapon, profile.id(),
                        attacker.getPosX(), attacker.getPosY(),
                        impactX, impactY, Math.max(flightTicks, predictedTicks));
                double[] ballisticRow = com.tacticalwargame.core.math.BallisticsTable.of(profile)
                        .lookup(distanceToCenter);
                shell.setBallistics(ballisticRow[1], ballisticRow[2]);
                shell.setCurve(CombatMath.flightCurve(profile, distanceToCenter));
                shell.setSalvoId(salvoId);
                if (i == 0) {
                    double angle = com.tacticalwargame.core.math.Ballistics
                            .solveElevation(profile.muzzleVelocity(), distanceToCenter,
                                    com.tacticalwargame.core.math.Ballistics.estimateDragK(
                                            profile.shellMass(), profile.caliber()));
                    this.logTo(owner, "[炮击] " + profile.name() + " 仰角 "
                            + String.format("%.1f", angle) + "°，落角 "
                            + Math.round(ballisticRow[1]) + "°。");
                }
                this.shells.add(shell);
                spawned.add(shell);
            }
            if (!usedTorpMounts.isEmpty()) {
                for (Integer tmi : usedTorpMounts) {
                    double oldAngle = attacker.getTorpedoAngle(tmi);
                    double delta = (this.random.nextDouble() * 2.0D - 1.0D) * 0.6D;
                    attacker.setTorpedoAngle(tmi,
                            Math.max(-1.5D, Math.min(1.5D, oldAngle + delta)));
                }
            }
            fired.add(attacker.getId());

            if (mode == FireWeaponMode.MANUAL) {
                this.logTo(owner, "[开火] 我方 " + attacker.getDisplayName() + " 向 ("
                        + Math.round(centerX) + ", " + Math.round(centerY) + ") 海域开火（"
                        + profile.name() + "，齐射 " + salvo + " 发）。");
            }
        }

        // 集火战报：按目标聚合，避免逐船刷屏
        for (Map.Entry<Integer, Integer> entry : focusCount.entrySet()) {
            this.logTo(owner, "[开火] 我方 " + entry.getValue() + " 艘舰船集火敌方 "
                    + focusName.get(entry.getKey()) + "（" + strategy.getDisplayName() + "）。");
        }

        return new FireResult(fired, failures, spawned);
    }

    /** 解析该舰使用的武器：优先自身挂载，缺失时按型号出厂配置兜底。 */
    private WeaponProfile resolveWeapon(Ship ship, FireWeaponType type) {
        boolean torpedo = type == FireWeaponType.TORPEDO;
        WeaponProfile first = null;
        int totalSalvo = 0;
        // 主炮塔逐座生效：找出主炮武器 id（型号首门非鱼雷武器），按座次对应 turretHp
        String mainWeaponId = null;
        ShipModelDef shipModel = ShipCatalog.getModel(ship.getModelId());
        if (shipModel != null) {
            for (com.tacticalwargame.ship.WeaponMount wm : shipModel.getWeapons()) {
                com.tacticalwargame.core.combat.WeaponProfile base = WeaponCatalog.get(wm.getId());
                if (base != null && !base.isTorpedo()) {
                    mainWeaponId = wm.getId();
                    break;
                }
            }
        }
        int turretIdx = 0;
        for (WeaponProfile candidate : LoadoutResolver.resolve(ship.getModelId())) {
            if (candidate.isTorpedo() != torpedo) {
                continue;
            }
            if (!torpedo && mainWeaponId != null && mainWeaponId.equals(candidate.id())
                    && turretIdx < ship.getTurretCount()) {
                boolean aliveTurret = ship.getTurretHp(turretIdx) > 0.0D;
                turretIdx++;
                if (!aliveTurret) {
                    continue;
                }
            }
            if (first == null) {
                first = candidate;
            }
            totalSalvo += Math.max(1, candidate.salvoCount());
        }
        if (first == null) {
            return null;
        }
        ShipModelDef model = ShipCatalog.getModel(ship.getModelId());
        if (model == null || model.getWeapons().isEmpty()) {
            com.tacticalwargame.ship.ShipClassDef classDef = ShipCatalog.getClassOf(ship.getModelId());
            if (classDef != null) {
                int legacy = torpedo
                        ? (int) Math.max(0.0D, classDef.getBaseStats().getTorpedoCount())
                        : classDef.getSalvoCount();
                totalSalvo = Math.max(totalSalvo, Math.max(1, legacy));
            }
        }
        return withSalvo(first, totalSalvo);
    }

    private static WeaponProfile withSalvo(WeaponProfile p, int salvo) {
        return new WeaponProfile(p.id(), p.name(), p.type(), p.damage(), p.range(),
                p.dispersion(), p.reloadTicks(), p.projectileSpeed(), p.ammo(), salvo,
                p.caliber(), p.ballisticK());
    }

    private List<Ship> collectCandidates(UUID owner, List<Integer> targets) {
        List<Ship> out = new ArrayList<>();
        for (Integer id : targets) {
            Ship ship = this.shipById(id);
            if (ship != null && ship.isAlive() && !ship.getOwnerId().equals(owner)) {
                out.add(ship);
            }
        }
        return out;
    }

    /**
     * 集火分配：按策略排出目标优先级，再按「预计需要几艘船才能打沉」分配 attackers，
     * 打不完的顺延到下一个目标。
     */
    private Map<Integer, Ship> assignTargets(UUID owner, List<Integer> attackers,
                                             List<Ship> targets, FireStrategy strategy,
                                             FireWeaponType weapon) {
        double cx = 0.0D;
        double cy = 0.0D;
        int count = 0;
        for (Integer id : attackers) {
            Ship ship = this.shipById(id);
            if (ship != null) {
                cx += ship.getPosX();
                cy += ship.getPosY();
                count++;
            }
        }
        if (count > 0) {
            cx /= count;
            cy /= count;
        }
        final double fleetX = cx;
        final double fleetY = cy;

        List<Ship> ordered = new ArrayList<>(targets);
        if (strategy == FireStrategy.LEAST_HP) {
            ordered.sort((l, r) -> Double.compare(l.getHp() / Math.max(1.0D, l.getMaxHp()),
                    r.getHp() / Math.max(1.0D, r.getMaxHp())));
        } else if (strategy == FireStrategy.HIGH_THREAT) {
            ordered.sort((l, r) -> Integer.compare(
                    ShipCatalog.getPointCost(r.getModelId()), ShipCatalog.getPointCost(l.getModelId())));
        } else {
            ordered.sort((l, r) -> Double.compare(
                    Math.hypot(l.getPosX() - fleetX, l.getPosY() - fleetY),
                    Math.hypot(r.getPosX() - fleetX, r.getPosY() - fleetY)));
        }

        Map<Integer, Ship> assignment = new LinkedHashMap<>();
        int index = 0;
        int budget = ordered.isEmpty() ? 0 : this.estimateShotsNeeded(ordered.get(0), attackers, weapon);

        for (Integer attackerId : attackers) {
            Ship attacker = this.shipById(attackerId);
            if (attacker == null) {
                continue;
            }
            if (budget <= 0) {
                index++;
                if (index >= ordered.size()) {
                    index = ordered.size() - 1;
                }
                budget = this.estimateShotsNeeded(ordered.get(index), attackers, weapon);
                if (index == ordered.size() - 1 && budget <= 0) {
                    budget = 1;
                }
            }
            assignment.put(attackerId, ordered.get(index));
            budget--;
        }
        return assignment;
    }

    /** 粗略估计：打沉目标大概需要几艘船的一轮齐射（至少 1）。 */
    private int estimateShotsNeeded(Ship target, List<Integer> attackers, FireWeaponType weapon) {
        double damagePerShot = 1.0D;
        for (Integer id : attackers) {
            Ship attacker = this.shipById(id);
            if (attacker == null) {
                continue;
            }
            WeaponProfile profile = this.resolveWeapon(attacker, weapon);
            if (profile == null) {
                continue;
            }
            double distance = Math.hypot(target.getPosX() - attacker.getPosX(),
                    target.getPosY() - attacker.getPosY());
            double perShell = CombatMath.penetrationDamage(profile,
                    target.getStats().getArmor(), distance);
            if (perShell > 0.0D) {
                damagePerShot = Math.max(damagePerShot,
                        perShell * Math.max(1, attacker.getSalvoCount()));
            }
        }
        return Math.max(1, (int) Math.ceil(target.getHp() / damagePerShot));
    }
    private String validateCommon(Ship attacker, WeaponProfile weapon) {
        if (!attacker.isAlive()) {
            return "已被击沉";
        }
        if (attacker.hasFormationTarget() && !attacker.isFormationReady()) {
            return "正在编队机动";
        }
        if (weapon == null || weapon.range() <= 0.0D) {
            return "没有可用武器";
        }
        if (!attacker.canFire(weapon.id())) {
            return weapon.name() + " 冷却中或弹药耗尽";
        }
        return null;
    }


    /** 提前量：迭代两次，用预测点重算飞行时间。 */
    private double[] predictImpact(Ship attacker, Ship target, double weaponSpeed) {
        return predictImpactPoint(attacker.getPosX(), attacker.getPosY(),
                target.getPosX(), target.getPosY(), target.getHeading(), target.getSpeed(), weaponSpeed);
    }

    /**
     * 纯函数提前量：目标以 heading/speed 匀速直线运动，求武器飞行到目标所需时间后的交点。
     * 迭代两次即收敛（舰速远小于弹速）。
     */
    public static double[] predictImpactPoint(double attackerX, double attackerY,
                                              double targetX, double targetY,
                                              double targetHeading, double targetSpeed,
                                              double weaponSpeed) {
        double rad = Math.toRadians(targetHeading);
        double vx = Math.sin(rad) * targetSpeed;
        double vy = -Math.cos(rad) * targetSpeed;
        double speed = Math.max(1.0D, weaponSpeed);

        double t = Math.hypot(targetX - attackerX, targetY - attackerY) / speed;
        for (int i = 0; i < 2; i++) {
            double px = targetX + vx * t;
            double py = targetY + vy * t;
            t = Math.hypot(px - attackerX, py - attackerY) / speed;
        }
        return new double[]{targetX + vx * t, targetY + vy * t};
    }
    // ---------------------------------------------------------------- 查询

    public Ship shipById(int id) {
        for (Ship ship : this.ships) {
            if (ship.getId() == id) {
                return ship;
            }
        }
        return null;
    }

    public MapConfig getMap() {
        return this.map;
    }

    public UUID getPlayerA() {
        return this.playerA;
    }

    public UUID getPlayerB() {
        return this.playerB;
    }

    public List<Ship> getShips() {
        return Collections.unmodifiableList(this.ships);
    }

    public long getTicks() {
        return this.ticks;
    }

    public List<String> getWarnings() {
        return Collections.unmodifiableList(this.warnings);
    }

    /** 双方可见（例如击沉这种公开战果）。 */
    private void log(String text) {
        this.pendingLogs.add(new BattleLog(null, text));
    }

    /** 仅发给某一方。 */
    private void logTo(UUID recipient, String text) {
        if (recipient != null && text != null && !text.isEmpty()) {
            this.pendingLogs.add(new BattleLog(recipient, text));
        }
    }

    /** 取走本 tick 新增的日志；调用方按 recipient 精确分发。 */
    public List<BattleLog> drainLogs() {
        List<BattleLog> logs = new ArrayList<>(this.pendingLogs);
        this.pendingLogs.clear();
        return logs;
    }

    /** 取走本 tick 结算完的命中事件。 */
    public record TorpedoLaunch(java.util.UUID ownerId, long id, int attackerId,
                                double startX, double startY,
                                double dirX, double dirY, double rangeM, double speedMps,
                                String weaponId) {
    }

    private final List<TorpedoLaunch> pendingTorpedoLaunches = new ArrayList<>();

    private void addTorpedoLaunchEvent(TorpedoProjectile torp) {
        this.pendingTorpedoLaunches.add(new TorpedoLaunch(torp.getOwnerId(), torp.getId(),
                torp.getAttackerId(), torp.getX(), torp.getY(), torp.getDirX(), torp.getDirY(),
                torp.getMaxRangeM(), torp.getSpeedMps(), torp.getWeaponId()));
    }

    public List<TorpedoLaunch> drainTorpedoLaunches() {
        List<TorpedoLaunch> out = new ArrayList<>(this.pendingTorpedoLaunches);
        this.pendingTorpedoLaunches.clear();
        return out;
    }

    private final java.util.Set<Long> revealedTorpedoesA = new java.util.HashSet<>();
    private final java.util.Set<Long> revealedTorpedoesB = new java.util.HashSet<>();

    /** 敌方视角：鱼雷第一次进入该玩家的弱发现距离时返回揭示事件。 */
    public List<TorpedoLaunch> drainEnemyTorpedoReveals(UUID viewer) {
        List<TorpedoLaunch> out = new ArrayList<>();
        java.util.Set<Long> revealed = viewer.equals(this.playerA)
                ? this.revealedTorpedoesA : this.revealedTorpedoesB;
        for (TorpedoProjectile torp : this.torpedoes) {
            if (torp.getDelayTicks() > 0 || torp.getOwnerId().equals(viewer)
                    || revealed.contains(torp.getId())) {
                continue;
            }
            WeaponProfile profile = WeaponCatalog.get(torp.getWeaponId());
            double weak = profile == null ? 2900.0D : profile.torpedoWeakDetectM();
            double minDist = Double.MAX_VALUE;
            for (Ship ship : this.ships) {
                if (ship.isAlive() && ship.getOwnerId().equals(viewer)) {
                    double d = Math.hypot(ship.getPosX() - torp.getX(),
                            ship.getPosY() - torp.getY());
                    if (d < minDist) {
                        minDist = d;
                    }
                }
            }
            if (minDist <= weak) {
                revealed.add(torp.getId());
                double remaining = torp.getMaxRangeM() - torp.getTraveledM();
                if (remaining > 1.0D) {
                    out.add(new TorpedoLaunch(torp.getOwnerId(), torp.getId(),
                            torp.getAttackerId(), torp.getX(), torp.getY(),
                            torp.getDirX(), torp.getDirY(), remaining,
                            torp.getSpeedMps(), torp.getWeaponId()));
                }
            }
        }
        return out;
    }

    public List<Impact> drainImpacts() {
        List<Impact> out = new ArrayList<>(this.impacts);
        this.impacts.clear();
        return out;
    }

    public boolean involves(UUID playerId) {
        return playerId != null && (playerId.equals(this.playerA) || playerId.equals(this.playerB));
    }

    public UUID opponentOf(UUID playerId) {
        if (this.playerA.equals(playerId)) {
            return this.playerB;
        }
        if (this.playerB.equals(playerId)) {
            return this.playerA;
        }
        return null;
    }

    public boolean orderFleet(UUID owner, List<Integer> shipIds, double heading, double speed) {
        if (this.ended) {
            return false;
        }
        // 编队中转向：保留阵位，只改旗舰航向，阵位随旗舰旋转
        FormationOrder formation = null;
        for (FormationOrder candidate : this.formationOrders.values()) {
            if (candidate.owner.equals(owner)) {
                formation = candidate;
                break;
            }
        }
        boolean touchesFormation = false;
        if (formation != null) {
            touchesFormation = formation.flagshipId >= 0
                    && (shipIds == null || shipIds.isEmpty() || shipIds.contains(formation.flagshipId)
                    || formation.remaining.stream().anyMatch(shipIds::contains));
        }

        if (touchesFormation) {
            formation.fleetSpeed = speed;
            Ship flagship = this.shipById(formation.flagshipId);
            if (flagship != null && flagship.isAlive() && !flagship.isGrounded(this.ticks)) {
                flagship.order(heading, speed);
            }
            // 编队成员不直接下令，继续追击旋转后的阵位
            boolean any = flagship != null;
            for (Integer id : formation.remaining) {
                Ship ship = this.shipById(id);
                if (ship != null && ship.isAlive()) {
                    any = true;
                }
            }
            return any;
        }

        this.clearFormationTargets(owner, shipIds);
        boolean any = false;
        for (Ship ship : this.ships) {
            if (!ship.getOwnerId().equals(owner) || !ship.isAlive()) {
                continue;
            }
            if (shipIds != null && !shipIds.isEmpty() && !shipIds.contains(ship.getId())) {
                continue;
            }
            if (ship.isGrounded(this.ticks)) {
                continue;
            }
            ship.order(heading, speed);
            any = true;
        }
        return any;
    }

    public double minMaxSpeedOf(UUID owner, List<Integer> shipIds) {
        double min = Double.MAX_VALUE;
        for (Ship ship : this.ships) {
            if (!ship.getOwnerId().equals(owner)) {
                continue;
            }
            if (shipIds != null && !shipIds.isEmpty() && !shipIds.contains(ship.getId())) {
                continue;
            }
            min = Math.min(min, ship.getStats().getMaxSpeed());
        }
        return min == Double.MAX_VALUE ? 0.0D : min;
    }

    public static double detectionRange(ShipStats observer, boolean night) {
        if (observer == null) {
            return 0.0D;
        }
        double visual = night
                ? observer.getEffectiveNightVisualRange()
                : observer.getEffectiveDayVisualRange();
        return Math.max(observer.getEffectiveRadarRange(), visual);
    }

    public boolean isNight() {
        return this.map != null && this.map.isNightBattle();
    }

    /** 0 = 未发现，1 = 仅雷达，2 = 目视确认。 */
    public int detectLevel(UUID viewer, Ship target) {
        return DetectionService.level(viewer, target, this.ships, this.planes, this.map, isNight());
    }

    public boolean isSpottedBy(UUID viewer, Ship target) {
        return DetectionService.spotted(viewer, target, this.ships, this.map, isNight());
    }

    public List<ShipSnapshot> snapshotsFor(UUID viewer) {
        List<ShipSnapshot> out = new ArrayList<>();
        for (Ship ship : this.ships) {
            boolean mine = ship.getOwnerId().equals(viewer);
            if (!ship.isAlive()) {
                continue;
            }
            int vis = mine ? 4 : detectLevel(viewer, ship);
            if (!mine && vis == 0) {
                continue;
            }
            java.util.Map<Integer, Long> sent = this.lastSent.computeIfAbsent(viewer,
                    k -> new java.util.HashMap<>());
            long interval = vis >= 4 ? 2L : vis == 3 ? 40L : vis == 2 ? 100L : 1L;
            long last = sent.getOrDefault(ship.getId(), -999L);
            if (!mine && this.ticks - last < interval) {
                continue;
            }
            sent.put(ship.getId(), this.ticks);
            // 敌方阵位属于战术情报，只同步给本方
            boolean showTarget = mine && ship.hasFormationTarget();
            String snapModel = vis >= 4 ? ship.getModelId() : "";
            double snapHp = vis >= 4 ? ship.getHp() : 0.0D;
            double snapMaxHp = vis >= 4 ? ship.getMaxHp() : 0.0D;
            double snapBuoyancy = vis >= 4 ? ship.getBuoyancy() : 0.0D;
            double snapFlood = vis >= 4 ? ship.getFloodRate() : 0.0D;
            ShipSnapshot snap = new ShipSnapshot(ship.getId(), snapModel, mine,
                    ship.getPosX(), ship.getPosY(), ship.getHeading(), ship.getSpeed(),
                    ship.isGrounded(this.ticks), ship.getHullLength(),
                    showTarget, showTarget ? ship.getFormationTargetX() : 0.0D,
                    showTarget ? ship.getFormationTargetY() : 0.0D,
                    snapHp, snapMaxHp,
                    vis >= 4 ? ship.getMainGunCooldown() : 0,
                    vis >= 4 ? ship.getMainGunAmmo() : 0,
                    vis >= 4 ? ship.getTorpedoAmmo() : 0,
                    ship.isAi(), vis, snapBuoyancy, snapFlood);
            snap.setFireCount(vis >= 4 ? ship.getFireCount() : 0);
            snap.setTorpedoWeaponId(vis >= 4 ? ship.getTorpedoWeaponId() : "");
            out.add(snap);
        }
        return out;
    }
}
