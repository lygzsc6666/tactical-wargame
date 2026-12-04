package com.tacticalwargame.ship;

/** 舰种分类（对应 JSON 的 classes 数组）。classId 是自由字符串，不绑定枚举。 */
public class ShipClassDef {

    private String classId = "";
    private String displayName = "";
    private int pointCost;
    private ShipStats baseStats = new ShipStats();
    /** 齐射数：取决于炮塔布局，属于船体属性。 */
    private int salvoCount = 2;

    public String getClassId() {
        return this.classId == null ? "" : this.classId;
    }

    public void setClassId(String classId) {
        this.classId = classId;
    }

    public String getDisplayName() {
        return this.displayName == null ? "" : this.displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public int getPointCost() {
        return this.pointCost;
    }

    public void setPointCost(int pointCost) {
        this.pointCost = pointCost;
    }

    public int getSalvoCount() {
        return Math.max(1, this.salvoCount);
    }

    public void setSalvoCount(int salvoCount) {
        this.salvoCount = salvoCount;
    }

    public ShipStats getBaseStats() {
        if (this.baseStats == null) {
            this.baseStats = new ShipStats();
        }
        return this.baseStats;
    }

    public void setBaseStats(ShipStats baseStats) {
        this.baseStats = baseStats;
    }

    @Override
    public String toString() {
        return this.classId + "(" + this.pointCost + "p)";
    }
}
