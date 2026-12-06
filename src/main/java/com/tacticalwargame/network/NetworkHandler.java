package com.tacticalwargame.network;

import com.tacticalwargame.TacticalWargame;
import com.tacticalwargame.network.packet.C2SChallengePlayerPacket;
import com.tacticalwargame.network.packet.C2SEnterFleetSelectPacket;
import com.tacticalwargame.network.packet.C2S_FleetCompositionPacket;
import com.tacticalwargame.network.packet.C2S_RequestShipCatalogPacket;
import com.tacticalwargame.network.packet.C2S_SelectNationPacket;
import com.tacticalwargame.network.packet.C2S_LeaveBattlePacket;
import com.tacticalwargame.network.packet.C2S_ReturnToLobbyPacket;
import com.tacticalwargame.network.packet.S2C_BattleEndPacket;
import com.tacticalwargame.network.packet.C2S_FormationPacket;
import com.tacticalwargame.network.packet.C2S_FireWeaponPacket;
import com.tacticalwargame.network.packet.S2C_FireResultPacket;
import com.tacticalwargame.network.packet.S2C_ShellFiredPacket;
import com.tacticalwargame.network.packet.S2C_ShellImpactPacket;
import com.tacticalwargame.network.packet.S2C_BattleLogPacket;
import com.tacticalwargame.network.packet.C2S_PlayerReadyPacket;
import com.tacticalwargame.network.packet.C2SSteerFleetPacket;
import com.tacticalwargame.network.packet.S2CEnterFleetSelectPacket;
import com.tacticalwargame.network.packet.S2C_FleetCompositionAckPacket;
import com.tacticalwargame.network.packet.S2C_SyncShipCatalogPacket;
import com.tacticalwargame.network.packet.S2CPlayerReadyStatePacket;
import com.tacticalwargame.network.packet.S2CStartBattlePacket;
import com.tacticalwargame.network.packet.S2CSyncMapSelectionPacket;
import com.tacticalwargame.network.packet.S2CSyncShipPositionsPacket;
import com.tacticalwargame.network.packet.C2SJoinLobbyPacket;
import com.tacticalwargame.network.packet.C2SLeaveLobbyPacket;
import com.tacticalwargame.network.packet.C2SRequestMapsPacket;
import com.tacticalwargame.network.packet.C2SSelectMapPacket;
import com.tacticalwargame.network.packet.S2CSyncMapsPacket;
import com.tacticalwargame.network.packet.C2SRespondChallengePacket;
import com.tacticalwargame.network.packet.S2CReceiveChallengePacket;
import com.tacticalwargame.network.packet.S2CStartGamePrepPacket;
import com.tacticalwargame.network.packet.S2CSyncLobbyStatePacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public final class NetworkHandler {

    private static final String PROTOCOL_VERSION = "6";

    public static final SimpleChannel CHANNEL = NetworkRegistry.ChannelBuilder
            .named(new ResourceLocation(TacticalWargame.MOD_ID, "main"))
            .networkProtocolVersion(() -> PROTOCOL_VERSION)
            .clientAcceptedVersions(PROTOCOL_VERSION::equals)
            .serverAcceptedVersions(PROTOCOL_VERSION::equals)
            .simpleChannel();

    private static int nextId = 0;

    private NetworkHandler() {
    }

    public static void register() {
        CHANNEL.messageBuilder(com.tacticalwargame.network.packet.C2S_LaunchPlanePacket.class,
                        nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(com.tacticalwargame.network.packet.C2S_LaunchPlanePacket::encode)
                .decoder(com.tacticalwargame.network.packet.C2S_LaunchPlanePacket::new)
                .consumerNetworkThread(com.tacticalwargame.network.packet.C2S_LaunchPlanePacket::handle)
                .add();

        CHANNEL.messageBuilder(com.tacticalwargame.network.packet.S2C_SyncPlanesPacket.class,
                        nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(com.tacticalwargame.network.packet.S2C_SyncPlanesPacket::encode)
                .decoder(com.tacticalwargame.network.packet.S2C_SyncPlanesPacket::new)
                .consumerNetworkThread(com.tacticalwargame.network.packet.S2C_SyncPlanesPacket::handle)
                .add();
        CHANNEL.messageBuilder(C2SJoinLobbyPacket.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SJoinLobbyPacket::encode)
                .decoder(C2SJoinLobbyPacket::new)
                .consumerNetworkThread(C2SJoinLobbyPacket::handle)
                .add();

        CHANNEL.messageBuilder(C2SLeaveLobbyPacket.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SLeaveLobbyPacket::encode)
                .decoder(C2SLeaveLobbyPacket::new)
                .consumerNetworkThread(C2SLeaveLobbyPacket::handle)
                .add();

        CHANNEL.messageBuilder(C2SChallengePlayerPacket.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SChallengePlayerPacket::encode)
                .decoder(C2SChallengePlayerPacket::new)
                .consumerNetworkThread(C2SChallengePlayerPacket::handle)
                .add();

        CHANNEL.messageBuilder(C2SRespondChallengePacket.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SRespondChallengePacket::encode)
                .decoder(C2SRespondChallengePacket::new)
                .consumerNetworkThread(C2SRespondChallengePacket::handle)
                .add();

        CHANNEL.messageBuilder(S2CReceiveChallengePacket.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2CReceiveChallengePacket::encode)
                .decoder(S2CReceiveChallengePacket::new)
                .consumerNetworkThread(S2CReceiveChallengePacket::handle)
                .add();

        CHANNEL.messageBuilder(S2CSyncLobbyStatePacket.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2CSyncLobbyStatePacket::encode)
                .decoder(S2CSyncLobbyStatePacket::new)
                .consumerNetworkThread(S2CSyncLobbyStatePacket::handle)
                .add();

        CHANNEL.messageBuilder(S2CStartGamePrepPacket.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2CStartGamePrepPacket::encode)
                .decoder(S2CStartGamePrepPacket::new)
                .consumerNetworkThread(S2CStartGamePrepPacket::handle)
                .add();
        CHANNEL.messageBuilder(C2SRequestMapsPacket.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SRequestMapsPacket::encode)
                .decoder(C2SRequestMapsPacket::new)
                .consumerNetworkThread(C2SRequestMapsPacket::handle)
                .add();

        CHANNEL.messageBuilder(S2CSyncMapsPacket.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2CSyncMapsPacket::encode)
                .decoder(S2CSyncMapsPacket::new)
                .consumerNetworkThread(S2CSyncMapsPacket::handle)
                .add();

        CHANNEL.messageBuilder(C2SSelectMapPacket.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SSelectMapPacket::encode)
                .decoder(C2SSelectMapPacket::new)
                .consumerNetworkThread(C2SSelectMapPacket::handle)
                .add();
        CHANNEL.messageBuilder(S2CSyncMapSelectionPacket.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2CSyncMapSelectionPacket::encode)
                .decoder(S2CSyncMapSelectionPacket::new)
                .consumerNetworkThread(S2CSyncMapSelectionPacket::handle)
                .add();

        CHANNEL.messageBuilder(C2SEnterFleetSelectPacket.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SEnterFleetSelectPacket::encode)
                .decoder(C2SEnterFleetSelectPacket::new)
                .consumerNetworkThread(C2SEnterFleetSelectPacket::handle)
                .add();

        CHANNEL.messageBuilder(S2CEnterFleetSelectPacket.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2CEnterFleetSelectPacket::encode)
                .decoder(S2CEnterFleetSelectPacket::new)
                .consumerNetworkThread(S2CEnterFleetSelectPacket::handle)
                .add();

        CHANNEL.messageBuilder(C2S_PlayerReadyPacket.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2S_PlayerReadyPacket::encode)
                .decoder(C2S_PlayerReadyPacket::new)
                .consumerNetworkThread(C2S_PlayerReadyPacket::handle)
                .add();

        CHANNEL.messageBuilder(S2CPlayerReadyStatePacket.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2CPlayerReadyStatePacket::encode)
                .decoder(S2CPlayerReadyStatePacket::new)
                .consumerNetworkThread(S2CPlayerReadyStatePacket::handle)
                .add();

        CHANNEL.messageBuilder(S2CStartBattlePacket.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2CStartBattlePacket::encode)
                .decoder(S2CStartBattlePacket::new)
                .consumerNetworkThread(S2CStartBattlePacket::handle)
                .add();

        CHANNEL.messageBuilder(C2SSteerFleetPacket.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SSteerFleetPacket::encode)
                .decoder(C2SSteerFleetPacket::new)
                .consumerNetworkThread(C2SSteerFleetPacket::handle)
                .add();

        CHANNEL.messageBuilder(S2CSyncShipPositionsPacket.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2CSyncShipPositionsPacket::encode)
                .decoder(S2CSyncShipPositionsPacket::new)
                .consumerNetworkThread(S2CSyncShipPositionsPacket::handle)
                .add();
        CHANNEL.messageBuilder(C2S_FleetCompositionPacket.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2S_FleetCompositionPacket::encode)
                .decoder(C2S_FleetCompositionPacket::new)
                .consumerNetworkThread(C2S_FleetCompositionPacket::handle)
                .add();

        CHANNEL.messageBuilder(S2C_FleetCompositionAckPacket.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2C_FleetCompositionAckPacket::encode)
                .decoder(S2C_FleetCompositionAckPacket::new)
                .consumerNetworkThread(S2C_FleetCompositionAckPacket::handle)
                .add();
        CHANNEL.messageBuilder(C2S_RequestShipCatalogPacket.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2S_RequestShipCatalogPacket::encode)
                .decoder(C2S_RequestShipCatalogPacket::new)
                .consumerNetworkThread(C2S_RequestShipCatalogPacket::handle)
                .add();

        CHANNEL.messageBuilder(S2C_SyncShipCatalogPacket.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2C_SyncShipCatalogPacket::encode)
                .decoder(S2C_SyncShipCatalogPacket::new)
                .consumerNetworkThread(S2C_SyncShipCatalogPacket::handle)
                .add();

        CHANNEL.messageBuilder(C2S_SelectNationPacket.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2S_SelectNationPacket::encode)
                .decoder(C2S_SelectNationPacket::new)
                .consumerNetworkThread(C2S_SelectNationPacket::handle)
                .add();
        CHANNEL.messageBuilder(C2S_FormationPacket.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2S_FormationPacket::encode)
                .decoder(C2S_FormationPacket::new)
                .consumerNetworkThread(C2S_FormationPacket::handle)
                .add();

        CHANNEL.messageBuilder(C2S_FireWeaponPacket.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2S_FireWeaponPacket::encode)
                .decoder(C2S_FireWeaponPacket::new)
                .consumerNetworkThread(C2S_FireWeaponPacket::handle)
                .add();

        CHANNEL.messageBuilder(S2C_FireResultPacket.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2C_FireResultPacket::encode)
                .decoder(S2C_FireResultPacket::new)
                .consumerNetworkThread(S2C_FireResultPacket::handle)
                .add();

        CHANNEL.messageBuilder(S2C_ShellFiredPacket.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2C_ShellFiredPacket::encode)
                .decoder(S2C_ShellFiredPacket::new)
                .consumerNetworkThread(S2C_ShellFiredPacket::handle)
                .add();

        CHANNEL.messageBuilder(S2C_ShellImpactPacket.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2C_ShellImpactPacket::encode)
                .decoder(S2C_ShellImpactPacket::new)
                .consumerNetworkThread(S2C_ShellImpactPacket::handle)
                .add();

        CHANNEL.messageBuilder(S2C_BattleLogPacket.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2C_BattleLogPacket::encode)
                .decoder(S2C_BattleLogPacket::new)
                .consumerNetworkThread(S2C_BattleLogPacket::handle)
                .add();

        CHANNEL.messageBuilder(C2S_LeaveBattlePacket.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2S_LeaveBattlePacket::encode)
                .decoder(C2S_LeaveBattlePacket::new)
                .consumerNetworkThread(C2S_LeaveBattlePacket::handle)
                .add();

        CHANNEL.messageBuilder(S2C_BattleEndPacket.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2C_BattleEndPacket::encode)
                .decoder(S2C_BattleEndPacket::new)
                .consumerNetworkThread(S2C_BattleEndPacket::handle)
                .add();

        CHANNEL.messageBuilder(C2S_ReturnToLobbyPacket.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2S_ReturnToLobbyPacket::encode)
                .decoder(C2S_ReturnToLobbyPacket::new)
                .consumerNetworkThread(C2S_ReturnToLobbyPacket::handle)
                .add();
    }

    public static void sendToPlayer(ServerPlayer player, Object packet) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    public static void sendToServer(Object packet) {
        CHANNEL.sendToServer(packet);
    }
}
