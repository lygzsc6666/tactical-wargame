package com.tacticalwargame.client;

import com.tacticalwargame.map.MapConfig;

import java.util.List;

/** 选图界面的公共回调（Java 版 / MCEF 版都实现它）。 */
public interface MapSelectView {

    /** 服务端下发/重载地图列表。 */
    void onMapsSynced(List<MapConfig> maps);

    /** 双方选图状态同步。 */
    void onSelectionSynced(String ownMapId, String ownMapName,
                           String opponentMapId, String opponentMapName,
                           boolean bothSelected, boolean sameMapSelected);
}
