package com.tacticalwargame.battle;

import com.tacticalwargame.map.MapConfig;
import com.tacticalwargame.map.MapGeometry;
import com.tacticalwargame.ship.Ship;

import java.util.List;
import java.util.UUID;

/**
 * 探测服务：把“雷达 / 目视 / 岛屿遮挡”从 BattleInstance 里拆出来。
 * 纯函数，无状态，方便单测与后续扩展（照明弹、侦察机、共享视野）。
 */
public final class DetectionService {

    public static final int NONE = 0;
    public static final int RADAR = 1;
    public static final int VISUAL = 2;

    private DetectionService() {
    }

    /**
     * @return 0 = 未发现，1 = 仅雷达，2 = 目视确认
     */
    public static int level(UUID viewer, Ship target, List<Ship> ships,
                            MapConfig map, boolean night) {
        int best = NONE;
        for (Ship own : ships) {
            if (!own.getOwnerId().equals(viewer) || !own.isAlive()) {
                continue;
            }
            double dx = own.getPosX() - target.getPosX();
            double dy = own.getPosY() - target.getPosY();
            double d = Math.sqrt(dx * dx + dy * dy);

            boolean blocked = MapGeometry.doesLineHitAnyIsland(map,
                    own.getPosX(), own.getPosY(), target.getPosX(), target.getPosY());

            double max = night ? own.getStats().getEffectiveNightVisualRange()
                    : own.getStats().getEffectiveDayVisualRange();
            if (max <= 0.0D) {
                continue;
            }
            int level;
            if (d <= max * 0.40D) {
                level = 4;                       // FULL：绝对目视
            } else if (d <= max * 0.65D) {
                level = 3;                       // UNKNOWN：可辨认
            } else if (d <= max) {
                level = 2;                       // DOT：最远目视
            } else {
                level = NONE;
            }
            if (blocked) {
                // 本次不做雷达穿透：躲在岛后一律看不见
                level = NONE;
            }
            best = Math.max(best, level);
        }
        return best;
    }

    /** 叠加水上侦察机的探测：巡逻 10km 给 FULL，高空 30km 给 UNKNOWN。 */
    public static int level(UUID viewer, Ship target, List<Ship> ships,
                            java.util.List<ReconPlane> planes, MapConfig map, boolean night) {
        int best = level(viewer, target, ships, map, night);
        if (planes == null) {
            return best;
        }
        for (ReconPlane plane : planes) {
            if (!plane.isAlive() || !plane.getOwner().equals(viewer)) {
                continue;
            }
            double dx = plane.getX() - target.getPosX();
            double dy = plane.getY() - target.getPosY();
            if (Math.hypot(dx, dy) <= plane.detectionRadius()) {
                best = Math.max(best, plane.detectionLevel());
            }
        }
        return best;
    }

    public static boolean spotted(UUID viewer, Ship target, List<Ship> ships,
                                  MapConfig map, boolean night) {
        return level(viewer, target, ships, map, night) != NONE;
    }
}
