package com.tacticalwargame.ship;

import com.tacticalwargame.core.combat.WeaponProfile;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 一艘战舰的运行时状态（服务端权威）。坐标单位：米，航向单位：度（0 = 正北 / -Y，90 = 正东 / +X）。
 */
public class Ship {

    /** 主炮单舰备弹。 */
    public static final int MAIN_GUN_AMMO = 120;
    /** 主炮冷却（tick）。 */
    public static final int MAIN_GUN_COOLDOWN_TICKS = 120;
    /** 鱼雷冷却（tick）。 */
    public static final int TORPEDO_COOLDOWN_TICKS = 600;

    private final int id;
    private final UUID ownerId;
    private final String modelId;
    private final String classId;
    private final String displayName;
    private final ShipStats stats;
    private double deckArmor;
    private double deckIncline = 0.0D;
    private double beltArmor;
    private java.util.List<double[]> deckLayers = new java.util.ArrayList<>();
    private java.util.List<double[]> beltZones = new java.util.ArrayList<>();
    private java.util.List<double[]> magazineArmorZones = new java.util.ArrayList<>();
    private double beltIncline = 0.0D;
    private java.util.List<Double> turretPositions = new java.util.ArrayList<>();
    private double ctPosition = 0.0D;
    private double turretArmor = 0.0D;
    private double ctArmor = 0.0D;
    private double armorFactor = 1.0D;
    private String armorType = "";
    private double armorObliquityBonus = 0.0D;
    private java.util.List<String[]> internalModules = new java.util.ArrayList<>();
    private double[][] hullPolygon = new double[0][];
    private java.util.List<ShipModelDef.Superstructure> superstructures = new java.util.ArrayList<>();
    private java.util.List<double[]> moduleHp = new java.util.ArrayList<>();
    private java.util.List<double[]> turretHp = new java.util.ArrayList<>();
    private double citadelStart = 0.0D;
    private double citadelEnd = 0.0D;
    private final double hullLength;
    private double beamWidth = 0.0D;
    private double draft = 4.0D;
    private java.util.List<double[]> torpedoMounts = new java.util.ArrayList<>();
    private double[] torpedoAngles = new double[0];
    private double deckHeight = 4.0D;
    private double turretHeight = 2.5D;
    private double ctHeight = 3.0D;
    private double waterlineBeltTop = 1.0D;
    private double upperBeltArmor = 0.0D;
    private double upperBeltStart = 0.0D;
    private double upperBeltEnd = 0.0D;
    private double upperBeltIncline = 0.0D;
    private double floodResistance = 1.0D;
    private double torpedoBulge = 0.0D;
    private double torpedoBulgeCap = 0.0D;
    private double torpedoBulgeHpMax = 0.0D;
    private double torpedoBulgeHp = 0.0D;
    private double torpedoBulgeTons = 0.0D;
    private final double hitRadius;
    /** 主炮一次齐射的炮弹数（驱逐 2 / 巡洋 3 / 战列 4）。 */
    private final int salvoCount;

    private double posX;
    private double posY;
    private double heading;
    private double speed;

    private double targetHeading;
    private double targetSpeed;

    private boolean alive = true;
    /** 靶船：不移动、不转向，只保留碰撞与受击。 */
    private boolean dummy;
    private long groundedUntilTick = -1L;

    // 阵型目标（null 表示没有阵型任务）
    private Double formationTargetX;
    private Double formationTargetY;
    private double formationTargetHeading;
    private FormationType formationType;
    /** 编队整体航向：编队期间所有船都朝它走，避免各自盯着目标点乱转。 */
    private double formationHeading;
    /** 编队速度上限（木桶效应：取全队最慢）。 */
    private double formationFleetSpeed;
    private long formationOrderId;

    // 战斗状态
    /** 成员条（原 HP 语义改为成员数量）。 */
    private double maxHp;
    private double hp;
    /** 浮力条 0~100。 */
    /** 浮力（单位：吨，等于剩余储备浮力）。 */
    private double buoyancy = 0.0D;
    private double reserveBuoyancy = 100.0D;
    private String resistanceLevel = "普通";
    /** 当前漏水速度（% 每秒）。 */
    private double floodRate = 0.0D;
    /** 破口列表：{面积 m², 深度 m, 隔舱剩余容量 t, 漏水系数, 开始 tick}。 */
    private final java.util.List<double[]> leaks = new java.util.ArrayList<>();
    /** 开始漏水的时间（tick），-1 表示没有漏水。 */
    private long leakStartTicks = -1L;
    /** 损管力度（% 每秒），后续可配置。 */
    private double dcPower = 2.0D;
    private int mainGunAmmo = MAIN_GUN_AMMO;
    private int torpedoAmmo;
    private int mainGunCooldown;
    private int torpedoCooldown;

    /** 出厂武器（来自 LoadoutResolver，数据源是 weapons.json）。 */
    private final List<WeaponProfile> weapons = new ArrayList<>();
    /** 每件武器的余弹与冷却（key = weaponId）。 */
    private final Map<String, Integer> ammoMap = new LinkedHashMap<>();
    private final Map<String, Integer> ammoInitialMap = new LinkedHashMap<>();
    private final Map<String, Integer> cooldownMap = new LinkedHashMap<>();
    private final java.util.Random shipRandom = new java.util.Random();
    /** 起火：{是否靠近弹药库, 开始 tick, 剩余 tick, 总时长 tick}。 */
    private final java.util.List<double[]> fires = new java.util.ArrayList<>();

