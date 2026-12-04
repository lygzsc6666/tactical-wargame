package com.tacticalwargame.server;

import com.tacticalwargame.battle.SessionManager;
import com.tacticalwargame.network.NetworkHandler;
import com.tacticalwargame.network.packet.S2CReceiveChallengePacket;
import com.tacticalwargame.network.packet.S2CStartGamePrepPacket;
import com.tacticalwargame.network.packet.S2CSyncLobbyStatePacket;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class LobbyManager {

    private static final Map<UUID, ServerPlayer> WAITING_PLAYERS = new LinkedHashMap<>();

    private LobbyManager() {
    }

    public static void join(ServerPlayer player) {
        WAITING_PLAYERS.put(player.getUUID(), player);
        broadcastState();
    }

    public static void leave(ServerPlayer player) {
        if (WAITING_PLAYERS.remove(player.getUUID()) != null) {
            broadcastState();
        }
    }

    public static void handleLogout(ServerPlayer player) {
        leave(player);
    }

    public static void challenge(ServerPlayer challenger, String targetPlayerName) {
        ServerPlayer target = findWaitingPlayer(targetPlayerName);
        if (target == null) {
            challenger.sendSystemMessage(Component.literal("§c[战术兵棋] 该玩家已不在大厅中"));
            return;
        }
        if (target.getUUID().equals(challenger.getUUID())) {
            challenger.sendSystemMessage(Component.literal("§c[战术兵棋] 不能挑战自己"));
            return;
        }
        NetworkHandler.sendToPlayer(target,
                new S2CReceiveChallengePacket(challenger.getGameProfile().getName()));
    }

    public static void respond(ServerPlayer responder, String challengerName, boolean accepted) {
        ServerPlayer challenger = findWaitingPlayer(challengerName);
        if (challenger == null) {
            responder.sendSystemMessage(Component.literal("§c[战术兵棋] 该挑战已失效"));
            return;
        }

        if (!accepted) {
            challenger.sendSystemMessage(Component.literal(
                    "§e[战术兵棋] " + responder.getGameProfile().getName() + " 拒绝了挑战"));
            return;
        }

        WAITING_PLAYERS.remove(challenger.getUUID());
        WAITING_PLAYERS.remove(responder.getUUID());
        SessionManager.create(challenger.getUUID(), responder.getUUID());

        S2CStartGamePrepPacket startPacket = new S2CStartGamePrepPacket(
                challenger.getGameProfile().getName(), responder.getGameProfile().getName());
        NetworkHandler.sendToPlayer(challenger, startPacket);
        NetworkHandler.sendToPlayer(responder, startPacket);

        broadcastState();
    }

    public static void broadcastState() {
        List<String> names = new ArrayList<>();
        for (ServerPlayer player : WAITING_PLAYERS.values()) {
            names.add(player.getGameProfile().getName());
        }
        S2CSyncLobbyStatePacket packet = new S2CSyncLobbyStatePacket(names);
        for (ServerPlayer player : WAITING_PLAYERS.values()) {
            NetworkHandler.sendToPlayer(player, packet);
        }
    }

    public static List<String> waitingNames() {
        List<String> names = new ArrayList<>();
        for (ServerPlayer player : WAITING_PLAYERS.values()) {
            names.add(player.getGameProfile().getName());
        }
        return names;
    }

    private static ServerPlayer findWaitingPlayer(String name) {
        for (ServerPlayer player : WAITING_PLAYERS.values()) {
            if (player.getGameProfile().getName().equalsIgnoreCase(name)) {
                return player;
            }
        }
        return null;
    }
}
