package com.tacticalwargame.ship;

import com.google.gson.annotations.SerializedName;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 具体舰船型号（对应 JSON 的 models 数组）。 */
public class ShipModelDef {

    private String modelId = "";
    private String displayName = "";
    private String classId = "";

    /** 可选：继承另一个型号的属性覆盖链。 */
    @SerializedName("parentModelId")
    private String parentModelId;

    /** 可选：字段名 -> 数值。 */
    private Map<String, Double> statsOverride = new LinkedHashMap<>();

    /** 可选：模块列表，例如 engine / boiler / turret_1。 */
    private List<String> modules = new ArrayList<>();

    /** 出厂武器 id 列表（指向 WeaponCatalog）。旧配置缺省时由 LoadoutResolver 兜底。 */
    private List<String> defaultWeapons = new ArrayList<>();

    /** 新的武备配置：武器 + 座数（优先于 defaultWeapons）。 */
    private List<WeaponMount> weapons = new ArrayList<>();

    /** 舰长（米），0 = 用舰级默认。 */
    private double length = 0.0D;
    /** 舰宽（米），0 = length / 8。 */
    private double beam = 0.0D;
    /** 吃水（米），鱼雷定深用。 */
    private double draft = 0.0D;
    /** 甲板装甲（mm）。 */
    private double deckArmor = 0.0D;
    /** 舷侧装甲（mm）。 */
    private double beltArmor = 0.0D;
    /** 炮塔装甲（mm，预留给模块损伤）。 */
    private double turretArmor = 0.0D;
    /** 装甲盒范围（沿舰长 0=艏,1=艉），<=0 表示全舰。 */
    /** 舰体内构模块（沿舰长 0~1）。 */
    public static class InternalModule {
        private String type = "engine";
        private double from = 0.0D;
        private double to = 0.0D;
        /** 内构高度范围（水线以上米，负数为水线以下）；缺省视为全高。 */
        private double heightFrom = -1000.0D;
        private double heightTo = 1000.0D;
        /** 内构横向范围（相对半宽的 -1~1，0 为中线）；缺省视为全宽。 */
        private double lateralFrom = -1.0D;
        private double lateralTo = 1.0D;

        public String getType() { return this.type; }
        public double getFrom() { return this.from; }
        public double getTo() { return this.to; }
        public double getHeightFrom() { return this.heightFrom; }
        public double getHeightTo() { return this.heightTo; }
        public double getLateralFrom() { return this.lateralFrom; }
        public double getLateralTo() { return this.lateralTo; }
    }

    private java.util.List<InternalModule> internalModules = new java.util.ArrayList<>();

    public java.util.List<InternalModule> getInternalModules() {
        return this.internalModules;
    }

    /** 甲板以上上层建筑轮廓：x=沿舰长 0~1，y=以舰长归一化的横向偏移。 */
    public static class Superstructure {
        private String name = "上层建筑";
        /** 甲板以上的高度（米）。 */
        private double height = 3.0D;
        /** 结构装甲（mm）。 */
        private double armor = 12.0D;
        private double[][] points = new double[0][];

        public String getName() { return this.name; }
        public double getHeight() { return this.height; }
        public double getArmor() { return this.armor; }
        public double[][] getPoints() { return this.points; }
    }

    private java.util.List<Superstructure> superstructures = new java.util.ArrayList<>();

    public java.util.List<Superstructure> getSuperstructures() {
        return this.superstructures;
    }
    /** 舰体多边形（与编辑器 hull.points 相同：x 0艏→1艉，y 以舰长归一化的横向偏移）。 */
    private double[][] hullPoints = new double[0][];

    public double[][] getHullPoints() {
        return this.hullPoints;
    }

    /** 鱼雷发射管/发射架：位置（舰长比例 x、半宽比例 y）、管数、射界（相对舰艏角度）。 */
    public static class TorpedoMount {
        private double x = 0.5D;
        private double y = 0.0D;
        private int tubes = 1;
        private double arcFrom = -180.0D;
        private double arcTo = 180.0D;

        public double getX() { return this.x; }
        public double getY() { return this.y; }
        public int getTubes() { return this.tubes; }
        public double getArcFrom() { return this.arcFrom; }
        public double getArcTo() { return this.arcTo; }
    }

    private java.util.List<TorpedoMount> torpedoMounts = new java.util.ArrayList<>();