    /** 本 tick 是否刚抵达阵位（由 ShipPhysics 置位，BattleInstance 消费后清除）。 */
    private transient boolean arrivedThisTick;

    public Ship(int id, UUID ownerId, String modelId, String classId, String displayName,
                ShipStats stats, double hullLength, double hitRadius, int salvoCount,
                List<WeaponProfile> weapons,
                double posX, double posY, double heading) {
        this.id = id;
        this.ownerId = ownerId;
        this.modelId = modelId;
        this.classId = classId;
        this.displayName = displayName;
        this.stats = stats;
        this.hullLength = hullLength;
        this.hitRadius = hitRadius;
        this.salvoCount = Math.max(1, salvoCount);
        this.posX = posX;
        this.posY = posY;
        this.heading = heading;
        this.targetHeading = heading;
        this.speed = 0.0D;
        this.targetSpeed = 0.0D;
        this.maxHp = 500.0D + stats.getArmor() * 8.0D;
        this.hp = this.maxHp;
        this.torpedoAmmo = (int) Math.max(0.0D, stats.getTorpedoCount());
        if (weapons != null) {
            for (WeaponProfile weapon : weapons) {
                if (weapon == null) {
                    continue;
                }
                this.weapons.add(weapon);
                this.ammoMap.merge(weapon.id(), weapon.ammo(), Integer::sum);
                this.cooldownMap.put(weapon.id(), 0);
            }
        }
        this.ammoInitialMap.putAll(this.ammoMap);
    }

    /** 兼容旧构造（没有武器列表）：武器为空时开火走 LoadoutResolver 兜底。 */
    public Ship(int id, UUID ownerId, String modelId, String classId, String displayName,
                ShipStats stats, double hullLength, double hitRadius, int salvoCount,
                double posX, double posY, double heading) {
        this(id, ownerId, modelId, classId, displayName, stats, hullLength, hitRadius,
                salvoCount, List.of(), posX, posY, heading);
    }

    // ---------------------------------------------------------------- 基础

    public int getId() {
        return this.id;
    }

    public UUID getOwnerId() {
        return this.ownerId;
    }

    public String getModelId() {
        return this.modelId;
    }

    public String getClassId() {
        return this.classId;
    }

    public String getDisplayName() {
        return this.displayName;
    }

    public ShipStats getStats() {
        return this.stats;
    }

    public void setBeltZones(java.util.List<double[]> zones) {
        this.beltZones = zones == null ? new java.util.ArrayList<>() : zones;
    }

    /** 每段：{from, to, armor, incline}。 */
    public java.util.List<double[]> getBeltZones() {
        return this.beltZones;
    }

    public void setMagazineArmorZones(java.util.List<double[]> zones) {
        this.magazineArmorZones = zones == null ? new java.util.ArrayList<>() : zones;
    }

    /** 弹药库装甲区，每段：{from, to, armor, incline}。 */
    public java.util.List<double[]> getMagazineArmorZones() {
        return this.magazineArmorZones;
    }

    public void setInternalModules(java.util.List<String[]> modules) {
        this.internalModules = modules == null ? new java.util.ArrayList<>() : modules;
        this.moduleHp = new java.util.ArrayList<>();
        for (int i = 0; i < this.internalModules.size(); i++) {
            this.moduleHp.add(new double[]{100.0D, -9999.0D});
        }
    }

    public void setHullPolygon(double[][] points) {
        this.hullPolygon = points == null ? new double[0][] : points;
    }

    public double[][] getHullPolygon() {
        return this.hullPolygon;
    }

    public void setSuperstructures(java.util.List<ShipModelDef.Superstructure> list) {
        this.superstructures = list == null ? new java.util.ArrayList<>() : list;
    }

    public java.util.List<ShipModelDef.Superstructure> getSuperstructures() {
        return this.superstructures;
    }
    /** 每项：{type, from, to, heightFrom, heightTo, lateralFrom, lateralTo}（旧数据可只有前三项）。 */
    public java.util.List<String[]> getInternalModules() {
        return this.internalModules;
    }

    public int internalModuleIndexAt(double along) {
        for (int i = 0; i < this.internalModules.size(); i++) {
            String[] m = this.internalModules.get(i);
            double from = Double.parseDouble(m[1]);
            double to = Double.parseDouble(m[2]);
            if (along >= from && along <= to) {
                return i;
            }
        }
        return -1;
    }

    /** 沿舰长 + 高度同时匹配内构模块。 */
    public int internalModuleIndexAt(double along, double height) {
        return internalModuleIndexAt(along, height, 0.0D);
    }

    /** 沿舰长 + 高度 + 横向（相对半宽 -1~1）同时匹配内构模块。 */
    public int internalModuleIndexAt(double along, double height, double lateralFraction) {
        for (int i = 0; i < this.internalModules.size(); i++) {
            String[] m = this.internalModules.get(i);
            double from = Double.parseDouble(m[1]);
            double to = Double.parseDouble(m[2]);
            double heightFrom = m.length >= 5 ? Double.parseDouble(m[3]) : -1000.0D;
            double heightTo = m.length >= 5 ? Double.parseDouble(m[4]) : 1000.0D;
            double lateralFrom = m.length >= 7 ? Double.parseDouble(m[5]) : -1.0D;
            double lateralTo = m.length >= 7 ? Double.parseDouble(m[6]) : 1.0D;
            if (along >= from && along <= to && height >= heightFrom && height <= heightTo
                    && lateralFraction >= lateralFrom && lateralFraction <= lateralTo) {
                return i;
            }
        }
        return -1;
    }

