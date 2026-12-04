package com.tacticalwargame.ship;

/**
 * 舰队阵型。id 用于网络传输与配置，displayName 用于 UI。
 * 数量限制：单纵/单横任意数量；梯形 >= 2；复纵/轮形 >= 4。
 */
public enum FormationType {

    LINE_AHEAD("line_ahead", "单纵阵", 1),
    DOUBLE_LINE("double_line", "复纵阵", 4),
    RING("ring", "轮形阵", 4),
    ECHELON("echelon", "梯形阵", 2),
    LINE_ABREAST("line_abreast", "单横阵", 1);

    private final String id;
    private final String displayName;
    private final int minShips;

    FormationType(String id, String displayName, int minShips) {
        this.id = id;
        this.displayName = displayName;
        this.minShips = minShips;
    }

    public String getId() {
        return this.id;
    }

    public String getDisplayName() {
        return this.displayName;
    }

    public int getMinShips() {
        return this.minShips;
    }

    public boolean allows(int shipCount) {
        return shipCount >= this.minShips;
    }

    public static FormationType byId(String id) {
        for (FormationType type : values()) {
            if (type.id.equals(id)) {
                return type;
            }
        }
        return null;
    }
}