    public java.util.List<TorpedoMount> getTorpedoMounts() {
        return this.torpedoMounts;
    }

    /** 水线装甲带顶高（水线以上，米）。 */
    private double waterlineBeltTop = 1.0D;
    /** 上层装甲带倾角（度）。 */
    private double upperBeltIncline = 0.0D;
    /** 指挥塔高度（甲板以上，米）。 */
    private double ctHeight = 3.0D;

    public double getWaterlineBeltTop() {
        return this.waterlineBeltTop;
    }

    public double getUpperBeltIncline() {
        return this.upperBeltIncline;
    }

    public double getCtHeight() {
        return this.ctHeight;
    }

    /** 炮塔高度（甲板以上，米）。 */
    private double turretHeight = 2.5D;

    public double getTurretHeight() {
        return this.turretHeight;
    }

    /** 储备浮力（吨）。 */
    private double reserveBuoyancy = 0.0D;
    /** 抗沉性等级：普通/较高/高/很高/特高。 */
    private String resistanceLevel = "普通";

    public double getReserveBuoyancy() {
        return this.reserveBuoyancy;
    }

    public String getResistanceLevel() {
        return this.resistanceLevel;
    }

    /** 抗沉性（1.0 = 基准，越大进水越慢）。 */
    private double floodResistance = 1.0D;
    /** 防雷鼓包最大防御鱼雷当量（kg，0 = 无）。 */
    private double torpedoBulgeCap = 0.0D;
    /** 防雷鼓包耐久。 */
    private double torpedoBulgeHp = 0.0D;
    /** 防雷鼓包占用排水量（吨）。 */
    private double torpedoBulgeTons = 0.0D;

    public double getTorpedoBulgeCap() {
        return this.torpedoBulgeCap;
    }

    public double getTorpedoBulgeHp() {
        return this.torpedoBulgeHp;
    }

    public double getTorpedoBulgeTons() {
        return this.torpedoBulgeTons;
    }

    /** 防雷鼓包（TDS 等级，0 = 无）。 */
    private double torpedoBulge = 0.0D;

    public double getFloodResistance() {
        return this.floodResistance;
    }

    public double getTorpedoBulge() {
        return this.torpedoBulge;
    }

    /** 上甲板高度（水线以上，米）。 */
    private double deckHeight = 4.0D;

    public double getDeckHeight() {
        return this.deckHeight;
    }

    /** 额定成员数。 */
    private double crewCount = 0.0D;

    public double getCrewCount() {
        return this.crewCount;
    }

    /** 装甲类型系数：1.0 RHA，>1 表面硬化。 */
    private double armorFactor = 1.0D;

    public double getArmorFactor() {
        return this.armorFactor;
    }

    /** 炮塔沿舰长位置（0~1）。 */
    private java.util.List<Double> turretPositions = new java.util.ArrayList<>();
    /** 指挥塔沿舰长位置（0~1），<=0 表示没有。 */
    private double ctPosition = 0.0D;

    public java.util.List<Double> getTurretPositions() {
        return this.turretPositions;
    }

    public double getCtPosition() {
        return this.ctPosition;
    }

    /** 舷侧装甲分段。 */
    public static class BeltZone {
        private double from = 0.0D;
        private double to = 1.0D;
        private double armor = 0.0D;
        private double incline = 0.0D;
        private double height = 2.0D;

        public double getHeight() { return this.height; }
        public double getFrom() { return this.from; }
        public double getTo() { return this.to; }
        public double getArmor() { return this.armor; }
        public double getIncline() { return this.incline; }
    }

    private java.util.List<BeltZone> beltZones = new java.util.ArrayList<>();

    public java.util.List<BeltZone> getBeltZones() {
        return this.beltZones;
    }

    /** 弹药库专用装甲分段（单独类别，厚度沿用原装甲）。 */
    private java.util.List<BeltZone> magazineArmorZones = new java.util.ArrayList<>();

    public java.util.List<BeltZone> getMagazineArmorZones() {
        return this.magazineArmorZones;
    }

    /** 水平装甲层（从上到下）。 */
    public static class DeckLayer {
        private double thickness = 0.0D;
        private double height = 0.0D;

        public double getThickness() {
            return this.thickness;
        }

        public double getHeight() {
            return this.height;
        }
    }

    private java.util.List<DeckLayer> deckLayers = new java.util.ArrayList<>();