    /** 对内构造成伤害，返回是否触发殉爆。 */
    public boolean damageInternalModule(int index, double dmg, long ticks) {
        if (index < 0 || index >= this.moduleHp.size()) {
            return false;
        }
        double[] state = this.moduleHp.get(index);
        double before = state[0];
        state[0] = Math.max(0.0D, state[0] - Math.max(0.0D, dmg));
        state[1] = ticks;
        if (before > 0.0D && state[0] <= 0.0D && "magazine".equals(this.internalModules.get(index)[0])) {
            double chance = this.magazineDetonationChance();
            if (this.shipRandom.nextDouble() < chance) {
                this.sink();
                return true;
            }
        }
        return false;
    }

    /** 弹药库殉爆概率：剩弹 >50% → 100%；40% → 25%；40% 以下按平方平滑降到 0。 */
    public double magazineDetonationChance() {
        double r = this.getAmmoLoadFraction();
        if (r > 0.5D) {
            return 1.0D;
        }
        if (r >= 0.4D) {
            return 0.25D + (r - 0.4D) / 0.1D * 0.75D;
        }
        return 0.25D * (r / 0.4D) * (r / 0.4D);
    }

    public double getAmmoLoadFraction() {
        int current = 0, initial = 0;
        for (Integer v : this.ammoMap.values()) {
            current += v == null ? 0 : v;
        }
        for (Integer v : this.ammoInitialMap.values()) {
            initial += v == null ? 0 : v;
        }
        return initial <= 0 ? 1.0D : Math.max(0.0D, Math.min(1.0D, (double) current / initial));
    }

    /** 开局配兵选择的带弹量：按满载比例缩放该舰初始备弹与当前备弹。 */
    public void applyAmmoLoad(double fraction) {
        double f = Math.max(0.1D, Math.min(1.0D, fraction));
        for (Map.Entry<String, Integer> e : this.ammoInitialMap.entrySet()) {
            int full = e.getValue() == null ? 0 : e.getValue();
            if (full <= 0) {
                continue;
            }
            int loaded = Math.max(1, (int) Math.round(full * f));
            e.setValue(loaded);
            this.ammoMap.put(e.getKey(), loaded);
        }
    }

    public void forceMagazineExplosion(int index, long ticks) {
        if (index < 0 || index >= this.moduleHp.size()) {
            return;
        }
        this.moduleHp.get(index)[0] = 0.0D;
        this.moduleHp.get(index)[1] = ticks;
        this.sink();
    }

    public void setDcPower(double dcPower) {
        if (dcPower > 0.0D) {
            this.dcPower = dcPower;
        }
    }

    public double getDcPower() {
        return this.dcPower;
    }

    /** 命中点是否在弹药库附近（用于判断起火点）。 */
    public boolean magazineNear(double along, double tolerance) {
        for (String[] m : this.internalModules) {
            if (!"magazine".equals(m[0])) {
                continue;
            }
            double from = Double.parseDouble(m[1]);
            double to = Double.parseDouble(m[2]);
            if (along >= from - tolerance && along <= to + tolerance) {
                return true;
            }
        }
        return false;
    }

    public void addFire(boolean nearMagazine, long ticks, double seconds) {
        if (!this.alive) {
            return;
        }
        double total = Math.max(1.0D, seconds) * 20.0D;
        this.fires.add(new double[]{nearMagazine ? 1.0D : 0.0D, ticks, total, total});
    }

    public int getFireCount() {
        return this.fires.size();
    }

    /** 每 tick 更新起火；返回 0=无事件，1=有火被扑灭，2=烧到弹药库殉爆。 */
    public int tickFires(long ticks, double dt) {
        if (!this.alive || this.fires.isEmpty()) {
            return 0;
        }
        int event = 0;
        double crewFrac = this.maxHp <= 0.0D ? 0.0D : this.hp / this.maxHp;
        double eff = crewFrac < 0.3D ? 0.0D : (crewFrac < 0.5D ? 0.4D : (crewFrac < 0.7D ? 0.7D : 1.0D));
        for (int i = this.fires.size() - 1; i >= 0; i--) {
            double[] f = this.fires.get(i);
            f[2] -= dt * 20.0D;
            this.damage(this.maxHp * 0.0005D * dt);
            boolean extinguished = eff > 0.0D && ticks - (long) f[1] >= 160L
                    && this.shipRandom.nextDouble() < this.dcPower * eff * dt * 0.015D;
            if (extinguished) {
                this.fires.remove(i);
                if (event == 0) {
                    event = 1;
                }
                continue;
            }
            if (f[2] <= 0.0D) {
                this.fires.remove(i);
                if (f[0] > 0.5D && this.alive) {
                    this.sink();
                    event = 2;
                    break;
                }
            }
        }
        return event;
    }

    public double getModuleHp(int index) {
        return index >= 0 && index < this.moduleHp.size() ? this.moduleHp.get(index)[0] : 0.0D;
    }

    public void damageTurret(int index, double dmg, long ticks) {
        if (index < 0 || index >= this.turretHp.size()) {
            return;
        }
        double[] state = this.turretHp.get(index);
        state[0] = Math.max(0.0D, state[0] - Math.max(0.0D, dmg));
        state[1] = ticks;
    }

    public double getTurretHp(int index) {
        return index >= 0 && index < this.turretHp.size() ? this.turretHp.get(index)[0] : 0.0D;
    }

