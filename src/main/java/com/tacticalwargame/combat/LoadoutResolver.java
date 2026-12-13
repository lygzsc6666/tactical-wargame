package com.tacticalwargame.combat;

import com.tacticalwargame.core.combat.WeaponProfile;
import com.tacticalwargame.ship.NationDef;
import com.tacticalwargame.ship.ShipCatalog;
import com.tacticalwargame.ship.ShipClassDef;
import com.tacticalwargame.ship.ShipModelDef;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 出厂武器解析（适配层）：型号 defaultWeapons → WeaponCatalog 的真实数据。
 *
 * <p>解析时叠加国家修正（主炮/鱼雷射程倍率），所以改 weapons.json 的射程
 * 不需要重新编译，下次开服/重载就生效。</p>
 */
public final class LoadoutResolver {

    private static final Map<String, List<WeaponProfile>> CACHE = new LinkedHashMap<>();

    private static WeaponProfile withSalvo(WeaponProfile p, int salvo) {
        return new WeaponProfile(p.id(), p.name(), p.type(), p.damage(), p.range(),
                p.dispersion(), p.reloadTicks(), p.projectileSpeed(), p.ammo(), salvo,
                p.caliber(), p.ballisticK());
    }

    private LoadoutResolver() {
    }

    /** 取某型号的出厂武器（带缓存）。旧配置没有 defaultWeapons 时给一门基础主炮兜底。 */
    public static synchronized List<WeaponProfile> resolve(String modelId) {
        if (modelId == null) {
            return List.of(WeaponCatalog.defaultGun());
        }
        List<WeaponProfile> cached = CACHE.get(modelId);
        if (cached != null) {
            return cached;
        }

        List<WeaponProfile> result = new ArrayList<>();
        ShipModelDef model = ShipCatalog.getModel(modelId);
        NationDef nation = ShipCatalog.getNationOfModel(modelId);
        ShipClassDef classDef = ShipCatalog.getClassOf(modelId);

        if (model != null && !model.getWeapons().isEmpty()) {
            for (com.tacticalwargame.ship.WeaponMount mount : model.getWeapons()) {
                WeaponProfile base = WeaponCatalog.get(mount.getId());
                if (base == null) {
                    continue;
                }
                WeaponProfile profile = mount.getSalvo() > 0
                        ? withSalvo(base, mount.getSalvo())
                        : base;
                WeaponProfile tuned = applyModifiers(profile, nation);
                for (int i = 0; i < mount.getMounts(); i++) {
                    result.add(tuned);
                }
            }
            if (!result.isEmpty()) {
                CACHE.put(modelId, List.copyOf(result));
                return CACHE.get(modelId);
            }
        }

        List<String> ids = model == null ? List.of() : model.getDefaultWeapons();
        if (ids == null || ids.isEmpty()) {
            result.add(applyModifiers(WeaponCatalog.defaultGun(), nation));
        } else {
            for (String id : ids) {
                WeaponProfile profile = WeaponCatalog.get(id);
                if (profile != null) {
                    result.add(applyModifiers(profile, nation));
                }
            }
            if (result.isEmpty()) {
                result.add(applyModifiers(WeaponCatalog.defaultGun(), nation));
            }
        }
        // 船体没写 salvoCount 时用默认值（ShipClassDef 自带默认 2）
        if (classDef != null && classDef.getSalvoCount() < 1) {
            result = new ArrayList<>(result);
        }
        CACHE.put(modelId, List.copyOf(result));
        return CACHE.get(modelId);
    }

    /** 国家修正：主炮射程倍率 / 鱼雷射程倍率。 */
    private static WeaponProfile applyModifiers(WeaponProfile profile, NationDef nation) {
        if (profile == null || nation == null) {
            return profile;
        }
        double mul = profile.isTorpedo()
                ? nation.getModifiers().getTorpedoRangeMul()
                : nation.getModifiers().getMainGunRangeMul();
        if (Math.abs(mul - 1.0D) < 1.0E-6D) {
            return profile;
        }
        return new WeaponProfile(profile.id(), profile.name(), profile.type(),
                profile.damage(), profile.range() * mul, profile.dispersion(),
                profile.reloadTicks(), profile.projectileSpeed(), profile.ammo(),
                profile.salvoCount(), profile.caliber(), profile.ballisticK());
    }

    public static synchronized void clearCache() {
        CACHE.clear();
    }
}
