package com.tacticalwargame.ship;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 舰船目录（纯数据层，不依赖 Minecraft）：
 * 校验国家 / 分类 / 型号，并提供属性解析、点成本、图标长度查询。
 * 文件 I/O 与默认示例写盘在 {@link ShipCatalogLoader}。
 */
public final class ShipCatalog {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** statsOverride 允许出现的字段。 */
    public static final Set<String> ALLOWED_STAT_FIELDS = Set.of(
            "firepower", "armor", "maxSpeed", "turnRate", "acceleration", "torpedoCount",
            "baseRadarRange", "baseVisualRange", "nightVisionRange",
            "luck");

    private static final Map<String, NationDef> NATIONS = new LinkedHashMap<>();
    private static final Map<String, ShipModelDef> MODELS = new LinkedHashMap<>();
    private static final Map<String, NationDef> MODEL_NATION = new LinkedHashMap<>();

    private ShipCatalog() {
    }

    public static Gson gson() {
        return GSON;
    }

    /**
     * 用已解析的定义重建目录并校验。
     *
     * @throws IllegalStateException 配置非法（加载器会向上抛，阻止服务器启动）
     */
    public static synchronized void loadDefinitions(List<NationDef> nations) {
        NATIONS.clear();
        MODELS.clear();
        MODEL_NATION.clear();

        if (nations == null || nations.isEmpty()) {
            throw new IllegalStateException("舰船配置错误：没有可用的国家配置");
        }
        for (NationDef nation : nations) {
            register(nation);
        }
        validateAll();
    }

    private static void register(NationDef nation) {
        String nationId = nation.getNationId();
        if (nationId.isBlank()) {
            throw new IllegalStateException("舰船配置错误：存在 nationId 为空的国家");
        }
        if (NATIONS.containsKey(nationId)) {
            throw new IllegalStateException("舰船配置错误：nationId 重复 " + nationId);
        }
        NATIONS.put(nationId, nation);

        for (ShipModelDef model : nation.getModels()) {
            if (model.getModelId().isBlank()) {
                throw new IllegalStateException("舰船配置错误：" + nationId + " 中存在空的 modelId");
            }
            if (MODELS.containsKey(model.getModelId())) {
                throw new IllegalStateException("舰船配置错误：modelId 全局重复 " + model.getModelId());
            }
            MODELS.put(model.getModelId(), model);
            MODEL_NATION.put(model.getModelId(), nation);
        }
    }

    private static void validateAll() {
        for (NationDef nation : NATIONS.values()) {
            String prefix = "舰船配置错误：[" + nation.getNationId() + "] ";

            if (nation.getClasses().isEmpty()) {
                throw new IllegalStateException(prefix + "classes 为空");
            }
            Set<String> classIds = new LinkedHashSet<>();
            for (ShipClassDef def : nation.getClasses()) {
                if (def.getClassId().isBlank()) {
                    throw new IllegalStateException(prefix + "存在空的 classId");
                }
                if (!classIds.add(def.getClassId())) {
                    throw new IllegalStateException(prefix + "classId 重复：" + def.getClassId());
                }
                if (def.getPointCost() <= 0) {
                    throw new IllegalStateException(prefix + "classId " + def.getClassId()
                            + " 的 pointCost 必须为正整数，当前 " + def.getPointCost());
                }
            }

            if (nation.getModels().isEmpty()) {
                throw new IllegalStateException(prefix + "models 为空");
            }
            for (ShipModelDef model : nation.getModels()) {
                if (!classIds.contains(model.getClassId())) {
                    throw new IllegalStateException(prefix + "型号 " + model.getModelId()
                            + " 的 classId 不存在：" + model.getClassId());
                }
                if (model.hasParent() && nation.findModel(model.getParentModelId()) == null) {
                    throw new IllegalStateException(prefix + "型号 " + model.getModelId()
                            + " 的 parentModelId 不存在：" + model.getParentModelId());
                }
                for (String field : model.getStatsOverride().keySet()) {
                    if (!ALLOWED_STAT_FIELDS.contains(field)) {
                        throw new IllegalStateException(prefix + "型号 " + model.getModelId()
                                + " 的 statsOverride 含非法字段：" + field);
                    }
                }
                assertNoCycle(nation, model, prefix);
            }
        }
    }

    private static void assertNoCycle(NationDef nation, ShipModelDef model, String prefix) {
        Set<String> seen = new HashSet<>();
        ShipModelDef current = model;
        while (current != null && current.hasParent()) {
            if (!seen.add(current.getModelId())) {
                throw new IllegalStateException(prefix + "型号 " + model.getModelId() + " 的继承链存在循环");
            }
            current = nation.findModel(current.getParentModelId());
        }
    }

    // ---------------------------------------------------------------- 查询

    public static Collection<NationDef> getNations() {
        return new ArrayList<>(NATIONS.values());
    }

    public static NationDef getNation(String nationId) {
        return nationId == null ? null : NATIONS.get(nationId);
    }

