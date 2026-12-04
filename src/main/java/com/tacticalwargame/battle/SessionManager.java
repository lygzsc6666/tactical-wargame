package com.tacticalwargame.battle;

import com.tacticalwargame.map.MapConfig;
import com.tacticalwargame.ship.NationDef;
import com.tacticalwargame.ship.ShipCatalog;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 所有进行中的对局：玩家 UUID -> BattleSession。
 * 一局同时挂在两名玩家名下，方便任意一方发起“选图 / 开战”。
 */
public final class SessionManager {

    private static final Map<UUID, BattleSession> SESSIONS = new ConcurrentHashMap<>();

    private SessionManager() {
    }

    public static BattleSession create(UUID playerA, UUID playerB) {
        BattleSession session = new BattleSession(playerA, playerB);
        // 阶段预留：还没有国家选择界面，先让双方都用目录里的第一个国家
        java.util.List<NationDef> nations = new java.util.ArrayList<>(ShipCatalog.getNations());
        if (!nations.isEmpty()) {
            session.assignDefaultNations(nations.get(0).getNationId());
        }
        SESSIONS.put(playerA, session);
        SESSIONS.put(playerB, session);
        return session;
    }

    /** 单人靶场：B 方是一个离线假 UUID。 */
    public static BattleSession createDebug(UUID player, UUID dummyOpponent) {
        BattleSession session = create(player, dummyOpponent);
        session.setDebug(true);
        return session;
    }

    public static BattleSession get(UUID playerId) {
        return playerId == null ? null : SESSIONS.get(playerId);
    }

    public static void setMap(UUID playerId, MapConfig map) {
        BattleSession session = get(playerId);
        if (session != null) {
            session.setMap(map);
        }
    }

    public static void remove(UUID playerId) {
        BattleSession session = SESSIONS.remove(playerId);
        if (session != null) {
            SESSIONS.remove(session.getPlayerA());
            SESSIONS.remove(session.getPlayerB());
        }
    }

    public static Collection<BattleSession> all() {
        return new ArrayList<>(new java.util.LinkedHashSet<>(SESSIONS.values()));
    }
}
