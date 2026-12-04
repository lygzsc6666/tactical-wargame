package com.tacticalwargame.ship;

/**
 * 配兵条目：兵种模型 id（过渡期直接填 {@link ShipType#getId()}）+ 数量。
 */
public class SelectedShip {

    private final String modelId;
    private final int count;

    public SelectedShip(String modelId, int count) {
        this.modelId = modelId == null ? "" : modelId;
        this.count = count;
    }

    public String getModelId() {
        return this.modelId;
    }

    public int getCount() {
        return this.count;
    }

    @Override
    public String toString() {
        return this.modelId + " x" + this.count;
    }
}
