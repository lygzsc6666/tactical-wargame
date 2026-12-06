package com.tacticalwargame.battle;

import java.util.UUID;

/** 水上侦察机：绕盘旋点飞行，提供探测。可被击落（现在还没有防空）。 */
public final class ReconPlane {

    public static final long FLIGHT_TICKS = 12000L;  // 10 分钟
    public static final double SPEED = 100.0D;       // m/s ≈ 360 km/h
    public static final double PATROL_RADIUS = 10000.0D;
    public static final double HIGH_RADIUS = 30000.0D;
    public static final double ORBIT_RADIUS = 2000.0D;

    private static final java.util.concurrent.atomic.AtomicInteger NEXT_ID =
            new java.util.concurrent.atomic.AtomicInteger(1);

    private final int id = NEXT_ID.getAndIncrement();
    private final UUID owner;
    private final int originShipId;
    private final double centerX;
    private final double centerY;
    private final long launchTick;
    private boolean highAltitude;
    private boolean alive = true;
    private double x;
    private double y;

    public ReconPlane(UUID owner, int originShipId, double startX, double startY,
                      double centerX, double centerY, long launchTick, boolean highAltitude) {
        this.owner = owner;
        this.originShipId = originShipId;
        this.x = startX;
        this.y = startY;
        this.centerX = centerX;
        this.centerY = centerY;
        this.launchTick = launchTick;
        this.highAltitude = highAltitude;
    }

    public void tick(long ticks, double dt) {
        if (!this.alive) {
            return;
        }
        if (ticks - this.launchTick > FLIGHT_TICKS) {
            this.alive = false;
            return;
        }
        double angle = (ticks - this.launchTick) * 0.0015D;
        double tx = this.centerX + Math.cos(angle) * ORBIT_RADIUS;
        double ty = this.centerY + Math.sin(angle) * ORBIT_RADIUS;
        double dx = tx - this.x;
        double dy = ty - this.y;
        double dist = Math.hypot(dx, dy);
        if (dist > 1.0D) {
            double step = Math.min(dist, SPEED * dt);
            this.x += dx / dist * step;
            this.y += dy / dist * step;
        }
    }

    public int getId() { return this.id; }
    public int getOriginShipId() { return this.originShipId; }
    public long getLaunchTick() { return this.launchTick; }
    public long remainingTicks(long ticks) { return Math.max(0L, FLIGHT_TICKS - (ticks - this.launchTick)); }
    public UUID getOwner() { return this.owner; }
    public double getX() { return this.x; }
    public double getY() { return this.y; }
    public double getCenterX() { return this.centerX; }
    public double getCenterY() { return this.centerY; }
    public boolean isHighAltitude() { return this.highAltitude; }
    public void setHighAltitude(boolean highAltitude) { this.highAltitude = highAltitude; }
    public boolean isAlive() { return this.alive; }
    public void shootDown() { this.alive = false; }

    /** 该飞机能提供的探测半径。 */
    public double detectionRadius() {
        return this.highAltitude ? HIGH_RADIUS : PATROL_RADIUS;
    }

    /** 高空只能给红叉（UNKNOWN），巡逻可给 FULL。 */
    public int detectionLevel() {
        return this.highAltitude ? 3 : 4;
    }
}
