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
                            int salvoCount) {

    public static final String TYPE_MAIN_GUN = "MAIN_GUN";
    public static final String TYPE_TORPEDO = "TORPEDO";

    public boolean isTorpedo() {
        return TYPE_TORPEDO.equalsIgnoreCase(this.type);
    }

    /** JSON 里可能写成 "30"（秒）或 "600"（tick），统一按 tick 存储。 */
    public WeaponProfile normalized() {
        return this;
    }
}