    /** 动力舱血量决定的最高速度比例：0 血 = 20%，满血 = 100%。 */
    public double getEngineSpeedFactor() {
        double sum = 0.0D;
        int count = 0;
        for (int i = 0; i < this.internalModules.size(); i++) {
            String type = this.internalModules.get(i)[0];
            if ("engine".equals(type) || "boiler".equals(type)) {
                sum += this.moduleHp.get(i)[0];
                count++;
            }
        }
        if (count == 0) {
            return 1.0D;
        }
        double frac = (sum / count) / 100.0D;
        return 0.2D + 0.8D * Math.max(0.0D, Math.min(1.0D, frac));
    }

    public int getTurretCount() {
        return this.turretHp.size();
    }

    /** 完好炮塔比例，用于显示/兼容；主炮齐射现在按单座炮塔逐座过滤。 */
    public double getTurretCombatFactor() {
        if (this.turretPositions.isEmpty()) {
            return 1.0D;
        }
        int intact = 0;
        for (double[] state : this.turretHp) {
            if (state[0] > 0.0D) {
                intact++;
            }
        }
        return (double) intact / (double) this.turretPositions.size();
    }

    /** 命中位置是否在内构模块内，返回类型；没有返回 null。 */
    public String internalModuleAt(double along) {
        for (String[] m : this.internalModules) {
            double from = Double.parseDouble(m[1]);
            double to = Double.parseDouble(m[2]);
            if (along >= from && along <= to) {
                return m[0];
            }
        }
        return null;
    }

    public void setArmorFactor(double factor) {
        this.armorFactor = Math.max(0.5D, factor);
    }

    public double getArmorFactor() {
        return this.armorFactor;
    }

    public void setArmorType(String armorType) {
        this.armorType = armorType == null ? "" : armorType;
    }

    public String getArmorType() {
        return this.armorType;
    }

    public void setArmorObliquityBonus(double bonus) {
        this.armorObliquityBonus = Math.max(0.0D, bonus);
    }

    public double getArmorObliquityBonus() {
        return this.armorObliquityBonus;
    }

    /** 大倾角时表面硬化/均质装甲的细修正系数：30° 以下无修正，之后线性到 85° 的 +obliquityBonus。 */
    public double obliquityArmorFactor(double incidenceDeg) {
        double t = Math.max(0.0D, Math.min(1.0D, (incidenceDeg - 30.0D) / 55.0D));
        return 1.0D + this.armorObliquityBonus * t;
    }

    public void setModules(java.util.List<Double> turrets, double ctPos, double turretArmor, double ctArmor) {
        this.turretPositions = turrets == null ? new java.util.ArrayList<>() : turrets;
        this.turretHp = new java.util.ArrayList<>();
        for (int i = 0; i < this.turretPositions.size(); i++) {
            this.turretHp.add(new double[]{100.0D, -9999.0D});
        }
        this.ctPosition = ctPos;
        this.turretArmor = turretArmor;
        this.ctArmor = ctArmor;
    }

    public java.util.List<Double> getTurretPositions() {
        return this.turretPositions;
    }

    public double getCtPosition() {
        return this.ctPosition;
    }

    public double getTurretArmor() {
        return this.turretArmor;
    }

    public double getCtArmor() {
        return this.ctArmor;
    }

    public void setBeltIncline(double incline) {
        this.beltIncline = Math.max(0.0D, incline);
    }

    public double getBeltIncline() {
        return this.beltIncline;
    }

    public void setCitadel(double start, double end) {
        this.citadelStart = start;
        this.citadelEnd = end;
    }

    /** 落点沿舰体的位置：0 = 舰艏，1 = 舰艉。 */
    public double alongFraction(double impactX, double impactY) {
        double rad = Math.toRadians(this.heading);
        double fx = Math.sin(rad);
        double fy = -Math.cos(rad);
        double proj = (impactX - this.posX) * fx + (impactY - this.posY) * fy;
        double len = Math.max(1.0D, this.hullLength);
        return Math.max(0.0D, Math.min(1.0D, 0.5D - proj / len));
    }

    public double getCitadelStart() {
        return this.citadelStart;
    }

    public double getCitadelEnd() {
        return this.citadelEnd;
    }

    public void setDeckLayers(java.util.List<double[]> layers) {
        this.deckLayers = layers == null ? new java.util.ArrayList<>() : layers;
    }

    /** 每层：{厚度mm, 高度m}，按高度从高到低。 */
    public java.util.List<double[]> getDeckLayers() {
        return this.deckLayers;
    }

    public void setBeltArmor(double beltArmor) {
        this.beltArmor = Math.max(0.0D, beltArmor);
    }

    /** 舷侧装甲 mm；未配置时按游戏装甲值 ×2 估算。 */
    public double getBeltArmor() {
        if (this.beltArmor > 0.0D) {
            return this.beltArmor;
        }
        return Math.max(10.0D, this.stats.getArmor() * 2.0D);
    }

    public void setDeckArmor(double deckArmor) {
        this.deckArmor = Math.max(0.0D, deckArmor);
    }

    public void setDeckIncline(double deckIncline) {
        this.deckIncline = deckIncline;
    }

    public double getDeckIncline() {
        return this.deckIncline;
    }

    /** 甲板装甲 mm；未配置时按舷侧的 35% 估算。 */
    public double getDeckArmor() {
        if (this.deckArmor > 0.0D) {
            return this.deckArmor;
        }
        return Math.max(10.0D, this.stats.getArmor() * 0.35D);
    }

    public double getHullLength() {
        return this.hullLength;
    }

    /** 舰宽（米）：暂时按舰长的 1/8 计算。 */
    public void setFloodResistance(double value) {
        this.floodResistance = Math.max(0.1D, value);
    }

