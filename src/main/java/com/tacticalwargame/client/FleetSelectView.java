package com.tacticalwargame.client;

/**
 * 配兵界面的公共回调（Java 版 / MCEF 版都实现它）。
 * 这样网络层不需要知道当前用的是哪个 Screen。
 */
public interface FleetSelectView {

    /** 服务端对配兵组合的确认结果。 */
    void onFleetCompositionAck(boolean accepted, String reason);

    /** 双方准备状态变化。 */
    void onReadyState(boolean selfReady, boolean opponentReady);

    /** 舰船目录下发/更新。 */
    void onCatalogSynced();
}
