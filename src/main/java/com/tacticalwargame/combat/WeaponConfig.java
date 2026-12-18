package com.tacticalwargame.combat;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.tacticalwargame.core.combat.WeaponProfile;

import java.util.ArrayList;
import java.util.List;

/**
 * weapons.json 的反序列化 DTO（字段名与 JSON 严格一致）。
 * reloadTime 以「秒」书写，转成 tick（×20）；如果写得很大（>1000）则按 tick 处理。
 */
public class WeaponConfig {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public String id = "";
    public String name = "";
    public String type = WeaponProfile.TYPE_MAIN_GUN;
    public double damage;
    public double range;
    public double dispersion;
    public double reloadTime = 6.0D;
    public double projectileSpeed = 800.0D;
    public int ammo = 120;
    public int salvoCount = 1;
    public double caliber = 0.0D;
    public double ballisticK = 0.0D;
    public double dragScale = 1.0D;
    public double explosiveMass = 0.0D;
    public double fuzeSensitivity = 0.0D;
    public double fuzeDelay = 0.0D;
    public double shellMass = 0.0D;
    public String shellType = "";
    public java.util.List<com.tacticalwargame.core.combat.TorpedoSpecs.Setting> torpedoSettings = new java.util.ArrayList<>();
    public java.util.List<Double> depthSettings = new java.util.ArrayList<>();
    public double torpedoConcealment = 0.5D;
    public double torpedoWeakDetectM = 0.0D;
    public double torpedoStrongDetectM = 0.0D;

    public WeaponProfile toProfile() {
        int ticks = this.reloadTime > 1000.0D
                ? (int) Math.round(this.reloadTime)
                : (int) Math.round(this.reloadTime * 20.0D);
        com.tacticalwargame.core.combat.ShellSpecs.put(this.id, this.shellMass, this.shellType, this.dragScale, this.explosiveMass, this.fuzeSensitivity, this.fuzeDelay);
        com.tacticalwargame.core.combat.TorpedoSpecs.put(this.id, this.torpedoSettings, this.depthSettings, this.torpedoConcealment, this.torpedoWeakDetectM, this.torpedoStrongDetectM);
        double caliber = this.caliber > 0 ? this.caliber : inferCaliber(this.name);
        return new WeaponProfile(this.id, this.name, this.type, this.damage, this.range,
                this.dispersion, Math.max(1, ticks), this.projectileSpeed,
                Math.max(1, this.ammo), Math.max(1, this.salvoCount),
                caliber, this.ballisticK);
    }

    /** 从名称推断口径（mm），兼容旧配置没写 caliber。 */
    private static double inferCaliber(String name) {
        if (name == null) {
            return 0.0D;
        }
        java.util.regex.Matcher mm = java.util.regex.Pattern
                .compile("(\\d+(?:\\.\\d+)?)\\s*mm").matcher(name);
        if (mm.find()) {
            return Double.parseDouble(mm.group(1));
        }
        java.util.regex.Matcher cm = java.util.regex.Pattern
                .compile("(\\d+(?:\\.\\d+)?)\\s*cm").matcher(name);
        if (cm.find()) {
            return Double.parseDouble(cm.group(1)) * 10.0D;
        }
        return 0.0D;
    }

    /** 一个文件可以是单个对象，也可以是数组。 */
    public static List<WeaponProfile> parse(String json) {
        List<WeaponProfile> out = new ArrayList<>();
        String trimmed = json == null ? "" : json.trim();
        if (trimmed.isEmpty()) {
            return out;
        }
        if (trimmed.startsWith("[")) {
            WeaponConfig[] array = GSON.fromJson(trimmed, WeaponConfig[].class);
            if (array != null) {
                for (WeaponConfig config : array) {
                    if (config != null) {
                        out.add(config.toProfile());
                    }
                }
            }
        } else {
            WeaponConfig config = GSON.fromJson(trimmed, WeaponConfig.class);
            if (config != null) {
                out.add(config.toProfile());
            }
        }
        return out;
    }

    public static String sampleJson() {
        WeaponConfig gun = new WeaponConfig();
        gun.id = "type94_gun";
        gun.name = "九四式 127mm 炮";
        gun.type = WeaponProfile.TYPE_MAIN_GUN;
        gun.damage = 1200;
        gun.range = 12000;
        gun.dispersion = 80;
        gun.reloadTime = 6;
        gun.projectileSpeed = 800;
        gun.ammo = 240;
        gun.salvoCount = 1;

        WeaponConfig torpedo = new WeaponConfig();
        torpedo.id = "type93_torpedo";
        torpedo.name = "九三式酸素鱼雷";
        torpedo.type = WeaponProfile.TYPE_TORPEDO;
        torpedo.damage = 8000;
        torpedo.range = 20000;
        torpedo.dispersion = 20;
        torpedo.reloadTime = 30;
        torpedo.projectileSpeed = 20;
        torpedo.ammo = 9;
        torpedo.salvoCount = 1;

        return GSON.toJson(List.of(gun, torpedo));
    }
}
