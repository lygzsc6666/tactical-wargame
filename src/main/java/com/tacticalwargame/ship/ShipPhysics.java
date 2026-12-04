package com.tacticalwargame.ship;

import com.tacticalwargame.core.math.MotionMath;
import com.tacticalwargame.core.math.MotionResult;
import com.tacticalwargame.core.math.SimplePose;
import com.tacticalwargame.core.math.TerrainChecker;
import com.tacticalwargame.map.MapConfig;
import com.tacticalwargame.map.MapGeometry;

/**
 * 适配层：把 Ship 实体转成 {@link SimplePose}，调用纯数学的
 * {@link MotionMath} 做位移积分，再把结果写回实体。
 *
 * <p>地形查询通过 {@link TerrainChecker} 回调注入，core 层不认识 MapConfig。</p>
 */
public final class ShipPhysics {

    /** 撞岛后锁死 40 tick（2 秒）。 */
    public static final int GROUND_DURATION_TICKS = 40;
    /** 与阵位的“硬贴合”距离。 */
    public static final double SNAP_DISTANCE = 10.0D;
    /** 进入减速微调的距离。 */
    public static final double APPROACH_DISTANCE = 50.0D;
    /** 编队期间允许相对舰队航向的最大偏转。 */
    private static final double MAX_FORMATION_DEVIATION = 35.0D;
    /** 超过这个距离就允许直奔阵位（低速），否则会绕着阵位转圈。 */
    private static final double REPOSITION_RANGE = 800.0D;
    /** 离边界多少米就开始压速度。 */
    private static final double BORDER_MARGIN = 400.0D;
    /** 编队时转向速度倍率。 */
    private static final double FORMATION_TURN_FACTOR = 1.2D;

    private ShipPhysics() {
    }

    public static void step(Ship ship, MapConfig map, double dt, long currentTick) {
        if (ship == null || !ship.isAlive() || dt <= 0.0D) {
            return;
        }
        // 靶船：完全冻结，但仍参与受击结算
        if (ship.isDummy()) {
            ship.setSpeed(0.0D);
            return;
        }

        TerrainChecker terrain = terrainFor(map);

        // 搁浅期间：原地半速转向，不位移
        if (ship.isGrounded(currentTick)) {
            double target = ship.hasFormationTarget()
                    ? ship.getFormationTargetHeading() : ship.getTargetHeading();
            MotionResult held = MotionMath.step(poseOf(ship), target, 0.0D,
                    ship.getStats().getTurnRate() * 0.5D,
                    ship.getStats().getAcceleration(), dt, null);
            ship.setHeading(held.newPose().heading());
            ship.setSpeed(0.0D);
            return;
        }

        boolean formationLeader = Math.abs(ship.getFormationOffsetX()) < 0.5D
                && Math.abs(ship.getFormationOffsetY()) < 0.5D;

        double desiredHeading;
        double desiredSpeed;
        double turnRate = ship.getStats().getTurnRate();

        if (ship.hasFormationTarget() && !formationLeader) {
            double dx = ship.getFormationTargetX() - ship.getPosX();
            double dy = ship.getFormationTargetY() - ship.getPosY();
            double dist = Math.hypot(dx, dy);

            double fleetHeading = ship.getFormationHeading();
            double fleetSpeed = ship.getFormationFleetSpeed() > 0.0D
                    ? ship.getFormationFleetSpeed()
                    : ship.getStats().getMaxSpeed();

            if (dist <= 2.0D) {
                ship.setPosition(ship.getFormationTargetX(), ship.getFormationTargetY());
                ship.setSpeed(Math.min(fleetSpeed,
                        ship.getSpeed() + ship.getStats().getAcceleration() * dt));
                ship.setHeading(fleetHeading);
                return;
            }

            double slotHeading = FormationUtil.headingFromVector(dx, dy);
            double deviation = Ship.normalizeAngle(slotHeading - fleetHeading);
            double absDeviation = Math.abs(deviation);
            double maxSpeed = ship.getStats().getMaxSpeed();

            if (dist > REPOSITION_RANGE) {
                desiredHeading = slotHeading;
                desiredSpeed = Math.min(maxSpeed, fleetSpeed + 40.0D);
            } else if (absDeviation > MAX_FORMATION_DEVIATION) {
                desiredHeading = slotHeading;
                desiredSpeed = Math.min(fleetSpeed, 25.0D);
            } else if (dist > APPROACH_DISTANCE) {
                desiredHeading = fleetHeading + deviation;
                desiredSpeed = Math.min(maxSpeed, fleetSpeed + Math.min(50.0D, dist * 0.3D));
            } else {
                desiredHeading = slotHeading;
                desiredSpeed = Math.min(fleetSpeed, Math.max(8.0D, dist * 0.5D));
            }

            if (dist <= APPROACH_DISTANCE) {
                ship.setSpeed(ship.getSpeed() * 0.9D);
            }
            turnRate *= FORMATION_TURN_FACTOR;
        } else {
            desiredHeading = ship.getTargetHeading();
            desiredSpeed = ship.getTargetSpeed();
        }

        MotionResult result = MotionMath.step(poseOf(ship), desiredHeading, desiredSpeed,
                turnRate, ship.getStats().getAcceleration(), dt, terrain);

        SimplePose next = result.newPose();
        ship.setPosition(next.x(), next.y());
        ship.setHeading(next.heading());
        ship.setSpeed(next.speed());

        if (result.isGrounded()) {
            // 编队途中撞岛：放弃阵位，避免和地形死磕
            ship.clearFormationTarget();
            ship.ground(currentTick, GROUND_DURATION_TICKS);
            return;
        }

        clampToWorld(ship, map);
    }

    private static SimplePose poseOf(Ship ship) {
        return new SimplePose(ship.getPosX(), ship.getPosY(), ship.getHeading(), ship.getSpeed());
    }

    /** 适配层：把 MapConfig 桥接成纯坐标回调。 */
    private static TerrainChecker terrainFor(MapConfig map) {
        if (map == null) {
            return (x, y) -> true;
        }
        return new TerrainChecker() {
            @Override
            public boolean canMoveTo(double x, double y) {
                return map.isInsideWorld(x, y) && !MapGeometry.isPointInAnyIsland(map, x, y);
            }

            @Override
            public boolean lineIntersectsTerrain(double startX, double startY,
                                                 double endX, double endY) {
                return MapGeometry.doesLineHitAnyIsland(map, startX, startY, endX, endY);
            }
        };
    }

    private static void clampToWorld(Ship ship, MapConfig map) {
        if (map == null) {
            return;
        }
        double min = map.minX() + BORDER_MARGIN;
        double max = map.maxX() - BORDER_MARGIN;
        double x = Math.max(min, Math.min(max, ship.getPosX()));
        double y = Math.max(min, Math.min(max, ship.getPosY()));
        if (x != ship.getPosX() || y != ship.getPosY()) {
            ship.setPosition(x, y);
            ship.setSpeed(ship.getSpeed() * 0.5D);
        }
    }
}
