package com.tacticalwargame.client;

import com.tacticalwargame.client.screen.FleetSelectScreen;
import com.tacticalwargame.client.FleetSelectView;
import com.tacticalwargame.client.MapSelectView;
import com.tacticalwargame.client.screen.MapSelectScreen;
import com.tacticalwargame.client.screen.TacticalMapScreen;
import com.tacticalwargame.client.screen.VersusSelectScreen;
import com.tacticalwargame.map.MapConfig;
import com.tacticalwargame.client.screen.TacticalMapScreen;
import com.tacticalwargame.network.packet.S2C_ShellFiredPacket;
import com.tacticalwargame.network.packet.S2C_ShellImpactPacket;
import com.tacticalwargame.network.packet.S2C_BattleEndPacket;
import com.tacticalwargame.network.packet.S2C_SyncShipCatalogPacket;
import com.tacticalwargame.ship.ShipSnapshot;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;

public final class ClientPacketHandlers {

    private ClientPacketHandlers() {
    }

    public static void handleSyncLobbyState(List<String> waitingPlayerNames) {
        if (Minecraft.getInstance().screen instanceof VersusSelectScreen screen) {
            screen.onLobbyStateSynced(waitingPlayerNames);
        }
    }

    public static void handleReceiveChallenge(String challengerName) {
        if (Minecraft.getInstance().screen instanceof VersusSelectScreen screen) {
            screen.onChallengeReceived(challengerName);
        }
    }

    public static void handleSyncMaps(List<MapConfig> maps) {
        if (Minecraft.getInstance().screen instanceof MapSelectView screen) {
            screen.onMapsSynced(maps);
        }
    }

    public static void handleSyncMapSelection(String ownMapId, String ownMapName,
                                              String opponentMapId, String opponentMapName,
                                              boolean bothSelected, boolean sameMapSelected) {
        if (Minecraft.getInstance().screen instanceof MapSelectView screen) {
            screen.onSelectionSynced(ownMapId, ownMapName, opponentMapId, opponentMapName,
                    bothSelected, sameMapSelected);
        }
    }

    public static void handleFleetCompositionAck(boolean accepted, String reason) {
        if (Minecraft.getInstance().screen instanceof FleetSelectView screen) {
            screen.onFleetCompositionAck(accepted, reason);
        }
    }

    public static void handleEnterFleetSelect(int maxCapacity, MapConfig map) {
        if (com.tacticalwargame.client.McefUiConfig.isUseMcefUI()
                && openWebFleetSelect(maxCapacity, map)) {
            return;
        }
        Minecraft.getInstance().setScreen(new FleetSelectScreen(maxCapacity, map));
    }

    /** MCEF 版配兵界面只在 -Pmcef 构建里存在，用反射创建，缺失时返回 false 回退。 */
    private static boolean openWebFleetSelect(int maxCapacity, MapConfig map) {
        try {
            Class<?> type = Class.forName("com.tacticalwargame.client.mcef.FleetSelectWebScreen");
            Object screen = type.getConstructor(int.class, MapConfig.class)
                    .newInstance(maxCapacity, map);
            Minecraft.getInstance().setScreen((net.minecraft.client.gui.screens.Screen) screen);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static void handleReadyState(boolean selfReady, boolean opponentReady) {
        if (Minecraft.getInstance().screen instanceof FleetSelectView screen) {
            screen.onReadyState(selfReady, opponentReady);
        }
    }

    public static void handleStartBattle(MapConfig map, int side) {
        ClientBattleState.begin(map, side);
        if (com.tacticalwargame.client.McefUiConfig.isUseMcefUI() && openWebTacticalMap(side)) {
            return;
        }
        Minecraft.getInstance().setScreen(new TacticalMapScreen(side));
    }

    /** MCEF 版海图（静态底图阶段）只在 -Pmcef 构建里存在，缺失时回退旧界面。 */
    private static boolean openWebTacticalMap(int side) {
        try {
            Class<?> type = Class.forName("com.tacticalwargame.client.mcef.TacticalMapWebScreen");
            Object screen = type.getConstructor(int.class).newInstance(side);
            Minecraft.getInstance().setScreen((net.minecraft.client.gui.screens.Screen) screen);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static void handleSyncShipPositions(List<ShipSnapshot> ships) {
        ClientBattleState.applyPositions(ships);
    }

    public static void handleSyncShipCatalog(String nationId, String nationName,
                                             List<S2C_SyncShipCatalogPacket.Entry> models) {
        CatalogClientState.apply(nationId, nationName, models);
        if (Minecraft.getInstance().screen instanceof FleetSelectView screen) {
            screen.onCatalogSynced();
        }
    }

    public static void handleStartGamePrep(String challengerName, String targetName) {
        if (com.tacticalwargame.client.McefUiConfig.isUseMcefUI()
                && openWebMapSelect(challengerName, targetName)) {
            return;
        }
        Minecraft.getInstance().setScreen(new MapSelectScreen(challengerName, targetName));
    }

    /** MCEF 版选图界面只在 -Pmcef 构建里存在，缺失时回退。 */
    private static boolean openWebMapSelect(String challengerName, String targetName) {
        try {
            Class<?> type = Class.forName("com.tacticalwargame.client.mcef.MapSelectWebScreen");
            Object screen = type.getConstructor(String.class, String.class)
                    .newInstance(challengerName, targetName);
            Minecraft.getInstance().setScreen((net.minecraft.client.gui.screens.Screen) screen);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    // ---------------------------------------------------------------- 战斗

    public static void handleFireResult(List<Integer> fired, List<String> failures) {
        if (Minecraft.getInstance().screen instanceof TacticalMapView view) {
            view.onFireResult(new ArrayList<>(failures));
        }
    }

    public static void handleShellFired(S2C_ShellFiredPacket msg) {
        long gameTime = Minecraft.getInstance().level == null ? 0L : Minecraft.getInstance().level.getGameTime();
        ClientBattleState.addShell(new ClientShell(msg.shellId(), msg.attackerId(),
                msg.startX(), msg.startY(), msg.targetX(), msg.targetY(),
                msg.flightTicks(), gameTime, msg.torpedo()));
        if (Minecraft.getInstance().screen instanceof TacticalMapView view) {
            view.onShellFiredCurve(msg.shellId(), msg.attackerId(), msg.startX(), msg.startY()
                    , msg.targetX(), msg.targetY(), msg.flightTicks(), msg.torpedo(), msg.curve(),
                    msg.weakM(), msg.strongM(), msg.wakeScale());
        }
    }

    public static void handleShellImpact(S2C_ShellImpactPacket msg) {
        ClientBattleState.removeShell(msg.shellId());
        if (Minecraft.getInstance().screen instanceof TacticalMapView view) {
            view.onShellImpact(msg.shellId(), msg.x(), msg.y(), msg.hit(), msg.damage());
        }
    }

    public static void handleBattleEnd(S2C_BattleEndPacket msg) {
        com.tacticalwargame.client.screen.BattleResultScreen screen =
                new com.tacticalwargame.client.screen.BattleResultScreen(msg, ClientBattleState.side());
        Minecraft.getInstance().setScreen(screen);
    }

    public static void handlePlanes(java.util.List<com.tacticalwargame.network.packet.S2C_SyncPlanesPacket.Entry> planes) {
        if (Minecraft.getInstance().screen instanceof TacticalMapView view) {
            view.onPlanes(planes);
        }
    }

    public static void handleBattleLog(String line) {
        if (Minecraft.getInstance().screen instanceof TacticalMapView view) {
            view.onBattleLog(line);
        }
    }
}
