package com.tacticalwargame.client;

import com.tacticalwargame.map.MapConfig;
import com.tacticalwargame.ship.ShipSnapshot;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 客户端战斗状态：当前地图（战场坐标系）、自己属于哪一方、可见舰船、在飞炮弹。
 */
public final class ClientBattleState {

    private static MapConfig map;
    private static int side;
    private static final Map<Integer, ClientShip> SHIPS = new LinkedHashMap<>();
    private static final Map<Long, ClientShell> SHELLS = new LinkedHashMap<>();

    private ClientBattleState() {
    }

    public static void begin(MapConfig rawMap, int side) {
        // 坐标边界：服务端发包用的是 JSON 原始坐标，客户端在这里一次性转成战场坐标
        map = rawMap == null ? null : rawMap.battleView();
        ClientBattleState.side = side;
        SHIPS.clear();
        SHELLS.clear();
    }

    public static void clear() {
        map = null;
        SHIPS.clear();
        SHELLS.clear();
        side = 0;
    }

    public static MapConfig map() {
        return map;
    }

    public static int side() {
        return side;
    }

    public static Collection<ClientShip> ships() {
        return SHIPS.values();
    }

    public static List<ClientShip> ownShips() {
        List<ClientShip> own = new ArrayList<>();
        for (ClientShip ship : SHIPS.values()) {
            if (ship.isMine()) {
                own.add(ship);
            }
        }
        return own;
    }

    public static List<ClientShip> enemyShips() {
        List<ClientShip> enemies = new ArrayList<>();
        for (ClientShip ship : SHIPS.values()) {
            if (!ship.isMine()) {
                enemies.add(ship);
            }
        }
        return enemies;
    }

    public static ClientShip ship(int id) {
        return SHIPS.get(id);
    }

    public static void applyPositions(List<ShipSnapshot> snapshots) {
        if (snapshots == null) {
            return;
        }
        long now = System.currentTimeMillis();
        List<Integer> seen = new ArrayList<>();
        for (ShipSnapshot snapshot : snapshots) {
            seen.add(snapshot.getId());
            ClientShip existing = SHIPS.get(snapshot.getId());
            if (existing == null) {
                SHIPS.put(snapshot.getId(), new ClientShip(snapshot, now));
            } else {
                existing.update(snapshot, now);
            }
        }
        // 沉没/脱离视野的船从本地移除；残骸保留 3 秒
        long nowMs = System.currentTimeMillis();
        Iterator<Map.Entry<Integer, ClientShip>> iterator = SHIPS.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Integer, ClientShip> entry = iterator.next();
            if (seen.contains(entry.getKey())) {
                continue;
            }
            ClientShip ship = entry.getValue();
            if (ship.isWreck() && nowMs <= ship.getWreckUntil()) {
                continue;
            }
            iterator.remove();
        }
    }

    /** 命中结算里收到 sunk=true：把对应舰船标记成残骸。 */
    public static void markWreck(int shipId) {
        ClientShip ship = SHIPS.get(shipId);
        if (ship != null) {
            ship.markWreck(System.currentTimeMillis());
        }
    }

    // ---------------------------------------------------------------- 炮弹

    public static void addShell(ClientShell shell) {
        SHELLS.put(shell.getId(), shell);
    }

    public static void removeShell(long shellId) {
        SHELLS.remove(shellId);
    }

    public static Collection<ClientShell> shells() {
        return SHELLS.values();
    }

    /** 清掉已经飞完的（正常情况下由落点包移除，这里兜底）。 */
    public static void pruneShells(long gameTime) {
        SHELLS.values().removeIf(shell -> shell.isDone(gameTime) && shell.progress(gameTime, 0.0F) >= 1.0D
                && SHELLS.size() > 64);
    }
}
