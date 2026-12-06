package com.tacticalwargame.battle;

import com.tacticalwargame.map.VictoryConfig;

/**
 * 任务胜负规则：护送 / 拦截 / 限时。
 * 纯函数，返回 -1 表示未结束，0 = A 方胜，1 = B 方胜。
 */
public final class MissionRules {

    private MissionRules() {
    }

    public static int winner(VictoryConfig victory, int transportTotal,
                             int transportsAlive, long ticks) {
        if (victory == null) {
            return -1;
        }
        String type = victory.getType();
        boolean convoy = VictoryConfig.CONVOY.equals(type) || VictoryConfig.ESCORT.equals(type);
        boolean defenderIsA = "A".equalsIgnoreCase(victory.getDefender());

        if (convoy && transportTotal > 0 && transportsAlive == 0) {
            return defenderIsA ? 1 : 0;
        }
        if (ticks >= (long) victory.getTimeLimitSec() * 20L
                && (VictoryConfig.TIMED.equals(type) || convoy)) {
            return defenderIsA ? 0 : 1;
        }
        return -1;
    }

    public static String reason(VictoryConfig victory, int transportTotal, int transportsAlive) {
        if (victory == null) {
            return "";
        }
        String type = victory.getType();
        boolean convoy = VictoryConfig.CONVOY.equals(type) || VictoryConfig.ESCORT.equals(type);
        if (convoy && transportTotal > 0 && transportsAlive == 0) {
            return "运输船全部被击沉";
        }
        return "时间到";
    }
}
