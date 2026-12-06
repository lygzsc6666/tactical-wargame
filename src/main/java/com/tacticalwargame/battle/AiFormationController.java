package com.tacticalwargame.battle;

import com.tacticalwargame.ship.FormationUtil;
import com.tacticalwargame.ship.Ship;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * AI 编队控制器：维护每方旗舰的历史航迹，让后续 AI 船沿轨迹跟随。
 * 与 BattleInstance 解耦，方便扩展巡逻、撤退、护航阵位等策略。
 */
public final class AiFormationController {

    private static final int SAMPLE_EVERY_TICKS = 5;
    private static final int MAX_TRAIL = 240;
    private static final int FOLLOW_GAP_SAMPLES = 12;

    private final Map<UUID, ArrayDeque<double[]>> trails = new HashMap<>();

    public void update(List<Ship> ships, long ticks) {
        Map<UUID, Ship> leaders = new HashMap<>();
        for (Ship ship : ships) {
            if (!ship.isAi() || !ship.isAlive()) {
                continue;
            }
            Ship current = leaders.get(ship.getOwnerId());
            if (current == null || ship.getId() < current.getId()) {
                leaders.put(ship.getOwnerId(), ship);
            }
        }

        for (Map.Entry<UUID, Ship> entry : leaders.entrySet()) {
            Ship leader = entry.getValue();
            ArrayDeque<double[]> trail = this.trails.computeIfAbsent(entry.getKey(),
                    key -> new ArrayDeque<>());
            if (ticks % SAMPLE_EVERY_TICKS == 0) {
                trail.addFirst(new double[]{leader.getPosX(), leader.getPosY()});
                while (trail.size() > MAX_TRAIL) {
                    trail.removeLast();
                }
            }

            int index = 0;
            for (Ship follower : ships) {
                if (!follower.isAi() || !follower.isAlive() || follower == leader) {
                    continue;
                }
                if (!follower.getOwnerId().equals(entry.getKey())) {
                    continue;
                }
                index++;
                int back = Math.min(trail.size() - 1, index * FOLLOW_GAP_SAMPLES);
                if (back < 0) {
                    continue;
                }
                double[] target = pointAt(trail, back);
                if (target == null) {
                    continue;
                }
                double heading = FormationUtil.headingFromVector(
                        target[0] - follower.getPosX(), target[1] - follower.getPosY());
                follower.order(heading, Math.max(20.0D, leader.getSpeed()));
            }
        }
    }

    private static double[] pointAt(ArrayDeque<double[]> trail, int index) {
        int i = 0;
        for (double[] point : trail) {
            if (i++ == index) {
                return point;
            }
        }
        return null;
    }
}
