package com.tacticalwargame.ship;

/**
 * 一条战舰的同步快照（网络包与服务端→客户端传输用）。
 * 带阵位目标与血量，客户端据此画虚线、血条。
 */
public class ShipSnapshot {

    private final int id;
    private final String modelId;
    private final boolean mine;
    private final double x;
    private final double y;
    private final double heading;
    private final double speed;
    private final boolean grounded;
    private final double hullLength;

    private final boolean hasFormationTarget;
    private final double formationTargetX;
    private final double formationTargetY;
    private final double hp;
    private final double maxHp;
    private final double buoyancy;
    private final double floodRate;

    private final int mainGunCooldown;
    private final int mainGunAmmo;
    private final int torpedoAmmo;
    private final boolean ai;
    private final int visibility;
    private int fireCount;
    private String torpedoWeaponId = "";

    public ShipSnapshot(int id, String modelId, boolean mine, double x, double y,
                        double heading, double speed, boolean grounded, double hullLength,
                        boolean hasFormationTarget, double formationTargetX, double formationTargetY,
                        double hp, double maxHp) {
        this(id, modelId, mine, x, y, heading, speed, grounded, hullLength,
                hasFormationTarget, formationTargetX, formationTargetY, hp, maxHp, 0, 0, 0, false, 2, 100.0D, 0.0D);
    }

    public ShipSnapshot(int id, String modelId, boolean mine, double x, double y,
                        double heading, double speed, boolean grounded, double hullLength,
                        boolean hasFormationTarget, double formationTargetX, double formationTargetY,
                        double hp, double maxHp, int mainGunCooldown, int mainGunAmmo, int torpedoAmmo) {
        this(id, modelId, mine, x, y, heading, speed, grounded, hullLength,
                hasFormationTarget, formationTargetX, formationTargetY, hp, maxHp,
                mainGunCooldown, mainGunAmmo, torpedoAmmo, false, 2, 100.0D, 0.0D);
    }

    public ShipSnapshot(int id, String modelId, boolean mine, double x, double y,
                        double heading, double speed, boolean grounded, double hullLength,
                        boolean hasFormationTarget, double formationTargetX, double formationTargetY,
                        double hp, double maxHp, int mainGunCooldown, int mainGunAmmo, int torpedoAmmo,
                        boolean ai, int visibility, double buoyancy, double floodRate) {
        this.id = id;
        this.modelId = modelId == null ? "" : modelId;
        this.mine = mine;
        this.x = x;
        this.y = y;
        this.heading = heading;
        this.speed = speed;
        this.grounded = grounded;
        this.hullLength = hullLength;
        this.hasFormationTarget = hasFormationTarget;
        this.formationTargetX = formationTargetX;
        this.formationTargetY = formationTargetY;
        this.hp = hp;
        this.maxHp = maxHp;
        this.buoyancy = buoyancy;
        this.floodRate = floodRate;
        this.mainGunCooldown = mainGunCooldown;
        this.mainGunAmmo = mainGunAmmo;
        this.torpedoAmmo = torpedoAmmo;
        this.ai = ai;
        this.visibility = visibility;
    }

    public int getId() {
        return this.id;
    }

    public String getModelId() {
        return this.modelId;
    }

    public boolean isMine() {
        return this.mine;
    }

    public double getX() {
        return this.x;
    }

    public double getY() {
        return this.y;
    }

    public double getHeading() {
        return this.heading;
    }

    public double getSpeed() {
        return this.speed;
    }

    public boolean isGrounded() {
        return this.grounded;
    }

    public double getHullLength() {
        return this.hullLength;
    }

    public boolean hasFormationTarget() {
        return this.hasFormationTarget;
    }

    public double getFormationTargetX() {
        return this.formationTargetX;
    }

    public double getFormationTargetY() {
        return this.formationTargetY;
    }

    public double getHp() {
        return this.hp;
    }

    public double getBuoyancy() {
        return this.buoyancy;
    }

    public double getFloodRate() {
        return this.floodRate;
    }

    public double getMaxHp() {
        return this.maxHp;
    }

    public int getMainGunCooldown() {
        return this.mainGunCooldown;
    }

    public int getMainGunAmmo() {
        return this.mainGunAmmo;
    }

    public int getVisibility() {
        return this.visibility;
    }

    public int getFireCount() {
        return this.fireCount;
    }

    public void setFireCount(int fireCount) {
        this.fireCount = Math.max(0, fireCount);
    }

    public String getTorpedoWeaponId() {
        return this.torpedoWeaponId == null ? "" : this.torpedoWeaponId;
    }

    public void setTorpedoWeaponId(String torpedoWeaponId) {
        this.torpedoWeaponId = torpedoWeaponId == null ? "" : torpedoWeaponId;
    }

    public boolean isAi() {
        return this.ai;
    }

    public int getTorpedoAmmo() {
        return this.torpedoAmmo;
    }
}