    public double getFloodResistance() {
        return this.floodResistance;
    }

    public void setTorpedoBulge(double value) {
        this.torpedoBulge = Math.max(0.0D, value);
    }

    public double getTorpedoBulge() {
        return this.torpedoBulge;
    }

    public void setTorpedoBulgeDefense(double capKg, double hp, double tons) {
        this.torpedoBulgeCap = Math.max(0.0D, capKg);
        this.torpedoBulgeHpMax = Math.max(0.0D, hp);
        this.torpedoBulgeHp = Math.max(0.0D, hp);
        this.torpedoBulgeTons = Math.max(0.0D, tons);
    }

    public double getTorpedoBulgeHp() {
        return this.torpedoBulgeHp;
    }

    public double getTorpedoBulgeHpMax() {
        return this.torpedoBulgeHpMax;
    }

    public double getTorpedoBulgeCap() {
        return this.torpedoBulgeCap;
    }

    /**
     * 鱼雷命中防雷鼓包。
     * 返回 {当量削减比例(0~1), 耐久损失, 不可修复浮力损失(吨)}；无鼓包返回 null。
     */
    public double[] hitTorpedoBulge(double warheadKg) {
        if (this.torpedoBulgeCap <= 0.0D || this.torpedoBulgeHp <= 0.0D) {
            return null;
        }
        double hpFrac = this.torpedoBulgeHpMax <= 0.0D ? 0.0D
                : this.torpedoBulgeHp / this.torpedoBulgeHpMax;
        double effCap = this.torpedoBulgeCap * Math.max(0.15D, hpFrac);
        double ratio = warheadKg / Math.max(1.0D, effCap);
        double reduction;
        if (ratio <= 1.0D) {
            reduction = 0.95D;
        } else if (ratio <= 1.5D) {
            reduction = 0.7D;
        } else if (ratio <= 2.0D) {
            reduction = 0.5D;
        } else if (ratio <= 2.3D) {
            reduction = 0.3D;
        } else {
            reduction = 0.0D;
        }
        double hpLoss = Math.min(this.torpedoBulgeHp,
                (warheadKg / Math.max(1.0D, this.torpedoBulgeCap)) * 40.0D);
        this.torpedoBulgeHp -= hpLoss;
        double buoyLoss = this.torpedoBulgeTons * (hpLoss / Math.max(1.0D, this.torpedoBulgeHpMax));
        this.buoyancy = Math.max(0.0D, this.buoyancy - buoyLoss);
        this.reserveBuoyancy = Math.max(1.0D, this.reserveBuoyancy - buoyLoss);
        return new double[]{reduction, hpLoss, buoyLoss};
    }

    public void setCtHeight(double height) {
        this.ctHeight = height;
    }

    public double getCtHeight() {
        return this.ctHeight;
    }

    public void setWaterlineBeltTop(double top) {
        this.waterlineBeltTop = top;
    }

    public double getWaterlineBeltTop() {
        return this.waterlineBeltTop;
    }

    public void setUpperBelt(double armor, double start, double end, double incline) {
        this.upperBeltArmor = armor;
        this.upperBeltStart = start;
        this.upperBeltEnd = end;
        this.upperBeltIncline = incline;
    }

    public double getUpperBeltArmor() {
        return this.upperBeltArmor;
    }

    public double getUpperBeltStart() {
        return this.upperBeltStart;
    }

    public double getUpperBeltEnd() {
        return this.upperBeltEnd;
    }

    public double getUpperBeltIncline() {
        return this.upperBeltIncline;
    }

    public void setTurretHeight(double height) {
        this.turretHeight = height;
    }

    public double getTurretHeight() {
        return this.turretHeight;
    }

    public void setTorpedoMounts(java.util.List<double[]> mounts) {
        this.torpedoMounts = mounts == null ? new java.util.ArrayList<>() : mounts;
        this.torpedoAngles = new double[this.torpedoMounts.size()];
        for (int i = 0; i < this.torpedoAngles.length; i++) {
            this.torpedoAngles[i] = (((this.id * 37L + i * 53L) % 101L) / 100.0D - 0.5D) * 1.0D;
        }
    }

    public double getTorpedoAngle(int mountIndex) {
        return mountIndex >= 0 && mountIndex < this.torpedoAngles.length
                ? this.torpedoAngles[mountIndex] : 0.0D;
    }

    public void setTorpedoAngle(int mountIndex, double angleDeg) {
        if (mountIndex >= 0 && mountIndex < this.torpedoAngles.length) {
            this.torpedoAngles[mountIndex] = angleDeg;
        }
    }

    /** 每项：{x 比例, y 半宽比例, 管数, arcFrom, arcTo}。 */
    public java.util.List<double[]> getTorpedoMounts() {
        return this.torpedoMounts;
    }

    public void setDraft(double draft) {
        this.draft = Math.max(0.5D, draft);
    }

    public double getDraft() {
        return this.draft;
    }

    public void setDeckHeight(double height) {
        this.deckHeight = height;
    }

    public double getDeckHeight() {
        return this.deckHeight;
    }

    public void setBeamWidth(double beam) {
        this.beamWidth = beam;
    }

    public boolean hasBeamWidth() {
        return this.beamWidth > 0.0D;
    }

    public double getBeamWidth() {
        return this.beamWidth > 0.0D ? this.beamWidth : this.hullLength / 8.0D;
    }

    /** 命中判定用的碰撞半径（驱逐舰 50m、战列舰 130m 一档）。 */
    public double getHitRadius() {
        return this.hitRadius;
    }

