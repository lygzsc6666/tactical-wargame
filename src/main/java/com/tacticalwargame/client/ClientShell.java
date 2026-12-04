package com.tacticalwargame.client;

/**
 * 客户端在飞的炮弹：只在收到 S2C_ShellFiredPacket 时创建一次，
 * 之后完全靠本地插值渲染，不再接收坐标。
 */
public class ClientShell {

    private final long id;
    private final int attackerId;
    private final double startX;
    private final double startY;
    private final double targetX;
    private final double targetY;
    private final int flightTicks;
    private final long startGameTick;
    private final boolean torpedo;

    public ClientShell(long id, int attackerId, double startX, double startY,
                       double targetX, double targetY, int flightTicks,
                       long startGameTick, boolean torpedo) {
        this.id = id;
        this.attackerId = attackerId;
        this.startX = startX;
        this.startY = startY;
        this.targetX = targetX;
        this.targetY = targetY;
        this.flightTicks = Math.max(1, flightTicks);
        this.startGameTick = startGameTick;
        this.torpedo = torpedo;
    }

    public long getId() {
        return this.id;
    }

    public int getAttackerId() {
        return this.attackerId;
    }

    public double getStartX() {
        return this.startX;
    }

    public double getStartY() {
        return this.startY;
    }

    public double getTargetX() {
        return this.targetX;
    }

    public double getTargetY() {
        return this.targetY;
    }

    public int getFlightTicks() {
        return this.flightTicks;
    }

    public boolean isTorpedo() {
        return this.torpedo;
    }

    /** 0..1 的飞行进度，用世界 tick + partialTick 插值。 */
    public double progress(long gameTime, float partialTick) {
        double elapsed = (gameTime - this.startGameTick) + partialTick;
        return Math.max(0.0D, Math.min(1.0D, elapsed / this.flightTicks));
    }

    public boolean isDone(long gameTime) {
        return gameTime - this.startGameTick >= this.flightTicks;
    }
}