    public java.util.List<DeckLayer> getDeckLayers() {
        return this.deckLayers;
    }

    /** 上层装甲盒侧面（mm），<=0 表示没有。 */
    private double upperBeltArmor = 0.0D;
    private double upperBeltStart = 0.0D;
    private double upperBeltEnd = 0.0D;
    /** 前段舷侧装甲（mm），<=0 表示不分段。 */
    private double beltForwardArmor = 0.0D;
    /** 前段/后段分界（沿舰长 0~1）。 */
    private double beltSplit = 0.0D;
    /** 舷侧装甲安装角（度）。 */
    private double beltIncline = 0.0D;
    /** 甲板装甲安装角（度）。 */
    private double deckIncline = 0.0D;
    /** 指挥塔装甲（mm）。 */
    private double ctArmor = 0.0D;
    private double citadelStart = 0.0D;
    private double citadelEnd = 0.0D;

    public double getLength() {
        return this.length;
    }

    public double getBeam() {
        return this.beam;
    }

    public double getDraft() {
        return this.draft;
    }

    public double getDeckArmor() {
        return this.deckArmor;
    }

    public double getBeltArmor() {
        return this.beltArmor;
    }

    public double getTurretArmor() {
        return this.turretArmor;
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

    public double getBeltForwardArmor() {
        return this.beltForwardArmor;
    }

    public double getBeltSplit() {
        return this.beltSplit;
    }

    public double getBeltIncline() {
        return this.beltIncline;
    }

    public double getDeckIncline() {
        return this.deckIncline;
    }

    /** 装甲类型标签（展示用）与斜角修正：入射角超过 30° 后线性增加，最高 +armorObliquityBonus。 */
    private String armorType = "";
    private double armorObliquityBonus = 0.0D;

    public String getArmorType() {
        return this.armorType;
    }

    public double getArmorObliquityBonus() {
        return this.armorObliquityBonus;
    }

    /** 损管力度（漏水系数/模块修复的每秒百分比）。 */
    private double dcPower = 2.0D;

    public double getDcPower() {
        return this.dcPower;
    }

    public double getCtArmor() {
        return this.ctArmor;
    }

    public double getCitadelStart() {
        return this.citadelStart;
    }

    public double getCitadelEnd() {
        return this.citadelEnd;
    }

    /** 搭载的水上侦察机数量（0 = 没有）。 */
    private int floatplanes = 0;

    public String getModelId() {
        return this.modelId == null ? "" : this.modelId;
    }

    public void setModelId(String modelId) {
        this.modelId = modelId;
    }

    public String getDisplayName() {
        return this.displayName == null ? "" : this.displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public String getClassId() {
        return this.classId == null ? "" : this.classId;
    }

    public void setClassId(String classId) {
        this.classId = classId;
    }

    public String getParentModelId() {
        return this.parentModelId;
    }

    public void setParentModelId(String parentModelId) {
        this.parentModelId = parentModelId;
    }

    public boolean hasParent() {
        return this.parentModelId != null && !this.parentModelId.isBlank();
    }

    public Map<String, Double> getStatsOverride() {
        if (this.statsOverride == null) {
            this.statsOverride = new LinkedHashMap<>();
        }
        return this.statsOverride;
    }

    public void setStatsOverride(Map<String, Double> statsOverride) {
        this.statsOverride = statsOverride;
    }

    public List<String> getDefaultWeapons() {
        if (this.defaultWeapons == null) {
            this.defaultWeapons = new ArrayList<>();
        }
        return this.defaultWeapons;
    }

    public void setDefaultWeapons(List<String> defaultWeapons) {
        this.defaultWeapons = defaultWeapons;
    }

    public int getFloatplanes() {
        return Math.max(0, this.floatplanes);
    }

    public void setFloatplanes(int floatplanes) {
        this.floatplanes = floatplanes;
    }

    public List<WeaponMount> getWeapons() {
        if (this.weapons == null) {
            this.weapons = new ArrayList<>();
        }
        return this.weapons;
    }

    public void setWeapons(List<WeaponMount> weapons) {
        this.weapons = weapons;
    }

    public List<String> getModules() {
        if (this.modules == null) {
            this.modules = new ArrayList<>();
        }
        return this.modules;
    }

    public void setModules(List<String> modules) {
        this.modules = modules;
    }

    @Override
    public String toString() {
        return this.modelId + " (" + getClassId() + ")";
    }
}
