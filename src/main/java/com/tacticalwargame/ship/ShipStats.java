package com.tacticalwargame.ship;

import java.util.Map;

/**
 * 舰船属性（纯船体）：装甲、航速、转向、火力系数、探测、隐蔽。
 *
 * <p>武器射程 / 散布 / 伤害 / 冷却全部在 weapons.json 的 {@code WeaponProfile} 里，
 * 本类不再保留任何武器字段。探测器拆成雷达与目视两条通道。</p>
 */
public class ShipStats {

    // ---- 船体 ----
    private double firepower;
    private double armor;
    private double maxSpeed;
    private double turnRate;
    private double acceleration;
    private double torpedoCount;

    /** 基础雷达探测距离（米）。0 表示没有雷达。 */
    private double baseRadarRange;
    /** 基础昼间目视距离（米）。 */
    private double baseVisualRange;
    /** 夜间目视距离（米）。可选，缺省为 baseVisualRange * 0.5。 */
    private double nightVisionRange;

    /** 幸运值只通过 statsOverride 设置，不写进 baseStats。 */
    private transient double luck;

    // ---- 计算值（不写进 JSON）----
    private transient double effectiveRadarRange;
    private transient double effectiveDayVisualRange;
    private transient double effectiveNightVisualRange;

    public ShipStats() {
    }

    public ShipStats(ShipStats other) {
        this.firepower = other.firepower;
        this.armor = other.armor;
        this.maxSpeed = other.maxSpeed;
        this.turnRate = other.turnRate;
        this.acceleration = other.acceleration;
        this.torpedoCount = other.torpedoCount;
        this.baseRadarRange = other.baseRadarRange;
        this.baseVisualRange = other.baseVisualRange;
        this.nightVisionRange = other.nightVisionRange;
        this.luck = other.luck;
        this.effectiveRadarRange = other.effectiveRadarRange;
        this.effectiveDayVisualRange = other.effectiveDayVisualRange;
        this.effectiveNightVisualRange = other.effectiveNightVisualRange;
    }

    // ---------------------------------------------------------------- 基础值

    public double getFirepower() {
        return this.firepower;
    }

    public void setFirepower(double firepower) {
        this.firepower = firepower;
    }

    public double getArmor() {
        return this.armor;
    }

    public void setArmor(double armor) {
        this.armor = armor;
    }

    public double getMaxSpeed() {
        return this.maxSpeed;
    }

    public void setMaxSpeed(double maxSpeed) {
        this.maxSpeed = maxSpeed;
    }

    public double getTurnRate() {
        return this.turnRate;
    }

    public void setTurnRate(double turnRate) {
        this.turnRate = turnRate;
    }

    public double getAcceleration() {
        return this.acceleration;
    }

    public void setAcceleration(double acceleration) {
        this.acceleration = acceleration;
    }

    public double getTorpedoCount() {
        return this.torpedoCount;
    }

    public void setTorpedoCount(double torpedoCount) {
        this.torpedoCount = torpedoCount;
    }

    public double getBaseRadarRange() {
        return this.baseRadarRange;
    }

    public void setBaseRadarRange(double baseRadarRange) {
        this.baseRadarRange = baseRadarRange;
    }

    public double getBaseVisualRange() {
        return this.baseVisualRange;
    }

    public void setBaseVisualRange(double baseVisualRange) {
        this.baseVisualRange = baseVisualRange;
    }

    public double getNightVisionRange() {
        return this.nightVisionRange;
    }

    public void setNightVisionRange(double nightVisionRange) {
        this.nightVisionRange = nightVisionRange;
    }

    public double getLuck() {
        return this.luck;
    }

    public void setLuck(double luck) {
        this.luck = luck;
    }

    // ---------------------------------------------------------------- 计算值

    public double getEffectiveRadarRange() {
        return this.effectiveRadarRange;
    }

    public double getEffectiveDayVisualRange() {
        return this.effectiveDayVisualRange;
    }

    public double getEffectiveNightVisualRange() {
        return this.effectiveNightVisualRange;
    }

    /** 夜间目视基准值（缺省 0 时按昼间的一半）。 */
    public double resolveNightVisionBase() {
        return this.nightVisionRange > 0.0D ? this.nightVisionRange : this.baseVisualRange * 0.5D;
    }

    /** 从 base 值重算 effective*，重复调用不会叠乘。 */
    public void applyModifiers(ShipModifiers modifiers) {
        ShipModifiers mods = modifiers == null ? new ShipModifiers() : modifiers;
        this.effectiveRadarRange = this.baseRadarRange * mods.getRadarRangeMul();
        this.effectiveDayVisualRange = this.baseVisualRange;
        this.effectiveNightVisualRange = resolveNightVisionBase() * mods.getNightVisionMul();
    }

    // ---------------------------------------------------------------- 覆盖

    public void applyOverride(Map<String, Double> override) {
        if (override == null) {
            return;
        }
        for (Map.Entry<String, Double> entry : override.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) {
                continue;
            }
            applyField(entry.getKey(), entry.getValue());
        }
    }

    public void applyField(String field, double value) {
        switch (field) {
            case "firepower" -> this.firepower = value;
            case "armor" -> this.armor = value;
            case "maxSpeed" -> this.maxSpeed = value;
            case "turnRate" -> this.turnRate = value;
            case "acceleration" -> this.acceleration = value;
            case "torpedoCount" -> this.torpedoCount = value;
            case "baseRadarRange" -> this.baseRadarRange = value;
            case "baseVisualRange" -> this.baseVisualRange = value;
            case "nightVisionRange" -> this.nightVisionRange = value;
            case "luck" -> this.luck = value;
            default -> {
                // 未知字段：校验阶段已经拒绝，这里兜底忽略
            }
        }
    }

    @Override
    public String toString() {
        return "ShipStats{fp=" + this.firepower + ", armor=" + this.armor
                + ", spd=" + this.maxSpeed + ", radar=" + this.effectiveRadarRange
                + ", visualDay=" + this.effectiveDayVisualRange
                + ", visualNight=" + this.effectiveNightVisualRange + "}";
    }
}
