package com.tacticalwargame.map;

/** 地图胜利条件（旧地图缺省时按纯歼灭战处理）。 */
public class VictoryConfig {

    public static final String ANNIHILATION = "ANNIHILATION";
    public static final String CONVOY = "CONVOY";
    public static final String ESCORT = "ESCORT";
    public static final String TIMED = "TIMED";

    private String type = ANNIHILATION;
    private String defender = "A";
    private int timeLimitSec = 1800;

    public String getType() {
        return this.type == null || this.type.isEmpty() ? ANNIHILATION : this.type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getDefender() {
        return this.defender == null || this.defender.isEmpty() ? "A" : this.defender;
    }

    public void setDefender(String defender) {
        this.defender = defender;
    }

    public int getTimeLimitSec() {
        return this.timeLimitSec <= 0 ? 1800 : this.timeLimitSec;
    }

    public void setTimeLimitSec(int timeLimitSec) {
        this.timeLimitSec = timeLimitSec;
    }
}
