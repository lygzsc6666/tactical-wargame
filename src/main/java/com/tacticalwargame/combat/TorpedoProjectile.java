package com.tacticalwargame.combat;

/**
 * 鱼雷（服务端权威，直线航行）。
 * 与炮弹分离：没有弹道/落角/引信，只按航向、航速、射程和定深前进。
 */
public class TorpedoProjectile {

    private final long id;
    private final int attackerId;
    private final java.util.UUID ownerId;
    private final String weaponId;
    private final long salvoId;

    private double x;
    private double y;
    private double dirX;
    private double dirY;
    private final double speedMps;
    private final double maxRangeM;
    private final double depthM;
    private final double warheadKg;
    private double traveledM;
    private boolean expired;
    private int delayTicks;
    private double launchMountX = 0.5D;
    private double launchMountY = 0.0D;
    private double launchTubeOffsetM = 0.0D;
    private double launchRelativeBearingDeg = 0.0D;

    public TorpedoProjectile(long id, int attackerId, java.util.UUID ownerId, String weaponId,
                             long salvoId, double startX, double startY,
                             double dirX, double dirY, double speedMps, double maxRangeM,
                             double depthM, double warheadKg, int delayTicks) {
        this.id = id;
        this.attackerId = attackerId;
        this.ownerId = ownerId;
        this.weaponId = weaponId == null ? "" : weaponId;
        this.salvoId = salvoId;
        this.x = startX;
        this.y = startY;
        double len = Math.max(1.0E-6D, Math.hypot(dirX, dirY));
        this.dirX = dirX / len;
        this.dirY = dirY / len;
        this.speedMps = Math.max(0.5D, speedMps);
        this.maxRangeM = Math.max(1.0D, maxRangeM);
        this.depthM = Math.max(0.0D, depthM);
        this.warheadKg = Math.max(1.0D, warheadKg);
        this.delayTicks = Math.max(0, delayTicks);
    }

    public int getDelayTicks() {
        return this.delayTicks;
    }

    public void decrementDelay() {
        if (this.delayTicks > 0) {
            this.delayTicks--;
        }
    }

    /** 记录发射管几何：到发射时按舰船当前位置/航向重新计算起点和方向。 */
    public void setLaunchGeometry(double mountFracX, double mountFracY, double tubeOffsetM,
                                  double relativeBearingDeg) {
        this.launchMountX = mountFracX;
        this.launchMountY = mountFracY;
        this.launchTubeOffsetM = tubeOffsetM;
        this.launchRelativeBearingDeg = relativeBearingDeg;
    }

    /** 按舰船当前姿态定位发射管并把角度转成世界方向。 */
    public void launchFromShip(com.tacticalwargame.ship.Ship launcher) {
        if (launcher == null) {
            return;
        }
        double h = Math.toRadians(launcher.getHeading());
        double fx = Math.sin(h), fy = -Math.cos(h);
        double bx = Math.cos(h), by = Math.sin(h);
        double along = (this.launchMountX - 0.5D) * launcher.getHullLength();
        double lat = this.launchMountY * launcher.getBeamWidth() * 0.5D + this.launchTubeOffsetM;
        this.x = launcher.getPosX() + fx * along + bx * lat;
        this.y = launcher.getPosY() + fy * along + by * lat;
        double a = Math.toRadians(launcher.getHeading() + this.launchRelativeBearingDeg);
        this.dirX = Math.sin(a);
        this.dirY = -Math.cos(a);
    }

    /** @return true 表示到达最大航程，应移除 */
    public boolean tick(double dt) {
        if (this.expired) {
            return true;
        }
        double step = this.speedMps * Math.max(0.0D, dt);
        this.x += this.dirX * step;
        this.y += this.dirY * step;
        this.traveledM += step;
        if (this.traveledM >= this.maxRangeM) {
            this.expired = true;
            return true;
        }
        return false;
    }

    public long getId() {
        return this.id;
    }

    public int getAttackerId() {
        return this.attackerId;
    }

    public java.util.UUID getOwnerId() {
        return this.ownerId;
    }

    public String getWeaponId() {
        return this.weaponId;
    }

    public long getSalvoId() {
        return this.salvoId;
    }

    public double getX() {
        return this.x;
    }

    public double getY() {
        return this.y;
    }

    public double getDirX() {
        return this.dirX;
    }

    public double getDirY() {
        return this.dirY;
    }

    public double getSpeedMps() {
        return this.speedMps;
    }

    public double getMaxRangeM() {
        return this.maxRangeM;
    }

    public double getDepthM() {
        return this.depthM;
    }

    public double getWarheadKg() {
        return this.warheadKg;
    }

    public double getTraveledM() {
        return this.traveledM;
    }
}
