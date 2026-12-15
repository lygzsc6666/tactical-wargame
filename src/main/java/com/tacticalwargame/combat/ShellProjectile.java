package com.tacticalwargame.combat;

/**
 * 一发在飞的炮弹/鱼雷（服务端权威）。
 *
 * <p>网络同步只发一次 {@code S2C_ShellFiredPacket}（起点、落点、飞行总 tick），
 * 客户端自己插值；服务端只在 {@link #tick()} 归零的那一 tick 做命中判定。</p>
 */
public class ShellProjectile {

    /** 主炮弹速（米/秒）。 */
    public static final double MAIN_GUN_SPEED = 800.0D;
    /** 鱼雷航速（米/秒）。 */
    public static final double TORPEDO_SPEED = 45.0D;

    private final long id;
    private final int attackerId;
    private final java.util.UUID ownerId;
    private final int targetId;
    private final FireWeaponType weapon;
    private final String weaponId;

    private final double startX;
    private final double startY;
    private final double waterX;
    private double impactX;
    private double entryY = Double.NaN;
    private boolean entrySet = false;
    private boolean forcedDeck = false;
    private double entryHeight = 0.0D;
    private final double waterY;
    private double impactY;
    private final int flightTicks;

    private long salvoId;
    private double impactAngleDeg;
    private double impactSpeed;
    private float[] curve;

    private int remainingTicks;
    private boolean resolved;
    private boolean hit;
    private double damage;

    public ShellProjectile(long id, int attackerId, java.util.UUID ownerId, int targetId,
                           FireWeaponType weapon, String weaponId, double startX, double startY,
                           double impactX, double impactY, int flightTicks) {
        this.id = id;
        this.attackerId = attackerId;
        this.ownerId = ownerId;
        this.targetId = targetId;
        this.weapon = weapon;
        this.weaponId = weaponId == null ? "" : weaponId;
        this.startX = startX;
        this.startY = startY;
        this.impactX = impactX;
        this.impactY = impactY;
        this.waterX = impactX;
        this.waterY = impactY;
        this.flightTicks = Math.max(1, flightTicks);
        this.remainingTicks = this.flightTicks;
    }

    /** @return true 表示这一 tick 落地，需要结算 */
    public boolean tick() {
        if (this.resolved) {
            return false;
        }
        this.remainingTicks--;
        return this.remainingTicks <= 0;
    }

    /** 记录弹道解算结果（落角、落速），供结算与战报使用。 */
    public void setBallistics(double angleDeg, double speed) {
        this.impactAngleDeg = angleDeg;
        this.impactSpeed = speed;
    }

    public double getImpactAngleDeg() {
        return this.impactAngleDeg;
    }

    public double getImpactSpeed() {
        return this.impactSpeed;
    }

    public void setCurve(float[] curve) {
        this.curve = curve;
    }

    public float[] getCurve() {
        return this.curve;
    }

    public long getSalvoId() {
        return this.salvoId;
    }

    public void setSalvoId(long salvoId) {
        this.salvoId = salvoId;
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

    public int getTargetId() {
        return this.targetId;
    }

    public FireWeaponType getWeapon() {
        return this.weapon;
    }

    public String getWeaponId() {
        return this.weaponId;
    }

    public double getStartX() {
        return this.startX;
    }

    public double getStartY() {
        return this.startY;
    }

    public double getWaterX() {
        return this.waterX;
    }

    public double getWaterY() {
        return this.waterY;
    }

    public void setEntry(double x, double y, boolean deck, double height) {
        this.impactX = x;
        this.entryY = y;
        this.entrySet = true;
        this.forcedDeck = deck;
        this.entryHeight = height;
    }

    public double getEntryHeight() {
        return this.entryHeight;
    }

    public boolean isForcedDeck() {
        return this.forcedDeck;
    }

    public double getImpactX() {
        return this.impactX;
    }

    public double getImpactY() {
        return this.entrySet ? this.entryY : this.impactY;
    }

    public int getFlightTicks() {
        return this.flightTicks;
    }

    public int getRemainingTicks() {
        return this.remainingTicks;
    }

    public boolean isResolved() {
        return this.resolved;
    }

    public boolean isHit() {
        return this.hit;
    }

    public double getDamage() {
        return this.damage;
    }

    public void resolve(boolean hit, double damage) {
        this.resolved = true;
        this.hit = hit;
        this.damage = damage;
    }

    /** 按武器类型换算飞行 tick。 */
    public static int flightTicksFor(FireWeaponType weapon, double distance) {
        double speed = weapon == FireWeaponType.TORPEDO ? TORPEDO_SPEED : MAIN_GUN_SPEED;
        double seconds = Math.max(0.0D, distance) / speed;
        return Math.max(1, (int) Math.round(seconds * 20.0D));
    }
}
