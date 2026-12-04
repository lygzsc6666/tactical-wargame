package com.tacticalwargame.combat;

import com.tacticalwargame.core.combat.WeaponProfile;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 武器库注册表（纯数据，不含文件 IO）。
 * 文件加载在 {@link WeaponCatalogLoader}，这样单测可以无 MC 环境直接注入。
 */
public final class WeaponCatalog {

    private static final Map<String, WeaponProfile> WEAPONS = new LinkedHashMap<>();

    private WeaponCatalog() {
    }

    /** 注册一组武器（覆盖同名 id）。 */
    public static synchronized void loadDefinitions(List<WeaponProfile> weapons) {
        WEAPONS.clear();
        if (weapons == null) {
            loadDefaults();
            return;
        }
        for (WeaponProfile weapon : weapons) {
            if (weapon == null || weapon.id() == null || weapon.id().isBlank()) {
                continue;
            }
            WEAPONS.put(weapon.id(), weapon);
        }
        if (WEAPONS.isEmpty()) {
            loadDefaults();
        }
    }

    /** 出厂兜底武器：旧配置没有 defaultWeapons 时用它。 */
    public static synchronized void loadDefaults() {
        if (!WEAPONS.isEmpty()) {
            return;
        }
        WEAPONS.put("type94_gun", new WeaponProfile("type94_gun", "九四式 127mm 炮",
                WeaponProfile.TYPE_MAIN_GUN, 1200.0D, 12000.0D, 80.0D, 120, 800.0D, 240, 1));
        WEAPONS.put("type93_torpedo", new WeaponProfile("type93_torpedo", "九三式酸素鱼雷",
                WeaponProfile.TYPE_TORPEDO, 8000.0D, 20000.0D, 20.0D, 600, 20.0D, 9, 1));
    }

    public static WeaponProfile get(String id) {
        if (id == null) {
            return null;
        }
        WeaponProfile weapon = WEAPONS.get(id);
        if (weapon == null) {
            loadDefaults();
            weapon = WEAPONS.get(id);
        }
        return weapon;
    }

    public static Collection<WeaponProfile> all() {
        return new ArrayList<>(WEAPONS.values());
    }

    public static List<WeaponProfile> allMainGuns() {
        List<WeaponProfile> out = new ArrayList<>();
        for (WeaponProfile weapon : WEAPONS.values()) {
            if (!weapon.isTorpedo()) {
                out.add(weapon);
            }
        }
        return out;
    }

    public static WeaponProfile defaultGun() {
        loadDefaults();
        return WEAPONS.get("type94_gun");
    }

    public static boolean isEmpty() {
        return WEAPONS.isEmpty();
    }

    public static int size() {
        return WEAPONS.size();
    }
}
