package com.tacticalwargame.battle;

import com.tacticalwargame.map.MapConfig;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 一局对战：双方玩家 / 当前选中的地图 / 选图状态 / 配兵 / 国家。
 */
public class BattleSession {

    private final UUID playerA;
    private final UUID playerB;
    private MapConfig map;

    private String nationA = "";
    private String nationB = "";

    public BattleSession(UUID playerA, UUID playerB) {
        this.playerA = playerA;
        this.playerB = playerB;
    }

    public UUID getPlayerA() {
        return this.playerA;
    }

    public UUID getPlayerB() {
        return this.playerB;
    }

    public boolean involves(UUID playerId) {
        return playerId != null && (playerId.equals(this.playerA) || playerId.equals(this.playerB));
    }

    public UUID opponentOf(UUID playerId) {
        if (this.playerA.equals(playerId)) {
            return this.playerB;
        }
        if (this.playerB.equals(playerId)) {
            return this.playerA;
        }
        return null;
    }

    public MapConfig getMap() {
        return this.map;
    }

    public void setMap(MapConfig map) {
        this.map = map;
    }

    // ---------------------------------------------------------------- 国家（阶段预留）

    public String getNationA() {
        return this.nationA;
    }

    public String getNationB() {
        return this.nationB;
    }

    public void setNation(UUID playerId, String nationId) {
        if (this.playerA.equals(playerId)) {
            this.nationA = nationId == null ? "" : nationId;
        } else if (this.playerB.equals(playerId)) {
            this.nationB = nationId == null ? "" : nationId;
        }
    }

    /** 自动分配：双方都用目录里的第一个国家。 */
    public void assignDefaultNations(String nationId) {
        this.nationA = nationId == null ? "" : nationId;
        this.nationB = nationId == null ? "" : nationId;
    }

    public String getNationOf(UUID playerId) {
        if (this.playerA.equals(playerId)) {
            return this.nationA;
        }
        if (this.playerB.equals(playerId)) {
            return this.nationB;
        }
        return "";
    }

    // ---------------------------------------------------------------- 选图 / 配兵 / 就绪

    private String selectedMapIdA;
    private String selectedMapIdB;
    private final List<String> fleetA = new ArrayList<>();
    private final List<String> fleetB = new ArrayList<>();
    private final List<Double> ammoLoadsA = new ArrayList<>();
    private final List<Double> ammoLoadsB = new ArrayList<>();
    private boolean readyA;
    private boolean readyB;
    private boolean started;
    /** 单人调试靶场：对手是伪造的，选图/就绪自动补齐。 */
    private boolean debug;

    public String getSelectedMapA() {
        return this.selectedMapIdA;
    }

    public String getSelectedMapB() {
        return this.selectedMapIdB;
    }

    public void selectMap(UUID playerId, String mapId) {
        if (this.playerA.equals(playerId)) {
            this.selectedMapIdA = mapId;
        } else if (this.playerB.equals(playerId)) {
            this.selectedMapIdB = mapId;
        }
    }

    public boolean bothSelected() {
        return this.selectedMapIdA != null && this.selectedMapIdB != null;
    }

    public boolean sameMapSelected() {
        return this.selectedMapIdA != null && this.selectedMapIdA.equals(this.selectedMapIdB);
    }

    /** 双方都选好之后以 A 的选择为准。 */
    public String resolvedMapId() {
        if (this.selectedMapIdA == null) {
            return this.selectedMapIdB;
        }
        return this.selectedMapIdA;
    }

    public boolean isReady(UUID playerId) {
        if (this.playerA.equals(playerId)) {
            return this.readyA;
        }
        if (this.playerB.equals(playerId)) {
            return this.readyB;
        }
        return false;
    }

    /** 写入型号 id 列表（来自 ShipCatalog）。 */
    public void setFleet(UUID playerId, List<String> modelIds) {
        if (this.playerA.equals(playerId)) {
            this.fleetA.clear();
            if (modelIds != null) {
                this.fleetA.addAll(modelIds);
            }
        } else if (this.playerB.equals(playerId)) {
            this.fleetB.clear();
            if (modelIds != null) {
                this.fleetB.addAll(modelIds);
            }
        }
    }

    public List<String> getFleet(UUID playerId) {
        if (this.playerA.equals(playerId)) {
            return this.fleetA;
        }
        if (this.playerB.equals(playerId)) {
            return this.fleetB;
        }
        return List.of();
    }

    public boolean hasFleet(UUID playerId) {
        return !getFleet(playerId).isEmpty();
    }

    /** 仅置标记；配兵内容由 {@link #setFleet} 先写入。 */
    public void setReady(UUID playerId) {
        setReady(playerId, true);
    }

    public void setReady(UUID playerId, boolean value) {
        if (this.playerA.equals(playerId)) {
            this.readyA = value;
        } else if (this.playerB.equals(playerId)) {
            this.readyB = value;
        }
    }

    public boolean bothReady() {
        return this.readyA && this.readyB;
    }

    public List<String> getFleetA() {
        return this.fleetA;
    }

    public List<String> getFleetB() {
        return this.fleetB;
    }

    public void setAmmoLoads(UUID playerId, List<Double> loads) {
        if (this.playerA.equals(playerId)) {
            this.ammoLoadsA.clear();
            if (loads != null) {
                this.ammoLoadsA.addAll(loads);
            }
        } else if (this.playerB.equals(playerId)) {
            this.ammoLoadsB.clear();
            if (loads != null) {
                this.ammoLoadsB.addAll(loads);
            }
        }
    }

    public List<Double> getAmmoLoadsA() {
        return this.ammoLoadsA;
    }

    public List<Double> getAmmoLoadsB() {
        return this.ammoLoadsB;
    }

    public boolean isStarted() {
        return this.started;
    }

    public boolean isDebug() {
        return this.debug;
    }

    public void setDebug(boolean debug) {
        this.debug = debug;
    }

    public void setStarted(boolean started) {
        this.started = started;
    }
}