    public int getSalvoCount() {
        return this.salvoCount;
    }

    public double getPosX() {
        return this.posX;
    }

    public double getPosY() {
        return this.posY;
    }

    public void setPosition(double posX, double posY) {
        this.posX = posX;
        this.posY = posY;
    }

    public double getHeading() {
        return this.heading;
    }

    public void setHeading(double heading) {
        this.heading = heading;
    }

    public double getSpeed() {
        return this.speed;
    }

    public void setSpeed(double speed) {
        this.speed = speed;
    }

    public double getTargetHeading() {
        return this.targetHeading;
    }

    public double getTargetSpeed() {
        return this.targetSpeed;
    }

    public void order(double heading, double speed) {
        this.targetHeading = normalizeAngle(heading);
        this.targetSpeed = Math.max(0.0D, Math.min(speed, this.stats.getMaxSpeed()));
    }

    public boolean isAlive() {
        return this.alive;
    }

    public boolean isDummy() {
        return this.dummy;
    }

    public void setDummy(boolean dummy) {
        this.dummy = dummy;
    }

    private boolean ai;
    private String aiRole = "";

    public boolean isAi() { return this.ai; }
    public void setAi(boolean ai) { this.ai = ai; }
    public String getAiRole() { return this.aiRole; }
    public void setAiRole(String role) { this.aiRole = role == null ? "" : role; }

    public void setAlive(boolean alive) {
        this.alive = alive;
    }

    // ---------------------------------------------------------------- 武器

    public List<WeaponProfile> getWeapons() {
        return this.weapons;
    }

    public WeaponProfile findWeapon(String weaponId) {
        for (WeaponProfile weapon : this.weapons) {
            if (weapon.id().equals(weaponId)) {
                return weapon;
            }
        }
        return null;
    }

    public WeaponProfile findFirstWeapon(boolean torpedo) {
        for (WeaponProfile weapon : this.weapons) {
            if (weapon.isTorpedo() == torpedo) {
                return weapon;
            }
        }
        return null;
    }

    public String getTorpedoWeaponId() {
        for (WeaponProfile weapon : this.weapons) {
            if (weapon.isTorpedo()) {
                return weapon.id();
            }
        }
        return "";
    }

    public int ammoOf(String weaponId) {
        return this.ammoMap.getOrDefault(weaponId, 0);
    }

    public int cooldownOf(String weaponId) {
        return this.cooldownMap.getOrDefault(weaponId, 0);
    }

    public boolean canFire(String weaponId) {
        WeaponProfile weapon = findWeapon(weaponId);
        if (weapon == null) {
            return false;
        }
        return ammoOf(weaponId) > 0 && cooldownOf(weaponId) <= 0;
    }

    public void consumeWeapon(String weaponId) {
        consumeWeapon(weaponId, 1);
    }

    /** 每次齐射扣除实际发射数（按单门备弹计算总量）。 */
    public void consumeWeapon(String weaponId, int rounds) {
        WeaponProfile weapon = findWeapon(weaponId);
        if (weapon == null) {
            return;
        }
        this.ammoMap.put(weaponId, Math.max(0, ammoOf(weaponId) - Math.max(1, rounds)));
        this.cooldownMap.put(weaponId, Math.max(1, weapon.reloadTicks()));
    }

    // ---------------------------------------------------------------- 生命 / 弹药

    public double getMaxHp() {
        return this.maxHp;
    }

    public double getHp() {
        return this.hp;
    }

    public void damage(double amount) {
        this.hp = Math.max(0.0D, this.hp - Math.max(0.0D, amount));
        if (this.hp <= this.maxHp * 0.2D) {
            this.sink();
        }
    }

    private void sink() {
        this.alive = false;
        this.speed = 0.0D;
        this.targetSpeed = 0.0D;
    }

    public void setMaxCrew(double crew) {
        if (crew > 0.0D) {
            this.maxHp = crew;
            this.hp = crew;
        }
    }

    public double getBuoyancy() {
        return this.reserveBuoyancy <= 0.0D ? 0.0D
                : Math.max(0.0D, Math.min(100.0D, this.buoyancy / this.reserveBuoyancy * 100.0D));
    }

    public double getBuoyancyTons() {
        return this.buoyancy;
    }

    public void setReserveBuoyancy(double tons) {
        if (tons > 0.0D) {
            this.reserveBuoyancy = tons;
            if (this.buoyancy <= 0.0D) {
                this.buoyancy = tons;
            }
        }
    }

    public void setResistanceLevel(String level) {
        this.resistanceLevel = level == null ? "普通" : level;
    }

    public String getResistanceLevel() {
        return this.resistanceLevel;
    }

    /** 抗沉性衰减系数：漏到后面进水越来越慢。 */
    private double resistanceDecay() {
        double k;
        switch (this.resistanceLevel) {
            case "特高": k = 0.8D; break;
            case "很高": k = 0.6D; break;
            case "高": k = 0.4D; break;
            case "较高": k = 0.2D; break;
            default: k = 0.0D; break;
        }
        return k;
    }

    public double getFloodRate() {
        return this.floodRate;
    }

    public void addFlood(double ratePerSec, long ticks) {
        if (ratePerSec <= 0.0D) {
            return;
        }
        this.floodRate = Math.min(30.0D, this.floodRate + ratePerSec / this.floodResistance);
        if (this.leakStartTicks < 0L) {
            this.leakStartTicks = ticks;
        }
    }

