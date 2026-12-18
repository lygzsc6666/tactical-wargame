package com.tacticalwargame.client;

import com.tacticalwargame.network.packet.S2C_ShellFiredPacket;
import com.tacticalwargame.network.packet.S2C_ShellImpactPacket;

/**
 * 海图视图的公共回调（Java 版 / MCEF 版都实现）。
 *
 * <p>默认的 packet 方法负责拆包，具体视图只需要处理坐标与命中信息。</p>
 */
public interface TacticalMapView {

    void onShellFired(double startX, double startY, double targetX, double targetY, int flightTicks);

    default void onShellFiredFrom(int attackerId, double startX, double startY,
                                  double targetX, double targetY, int flightTicks,
                                  boolean torpedo) {
        onShellFired(startX, startY, targetX, targetY, flightTicks);
    }

    default void onShellFiredCurve(int attackerId, double startX, double startY,
                                   double targetX, double targetY, int flightTicks,
                                   boolean torpedo, float[] curve) {
        onShellFiredFrom(attackerId, startX, startY, targetX, targetY, flightTicks, torpedo);
    }

    default void onShellFiredCurve(long id, int attackerId, double startX, double startY,
                                   double targetX, double targetY, int flightTicks,
                                   boolean torpedo, float[] curve) {
        onShellFiredCurve(attackerId, startX, startY, targetX, targetY, flightTicks, torpedo, curve);
    }

    default void onShellFiredCurve(long id, int attackerId, double startX, double startY,
                                   double targetX, double targetY, int flightTicks,
                                   boolean torpedo, float[] curve,
                                   double weakM, double strongM, double wakeScale) {
        onShellFiredCurve(id, attackerId, startX, startY, targetX, targetY, flightTicks, torpedo, curve);
    }

    default void onShellImpact(long id, double x, double y, boolean hit, double damage) {
        onShellImpact(x, y, hit, damage);
    }

    void onShellImpact(double x, double y, boolean hit, double damage);

    /** 战斗日志文本。 */
    default void onPlanes(java.util.List<com.tacticalwargame.network.packet.S2C_SyncPlanesPacket.Entry> planes) {
    }

    default void onFireResult(java.util.List<String> failures) {
    }

    default void onBattleLog(String line) {
    }

    default void onShellFiredPacket(S2C_ShellFiredPacket msg) {
        onShellFired(msg.startX(), msg.startY(), msg.targetX(), msg.targetY(), msg.flightTicks());
    }

    default void onShellImpactPacket(S2C_ShellImpactPacket msg) {
        onShellImpact(msg.x(), msg.y(), msg.hit(), msg.damage());
    }
}