    public static List<ShipModelDef> getModelsByNation(String nationId) {
        NationDef nation = getNation(nationId);
        return nation == null ? List.of() : new ArrayList<>(nation.getModels());
    }

    public static ShipModelDef getModel(String modelId) {
        return modelId == null ? null : MODELS.get(modelId);
    }

    public static NationDef getNationOfModel(String modelId) {
        return modelId == null ? null : MODEL_NATION.get(modelId);
    }

    public static ShipClassDef getClassOf(String modelId) {
        ShipModelDef model = getModel(modelId);
        NationDef nation = getNationOfModel(modelId);
        if (model == null || nation == null) {
            return null;
        }
        return nation.findClass(model.getClassId());
    }

    public static int getPointCost(ShipModelDef model) {
        if (model == null) {
            return 0;
        }
        NationDef nation = getNationOfModel(model.getModelId());
        if (nation == null) {
            return 0;
        }
        ShipClassDef def = nation.findClass(model.getClassId());
        return def == null ? 0 : def.getPointCost();
    }

    public static int getPointCost(String modelId) {
        return getPointCost(getModel(modelId));
    }

    /**
     * 解析最终属性：分类基础值 → 继承链上的 statsOverride（祖先先、自己最后）→ 国家修正。
     */
    public static ShipStats resolveStats(ShipModelDef model) {
        if (model == null) {
            return new ShipStats();
        }
        NationDef nation = getNationOfModel(model.getModelId());
        if (nation == null) {
            return new ShipStats();
        }
        ShipClassDef def = nation.findClass(model.getClassId());
        ShipStats stats = def == null ? new ShipStats() : new ShipStats(def.getBaseStats());
        if (stats.getMaxSpeed() <= 0.0D) {
            stats.setMaxSpeed(120.0D);   // 舰级没写航速时的兜底
        }

        List<ShipModelDef> chain = new ArrayList<>();
        ShipModelDef current = model;
        int guard = 0;
        while (current != null && guard++ < 32) {
            chain.add(0, current);
            current = current.hasParent() ? nation.findModel(current.getParentModelId()) : null;
        }
        for (ShipModelDef step : chain) {
            stats.applyOverride(step.getStatsOverride());
        }
        stats.applyModifiers(nation.getModifiers());
        return stats;
    }

    public static ShipStats resolveStats(String modelId) {
        return resolveStats(getModel(modelId));
    }

    /** 图标长度：由点成本推导，避免依赖枚举。 */
    public static double hullLengthOf(ShipModelDef model) {
        if (model != null && model.getLength() > 0.0D) {
            return model.getLength();
        }
        int cost = getPointCost(model);
        return 90.0D + Math.max(0, cost) * 12.0D;
    }

    /** 主炮齐射数：驱逐 2、巡洋 3、战列 4，航母 1。 */
    public static int salvoCountOf(ShipModelDef model) {
        ShipClassDef def = getClassOf(model == null ? null : model.getModelId());
        if (def != null) {
            return def.getSalvoCount();
        }
        return 2;
    }

    /** 命中判定用的碰撞半径：驱逐舰 50m、战列舰 130m 一档。 */
    public static double hitRadiusOf(ShipModelDef model) {
        int cost = getPointCost(model);
        if (cost <= 2) {
            return 50.0D;
        }
        if (cost <= 4) {
            return 60.0D;
        }
        if (cost <= 6) {
            return 80.0D;
        }
        if (cost <= 8) {
            return 100.0D;
        }
        if (cost <= 10) {
            return 130.0D;
        }
        if (cost <= 15) {
            return 140.0D;
        }
        return 160.0D;
    }

    // ---------------------------------------------------------------- 默认示例（纯数据）

    /** 用 UnitType 生成一份默认国家配置（仅用于示例 JSON）。 */
    public static NationDef defaultSampleNation() {
        NationDef nation = new NationDef();
        nation.setNationId("ijn");
        nation.setNationName("大日本帝国海军");

        // 默认示例按日本海军：雷达差、夜战目视强、鱼雷射程远
        ShipModifiers modifiers = new ShipModifiers();
        modifiers.setTorpedoRangeMul(1.10D);
        modifiers.setRadarRangeMul(0.70D);
        modifiers.setNightVisionMul(1.20D);
        modifiers.setMainGunRangeMul(1.00D);
        nation.setModifiers(modifiers);

        for (UnitType type : UnitType.values()) {
            ShipClassDef def = new ShipClassDef();
            def.setClassId(type.getId());
            def.setDisplayName(type.getDisplayName());
            def.setPointCost(type.getPointCost());
            def.setBaseStats(type.toStats());
            def.setSalvoCount(type.getSalvoCount());
            nation.getClasses().add(def);

            ShipModelDef model = new ShipModelDef();
            model.setModelId(type.getId());
            model.setDisplayName(type.getDisplayName());
            model.setClassId(type.getId());
            model.setDefaultWeapons(new ArrayList<>(List.of("type94_gun", "type93_torpedo")));
            nation.getModels().add(model);
        }
        return nation;
    }

    public static String defaultSampleJson() {
        return GSON.toJson(defaultSampleNation());
    }
}
