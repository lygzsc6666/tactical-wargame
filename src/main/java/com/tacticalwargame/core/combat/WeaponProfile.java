package com.tacticalwargame.core.combat;

/**
 * 纯 Java 的武器档案（由 weapons.json 反序列化而来）。
 * 本包禁止依赖 MC / 实体 / 地图配置。
 */
public record WeaponProfile(String id,
                            String name,
                            String type,
                            double damage,
                            double range,
                            double dispersion,
                            int reloadTicks,
                            double projectileSpeed,
                            int ammo,
                            int salvoCount,
                            double caliber,
                            double ballisticK) {

    /** 兼容旧调用（无口径/阻力系数）。 */
    public WeaponProfile(String id, String name, String type, double damage, double range,
                         double dispersion, int reloadTicks, double projectileSpeed,
                         int ammo, int salvoCount) {
        this(id, name, type, damage, range, dispersion, reloadTicks, projectileSpeed,
                ammo, salvoCount, 0.0D, 0.0D);
    }

    /** 弹重（kg）：未配置时按口径估算。 */
    public double shellMass() {
        double estimate = this.caliber <= 0.0D ? 20.0D
                : Math.max(2.0D, 1.3E-5D * this.caliber * this.caliber * this.caliber);
        return ShellSpecs.mass(this.id, estimate);
    }

    /** 炮口初速（m/s）：未配置时按口径估算。 */
    /** 引信延时（秒），触发后多久爆炸。 */
    public double fuzeDelay() {
        return ShellSpecs.fuzeDelay(this.id, 0.0D);
    }

    /** 引信灵敏度（mm 装甲），打更薄的板会过穿不引爆。 */
    public double fuzeSensitivity() {
        return ShellSpecs.fuze(this.id, 0.0D);
    }

    /** 装药量（kg TNT 当量）。 */
    public double explosiveMass() {
        return ShellSpecs.explosive(this.id, 0.0D);
    }

    /** 阻力缩放（1.0 = 原始模型，越小射程越远）。 */
    public double dragScale() {
        return ShellSpecs.dragScale(this.id, 1.0D);
    }

    /** 弹种：AP / HE；未配置时按 HE 处理。 */
    public String shellType() {
        return ShellSpecs.type(this.id, "HE");
    }

    public double muzzleVelocity() {
        if (this.projectileSpeed > 0.0D) {
            return this.projectileSpeed;
        }
        return this.caliber <= 0.0D ? 700.0D
                : Math.max(450.0D, 900.0D - this.caliber * 0.8D);
    }

    public static final String TYPE_MAIN_GUN = "MAIN_GUN";
    public static final String TYPE_TORPEDO = "TORPEDO";

    /** 鱼雷航速-航程设定档位（按射程升序）。 */
    public java.util.List<TorpedoSpecs.Setting> torpedoSettings() {
        return TorpedoSpecs.settings(this.id);
    }

    public java.util.List<Double> depthSettings() {
        return TorpedoSpecs.depths(this.id);
    }

    public double torpedoSpeedKnots(double rangeM) {
        return TorpedoSpecs.speedKnotsForRange(this.id, rangeM);
    }

    public double torpedoMaxRange() {
        return TorpedoSpecs.maxRange(this.id);
    }

    public double torpedoConcealment() {
        return TorpedoSpecs.concealment(this.id, 0.5D);
    }

    public double torpedoWeakDetectM() {
        return TorpedoSpecs.weakDetectM(this.id, torpedoConcealment());
    }

    public double torpedoStrongDetectM() {
        return TorpedoSpecs.strongDetectM(this.id, torpedoConcealment());
    }

    public double torpedoWakeScale() {
        return TorpedoSpecs.wakeScale(torpedoConcealment());
    }

    public boolean isTorpedo() {
        return TYPE_TORPEDO.equalsIgnoreCase(this.type);
    }

    /** JSON 里可能写成 "30"（秒）或 "600"（tick），统一按 tick 存储。 */
    public WeaponProfile normalized() {
        return this;
    }
}