    /** 按舰型与抗沉性等级给单次破口的隔舱容量（吨）。 */
    public double breachCapacity() {
        double base;
        String cls = this.classId == null ? "" : this.classId;
        switch (cls) {
            case "destroyer": base = 200.0D; break;
            case "light_cruiser": base = 500.0D; break;
            case "torpedo_cruiser": base = 500.0D; break;
            case "heavy_cruiser": base = 800.0D; break;
            case "fast_battleship": base = 1200.0D; break;
            case "battleship": base = 1400.0D; break;
            case "carrier": base = 1500.0D; break;
            case "transport": base = 600.0D; break;
            default: base = 400.0D; break;
        }
        double mult;
        switch (this.resistanceLevel) {
            case "特高": mult = 1.8D; break;
            case "很高": mult = 1.6D; break;
            case "高": mult = 1.4D; break;
            case "较高": mult = 1.2D; break;
            default: mult = 1.0D; break;
        }
        return Math.min(base * mult, Math.max(50.0D, this.reserveBuoyancy * 0.5D));
    }

    /** 添加一个破口（托里拆利流量 + 隔舱容量）。 */
    public void addBreach(double areaM2, double depthM, double capacityTons, long ticks) {
        if (areaM2 <= 0.0D || depthM <= 0.0D || capacityTons <= 0.0D) {
            return;
        }
        this.leaks.add(new double[]{areaM2, depthM, capacityTons, 1.0D, (double) ticks});
    }

    public int getLeakCount() {
        return this.leaks.size();
    }

    /** 每 tick 更新漏水/损管/浮力。 */
    public void tickFlooding(long ticks, double dt) {
        if (!this.alive) {
            return;
        }
        if (!this.leaks.isEmpty()) {
            double crewFrac = this.maxHp <= 0.0D ? 0.0D : this.hp / this.maxHp;
            double efficiency;
            if (crewFrac < 0.3D) {
                efficiency = 0.0D;
            } else if (crewFrac < 0.5D) {
                efficiency = 0.4D;
            } else if (crewFrac < 0.7D) {
                efficiency = 0.7D;
            } else {
                efficiency = 1.0D;
            }
            double totalFlow = 0.0D;
            for (int i = 0; i < this.leaks.size(); i++) {
                double[] leak = this.leaks.get(i);
                if (efficiency > 0.0D && ticks - (long) leak[4] >= 160L) {
                    leak[3] = Math.max(0.0D, leak[3] - this.dcPower * 0.01D * efficiency * dt);
                }
                double flow = 0.62D * leak[0]
                        * Math.sqrt(2.0D * 9.80665D * leak[1]) * 1.025D * leak[3];
                if (flow <= 0.0D || leak[2] <= 0.0D) {
                    this.leaks.remove(i);
                    i--;
                    continue;
                }
                double flooded = Math.min(leak[2], flow * dt);
                leak[2] -= flooded;
                this.buoyancy = Math.max(0.0D, this.buoyancy - flooded);
                totalFlow += flow;
                if (leak[2] <= 0.0D) {
                    this.leaks.remove(i);
                    i--;
                }
            }
            this.floodRate = this.reserveBuoyancy <= 0.0D ? 0.0D
                    : totalFlow / this.reserveBuoyancy * 100.0D;
            if (this.leaks.isEmpty()) {
                this.floodRate = 0.0D;
                this.leakStartTicks = -1L;
            }
        }
        // 损管修复模块：受伤 8 秒后按效率恢复
        double crewFrac2 = this.maxHp <= 0.0D ? 0.0D : this.hp / this.maxHp;
        double eff2;
        if (crewFrac2 < 0.3D) {
            eff2 = 0.0D;
        } else if (crewFrac2 < 0.5D) {
            eff2 = 0.4D;
        } else if (crewFrac2 < 0.7D) {
            eff2 = 0.7D;
        } else {
            eff2 = 1.0D;
        }
        if (eff2 > 0.0D) {
            for (double[] state : this.moduleHp) {
                if (state[0] < 100.0D && ticks - state[1] >= 160L) {
                    state[0] = Math.min(100.0D, state[0] + this.dcPower * eff2 * dt);
                }
            }
            for (double[] state : this.turretHp) {
                if (state[0] < 100.0D && ticks - state[1] >= 160L) {
                    state[0] = Math.min(100.0D, state[0] + this.dcPower * eff2 * dt);
                }
            }
        }
        if (this.buoyancy <= 0.0D) {
            this.sink();
        }
    }

    public int getMainGunAmmo() {
        WeaponProfile gun = findFirstWeapon(false);
        return gun == null ? this.mainGunAmmo : ammoOf(gun.id());
    }

    public int getTorpedoAmmo() {
        WeaponProfile torpedo = findFirstWeapon(true);
        return torpedo == null ? this.torpedoAmmo : ammoOf(torpedo.id());
    }

    public boolean canFireMainGun() {
        WeaponProfile gun = findFirstWeapon(false);
        return gun == null ? (this.mainGunAmmo > 0 && this.mainGunCooldown <= 0) : canFire(gun.id());
    }

    public boolean canFireTorpedo() {
        WeaponProfile torpedo = findFirstWeapon(true);
        return torpedo == null
                ? (this.torpedoAmmo > 0 && this.torpedoCooldown <= 0) : canFire(torpedo.id());
    }

    public void consumeMainGun() {
        WeaponProfile gun = findFirstWeapon(false);
        if (gun != null) {
            consumeWeapon(gun.id());
            return;
        }
        this.mainGunAmmo = Math.max(0, this.mainGunAmmo - 1);
        this.mainGunCooldown = MAIN_GUN_COOLDOWN_TICKS;
    }

