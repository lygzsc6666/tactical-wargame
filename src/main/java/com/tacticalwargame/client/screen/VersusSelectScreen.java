package com.tacticalwargame.client.screen;

import com.tacticalwargame.network.NetworkHandler;
import com.tacticalwargame.network.packet.C2SChallengePlayerPacket;
import com.tacticalwargame.network.packet.C2SJoinLobbyPacket;
import com.tacticalwargame.network.packet.C2SLeaveLobbyPacket;
import com.tacticalwargame.network.packet.C2SRespondChallengePacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

public class VersusSelectScreen extends Screen {

    private static final Component TITLE = Component.literal("海战 - 玩家列表大厅");

    private final List<String> lobbyPlayers = new ArrayList<>();

    private boolean joinPacketSent;
    private String waitingFor;
    private String incomingChallenger;

    public VersusSelectScreen() {
        super(TITLE);
    }

    @Override
    protected void init() {
        if (!this.joinPacketSent) {
            this.joinPacketSent = true;
            NetworkHandler.sendToServer(new C2SJoinLobbyPacket());
        }

        int centerX = this.width / 2;

        if (this.incomingChallenger != null) {
            int boxCenterY = this.height / 2;
            this.addRenderableWidget(Button.builder(Component.literal("接受"), button -> this.respondChallenge(true))
                    .bounds(centerX - 100, boxCenterY + 14, 90, 20).build());
            this.addRenderableWidget(Button.builder(Component.literal("拒绝"), button -> this.respondChallenge(false))
                    .bounds(centerX + 10, boxCenterY + 14, 90, 20).build());
            return;
        }

        int listTop = 78;
        int rowHeight = 22;
        int buttonWidth = 220;
        List<String> others = this.otherPlayers();
        int shown = Math.min(others.size(), 10);
        for (int i = 0; i < shown; i++) {
            String name = others.get(i);
            this.addRenderableWidget(Button.builder(Component.literal(name), button -> this.challenge(name))
                    .bounds(centerX - buttonWidth / 2, listTop + i * rowHeight, buttonWidth, 20).build());
        }

        Button pveButton = Button.builder(Component.literal("人机对战 (PvE)"), button -> {
        }).bounds(centerX - buttonWidth / 2, this.height - 56, buttonWidth, 20).build();
        pveButton.active = false;
        this.addRenderableWidget(pveButton);
    }

    private List<String> otherPlayers() {
        List<String> others = new ArrayList<>();
        String self = this.selfName();
        for (String name : this.lobbyPlayers) {
            if (self == null || !name.equalsIgnoreCase(self)) {
                others.add(name);
            }
        }
        return others;
    }

    private String selfName() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.player == null ? null : minecraft.player.getGameProfile().getName();
    }

    private void challenge(String targetName) {
        this.waitingFor = targetName;
        NetworkHandler.sendToServer(new C2SChallengePlayerPacket(targetName));
    }

    private void respondChallenge(boolean accepted) {
        String challenger = this.incomingChallenger;
        this.incomingChallenger = null;
        if (challenger != null) {
            NetworkHandler.sendToServer(new C2SRespondChallengePacket(challenger, accepted));
        }
        this.refresh();
    }

    public void onLobbyStateSynced(List<String> waitingPlayerNames) {
        this.lobbyPlayers.clear();
        this.lobbyPlayers.addAll(waitingPlayerNames);
        this.refresh();
    }

    public void onChallengeReceived(String challengerName) {
        this.incomingChallenger = challengerName;
        this.refresh();
    }

    private void refresh() {
        this.clearWidgets();
        this.init(Minecraft.getInstance(), this.width, this.height);
    }

    @Override
    public void onClose() {
        NetworkHandler.sendToServer(new C2SLeaveLobbyPacket());
        super.onClose();
    }

    @Override
    public void renderBackground(GuiGraphics guiGraphics) {
        // 纯色底：完全遮住背后的世界
        guiGraphics.fill(0, 0, this.width, this.height, 0xFF1A1A1A);
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);

        int centerX = this.width / 2;
        guiGraphics.drawCenteredString(this.font, TITLE, centerX, 30, 0xFFFFFF);
        guiGraphics.drawCenteredString(this.font, Component.literal("选择一名玩家发起定向挑战"), centerX, 52, 0xA0A0A0);

        if (this.waitingFor != null) {
            guiGraphics.drawCenteredString(this.font,
                    Component.literal("等待 [" + this.waitingFor + "] 接受挑战..."),
                    centerX, 64, 0xFFD770);
        }

        if (this.otherPlayers().isEmpty() && this.incomingChallenger == null) {
            guiGraphics.drawCenteredString(this.font,
                    Component.literal("大厅内暂无其他玩家"), centerX, 96, 0x808080);
        }

        if (this.incomingChallenger != null) {
            this.renderChallengeDialog(guiGraphics, centerX);
        }
    }

    private void renderChallengeDialog(GuiGraphics guiGraphics, int centerX) {
        int boxWidth = 260;
        int boxHeight = 92;
        int left = centerX - boxWidth / 2;
        int top = this.height / 2 - boxHeight / 2;

        guiGraphics.fill(0, 0, this.width, this.height, 0x60000000);
        guiGraphics.fill(left, top, left + boxWidth, top + boxHeight, 0xEE1A1A20);
        guiGraphics.fill(left, top, left + boxWidth, top + 1, 0xFFFFD770);
        guiGraphics.fill(left, top + boxHeight - 1, left + boxWidth, top + boxHeight, 0xFFFFD770);

        guiGraphics.drawCenteredString(this.font,
                Component.literal(this.incomingChallenger + " 向你发起了对战请求"),
                centerX, top + 22, 0xFFFFFF);
        guiGraphics.drawCenteredString(this.font,
                Component.literal("是否接受？"),
                centerX, top + 40, 0xA0A0A0);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
