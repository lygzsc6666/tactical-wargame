package com.tacticalwargame.client;

import com.tacticalwargame.ship.Ship;
import com.tacticalwargame.ship.ShipSnapshot;

/**
 * 客户端单舰状态：保存上一帧快照，用线性插值平滑渲染。
 * 带阵位目标与血量，供战术海图画虚线 / 血条。
 */
public class ClientShip {

    private static final long INTERP_MS = 120L;

    private final int id;
    private final String modelId;
    private final boolean mine;
    private final double hullLength;

    private double prevX;
    private double prevY;
    private double prevHeading;
    private double x;
    private double y;
    private double heading;
    private double speed;
    private boolean grounded;

    private boolean hasFormationTarget;
    private double formationTargetX;
    private double formationTargetY;
    private double hp;
    private double maxHp;
    private double buoyancy = 100.0D;
    private double floodRate = 0.0D;
    private int mainGunCooldown;
    private int mainGunAmmo;
    private int torpedoAmmo;
    private boolean ai;
    private int visibility;
    private int fireCount;
    private String torpedoWeaponId = "";

    private long updatedAt;
    private boolean wreck;
    private long wreckUntil;

    public ClientShip(ShipSnapshot snapshot, long now) {
        this.id = snapshot.getId();
        this.modelId = snapshot.getModelId();
        this.mine = snapshot.isMine();
        this.hullLength = snapshot.getHullLength();
        this.prevX = snapshot.getX();
        this.prevY = snapshot.getY();
        this.prevHeading = snapshot.getHeading();
        this.x = snapshot.getX();
        this.y = snapshot.getY();
        this.heading = snapshot.getHeading();
        this.speed = snapshot.getSpeed();
        this.grounded = snapshot.isGrounded();
        this.hasFormationTarget = snapshot.hasFormationTarget();
        this.formationTargetX = snapshot.getFormationTargetX();
        this.formationTargetY = snapshot.getFormationTargetY();
        this.hp = snapshot.getHp();
        this.maxHp = snapshot.getMaxHp();
        this.buoyancy = snapshot.getBuoyancy();
        this.floodRate = snapshot.getFloodRate();
        this.mainGunCooldown = snapshot.getMainGunCooldown();
        this.mainGunAmmo = snapshot.getMainGunAmmo();
        this.torpedoAmmo = snapshot.getTorpedoAmmo();
        this.ai = snapshot.isAi();
        this.visibility = snapshot.getVisibility();
        this.fireCount = snapshot.getFireCount();
        this.torpedoWeaponId = snapshot.getTorpedoWeaponId();
        this.updatedAt = now;
    }

    public void update(ShipSnapshot snapshot, long now) {
        this.prevX = renderX(now);
        this.prevY = renderY(now);
        this.prevHeading = renderHeading(now);
        this.x = snapshot.getX();
        this.y = snapshot.getY();
        this.heading = snapshot.getHeading();
        this.speed = snapshot.getSpeed();
        this.grounded = snapshot.isGrounded();
        this.hasFormationTarget = snapshot.hasFormationTarget();
        this.formationTargetX = snapshot.getFormationTargetX();
        this.formationTargetY = snapshot.getFormationTargetY();
        this.hp = snapshot.getHp();
        this.maxHp = snapshot.getMaxHp();
        this.buoyancy = snapshot.getBuoyancy();
        this.floodRate = snapshot.getFloodRate();
        this.mainGunCooldown = snapshot.getMainGunCooldown();
        this.mainGunAmmo = snapshot.getMainGunAmmo();
        this.torpedoAmmo = snapshot.getTorpedoAmmo();
        this.ai = snapshot.isAi();
        this.visibility = snapshot.getVisibility();
        this.fireCount = snapshot.getFireCount();
        this.torpedoWeaponId = snapshot.getTorpedoWeaponId();
        this.updatedAt = now;
    }

    private double alpha(long now) {
        double t = (now - this.updatedAt) / (double) INTERP_MS;
        if (t < 0.0D) {
            return 0.0D;
        }
        return Math.min(1.0D, t);
    }

    public double renderX(long now) {
        return this.prevX + (this.x - this.prevX) * alpha(now);
    }

    public double renderY(long now) {
        return this.prevY + (this.y - this.prevY) * alpha(now);
    }

    public double renderHeading(long now) {
        double diff = Ship.normalizeAngle(this.heading - this.prevHeading);
        return Ship.normalizeAngle(this.prevHeading + diff * alpha(now));
    }

    public int getId() {
        return this.id;
    }

    public String getModelId() {
        return this.modelId;
    }

    public String getClassId() {
        return CatalogClientState.classId(this.modelId);
    }

    public String getDisplayName() {
        return CatalogClientState.displayName(this.modelId);
    }

    public int getPointCost() {
        return CatalogClientState.pointCost(this.modelId);
    }

    public boolean isMine() {
        return this.mine;
    }

    public double getHullLength() {
        return this.hullLength;
    }

    /** 舰宽（米）：与 Ship 保持一致，按舰长 1/8。 */
    public double getBeamWidth() {
        return this.hullLength / 8.0D;
    }

    public boolean isGrounded() {
        return this.grounded;
    }

    public boolean isWreck() {
        return this.wreck;
    }

    public long getWreckUntil() {
        return this.wreckUntil;
    }

    /** 标记为残骸：保留 3 秒后由 ClientBattleState 清掉。 */
    public void markWreck(long now) {
        this.wreck = true;
        this.wreckUntil = now + 3000L;
        this.speed = 0.0D;
    }

    public double getSpeed() {
        return this.speed;
    }

    public double getX() {
        return this.x;
    }

    public double getY() {
        return this.y;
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

    public String getTorpedoWeaponId() {
        return this.torpedoWeaponId;
    }

    public boolean isAi() {
        return this.ai;
    }

    public int getTorpedoAmmo() {
        return this.torpedoAmmo;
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

    public double hpRatio() {
        return this.maxHp <= 0.0D ? 0.0D : Math.max(0.0D, Math.min(1.0D, this.hp / this.maxHp));
    }
}