    public void consumeTorpedo() {
        WeaponProfile torpedo = findFirstWeapon(true);
        if (torpedo != null) {
            consumeWeapon(torpedo.id());
            return;
        }
        this.torpedoAmmo = Math.max(0, this.torpedoAmmo - 1);
        this.torpedoCooldown = TORPEDO_COOLDOWN_TICKS;
    }

    public int getMainGunCooldown() {
        WeaponProfile gun = findFirstWeapon(false);
        int cd = gun == null ? 0 : this.cooldownMap.getOrDefault(gun.id(), 0);
        return Math.max(this.mainGunCooldown, cd);
    }

    public int getTorpedoCooldown() {
        return this.torpedoCooldown;
    }

    public void tickCombatTimers() {
        if (this.mainGunCooldown > 0) {
            this.mainGunCooldown--;
        }
        if (this.torpedoCooldown > 0) {
            this.torpedoCooldown--;
        }
        for (Map.Entry<String, Integer> entry : this.cooldownMap.entrySet()) {
            if (entry.getValue() > 0) {
                this.cooldownMap.put(entry.getKey(), entry.getValue() - 1);
            }
        }
    }

    // ---------------------------------------------------------------- 阵型

    /** 是否处于编队跟随状态（动态锚点）。 */
    private boolean inFormation;
    /** 相对旗舰的本地偏移：right 向右、behind 向后。 */
    private double formationOffsetX;
    private double formationOffsetY;

    public boolean isInFormation() {
        return this.inFormation;
    }

    public double getFormationOffsetX() {
        return this.formationOffsetX;
    }

    public double getFormationOffsetY() {
        return this.formationOffsetY;
    }

    private boolean formationFollowStation;
    private boolean formationReady;

    /** 编队是否已排好（排好后允许开火）。 */
    public boolean isFormationReady() {
        return this.formationReady;
    }

    public void setFormationReady(boolean value) {
        this.formationReady = value;
    }

    /** 结阵后：目标点是“领导者本身”，按距离保持队形。 */
    public boolean isFormationFollowStation() {
        return this.formationFollowStation;
    }

    public void setFormationFollowStation(boolean value) {
        this.formationFollowStation = value;
    }

    public boolean hasFormationTarget() {
        return this.formationTargetX != null && this.formationTargetY != null;
    }

    public double getFormationTargetX() {
        return this.formationTargetX == null ? 0.0D : this.formationTargetX;
    }

    public double getFormationTargetY() {
        return this.formationTargetY == null ? 0.0D : this.formationTargetY;
    }

    public double getFormationTargetHeading() {
        return this.formationTargetHeading;
    }

    public FormationType getFormationType() {
        return this.formationType;
    }

    public long getFormationOrderId() {
        return this.formationOrderId;
    }

    public double getFormationHeading() {
        return this.formationHeading;
    }

    public double getFormationFleetSpeed() {
        return this.formationFleetSpeed;
    }

    public void setFormationHeading(double heading) {
        this.formationHeading = heading;
    }

    public void setFormationFleetSpeed(double speed) {
        this.formationFleetSpeed = Math.max(0.0D, speed);
    }

    /** 结阵：记录相对旗舰的偏移、整体航向与速度上限。 */
    public void setFormationOrder(double offsetRight, double offsetBehind, double heading,
                                  FormationType type, long orderId, double fleetSpeed) {
        this.formationOffsetX = offsetRight;
        this.formationOffsetY = offsetBehind;
        this.formationHeading = heading;
        this.formationFleetSpeed = Math.max(0.0D, fleetSpeed);
        this.formationType = type;
        this.formationOrderId = orderId;
        this.inFormation = true;
    }

    /** 每 tick 由舰队更新：把相对偏移换算成这一 tick 的世界目标。 */
    public void updateFormationTarget(double x, double y, double heading) {
        this.formationTargetX = x;
        this.formationTargetY = y;
        this.formationHeading = heading;
        this.inFormation = true;
    }

    public void clearFormationTarget() {
        this.formationTargetX = null;
        this.formationTargetY = null;
        this.formationType = null;
        this.inFormation = false;
        this.formationFollowStation = false;
        this.formationReady = false;
        this.formationOffsetX = 0.0D;
        this.formationOffsetY = 0.0D;
    }

    public boolean isArrivedThisTick() {
        return this.arrivedThisTick;
    }

    public void markArrived() {
        this.arrivedThisTick = true;
    }

    public void clearArrivedFlag() {
        this.arrivedThisTick = false;
    }

    // ---------------------------------------------------------------- 搁浅    // ---------------------------------------------------------------- 搁浅

    public long getGroundedUntilTick() {
        return this.groundedUntilTick;
    }

    public boolean isGrounded(long currentTick) {
        return this.groundedUntilTick >= 0L && currentTick < this.groundedUntilTick;
    }

    public void ground(long currentTick, int durationTicks) {
        this.groundedUntilTick = currentTick + durationTicks;
        this.speed = 0.0D;
        onGrounded();
    }

    /** 预留钩子：后续可以在这里扣船体、起火、减速上限等。 */
    protected void onGrounded() {
    }

    /** 把角度归一到 (-180, 180]。 */
    public static double normalizeAngle(double angle) {
        double a = angle % 360.0D;
        if (a > 180.0D) {
            a -= 360.0D;
        }
        if (a <= -180.0D) {
            a += 360.0D;
        }
        return a;
    }
}
