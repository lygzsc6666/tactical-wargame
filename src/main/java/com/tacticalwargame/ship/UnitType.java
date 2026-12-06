package com.tacticalwargame.ship;

/**
 * 仅用于生成默认示例 JSON，运行时请使用 {@link ShipCatalog}。
 *
 * <p>不含任何武器字段：射程 / 散布 / 伤害由 weapons.json 的 WeaponProfile 决定，
 * 这里只保留船体属性与齐射数。</p>
 */
public enum UnitType {

    DESTROYER("destroyer", "驱逐舰", 2, 30, 10, 40.0D, 14.0D, 4.0D,
            5000.0D, 20000.0D, 10000.0D, 2, 9),
    LIGHT_CRUISER("light_cruiser", "轻巡洋舰", 4, 55, 25, 35.0D, 12.0D, 4.5D,
            6000.0D, 25000.0D, 12500.0D, 3, 8),
    HEAVY_CRUISER("heavy_cruiser", "重巡洋舰", 6, 85, 40, 35.0D, 10.0D, 5.0D,
            8000.0D, 25000.0D, 12500.0D, 3, 8),
    TORPEDO_CRUISER("torpedo_cruiser", "重雷装巡洋舰", 6, 55, 35, 36.0D, 11.0D, 4.8D,
            6000.0D, 25000.0D, 12500.0D, 2, 16),
    FAST_BATTLESHIP("fast_battleship", "高速战列舰", 8, 130, 140, 32.0D, 8.0D, 5.5D,
            10000.0D, 35000.0D, 17500.0D, 4, 4),
    BATTLESHIP("battleship", "战列舰", 10, 170, 160, 30.0D, 7.0D, 6.0D,
            11000.0D, 35000.0D, 17500.0D, 4, 3),
    LIGHT_CARRIER("light_carrier", "轻型航母", 15, 60, 45, 30.0D, 8.0D, 5.5D,
            14000.0D, 30000.0D, 15000.0D, 1, 0),
    CARRIER("carrier", "航空母舰", 20, 45, 45, 28.0D, 7.0D, 6.5D,
            16000.0D, 30000.0D, 15000.0D, 1, 0),
    TRANSPORT("transport", "运输船", 1, 5, 8, 12.0D, 5.0D, 2.0D,
            3000.0D, 20000.0D, 10000.0D, 1, 0);

    private final String id;
    private final String displayName;
    private final int pointCost;
    private final double firepower;
    private final double armor;
    private final double maxSpeed;
    private final double turnRate;
    private final double acceleration;
    private final double baseRadarRange;
    private final double baseVisualRange;
    private final double nightVisionRange;
    private final int salvoCount;
    private final int torpedoCount;

    UnitType(String id, String displayName, int pointCost, double firepower, double armor,
             double maxSpeed, double turnRate, double acceleration,
             double baseRadarRange, double baseVisualRange, double nightVisionRange,
             int salvoCount, int torpedoCount) {
        this.id = id;
        this.displayName = displayName;
        this.pointCost = pointCost;
        this.firepower = firepower;
        this.armor = armor;
        this.maxSpeed = maxSpeed;
        this.turnRate = turnRate;
        this.acceleration = acceleration;
        this.baseRadarRange = baseRadarRange;
        this.baseVisualRange = baseVisualRange;
        this.nightVisionRange = nightVisionRange;
        this.salvoCount = salvoCount;
        this.torpedoCount = torpedoCount;
    }

    public String getId() {
        return this.id;
    }

    public String getDisplayName() {
        return this.displayName;
    }

    public int getPointCost() {
        return this.pointCost;
    }

    public double getFirepower() {
        return this.firepower;
    }

    public double getArmor() {
        return this.armor;
    }

    public double getMaxSpeed() {
        return this.maxSpeed;
    }

    public double getTurnRate() {
        return this.turnRate;
    }

    public double getAcceleration() {
        return this.acceleration;
    }

    public double getBaseRadarRange() {
        return this.baseRadarRange;
    }

    public double getBaseVisualRange() {
        return this.baseVisualRange;
    }

    public double getNightVisionRange() {
        return this.nightVisionRange;
    }

    public int getSalvoCount() {
        return this.salvoCount;
    }

    public int getTorpedoCount() {
        return this.torpedoCount;
    }

    /** 生成该模板对应的默认 baseStats（供示例 JSON 使用）。 */
    public ShipStats toStats() {
        ShipStats stats = new ShipStats();
        stats.setFirepower(this.firepower);
        stats.setArmor(this.armor);
        stats.setMaxSpeed(this.maxSpeed);
        stats.setTurnRate(this.turnRate);
        stats.setAcceleration(this.acceleration);
        stats.setTorpedoCount(this.torpedoCount);
        stats.setBaseRadarRange(this.baseRadarRange);
        stats.setBaseVisualRange(this.baseVisualRange);
        stats.setNightVisionRange(this.nightVisionRange);
        return stats;
    }
}
