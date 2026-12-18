package com.tacticalwargame.ship;

/**
 * 配兵条目：兵种模型 id（过渡期直接填 {@link ShipType#getId()}）+ 数量。
 */
public class SelectedShip {

    private final String modelId;
    private final int count;
    private final double ammoLoad;

    public SelectedShip(String modelId, int count) {
        this(modelId, count, 1.0D);
    }

    public SelectedShip(String modelId, int count, double ammoLoad) {
        this.modelId = modelId == null ? "" : modelId;
        this.count = count;
        this.ammoLoad = Math.max(0.1D, Math.min(1.0D, ammoLoad));
    }

    public String getModelId() {
        return this.modelId;
    }

    public int getCount() {
        return this.count;
    }

    public double getAmmoLoad() {
        return this.ammoLoad;
    }

    @Override
    public String toString() {
        return this.modelId + " x" + this.count;
    }
}
