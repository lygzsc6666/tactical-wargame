package com.tacticalwargame.client.screen;

import com.tacticalwargame.client.ClientBattleState;
import com.tacticalwargame.network.NetworkHandler;
import com.tacticalwargame.network.packet.C2S_ReturnToLobbyPacket;
import com.tacticalwargame.network.packet.S2C_BattleEndPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** 战后结算：深黑背景 + 大捷/败北 + 战报面板。 */
public class BattleResultScreen extends Screen {

    private final int winnerSide;
    private final String reason;
    private final int killsA;
    private final int killsB;
    private final double damageA;
    private final double damageB;
    private final int selfSide;

    public BattleResultScreen(S2C_BattleEndPacket packet, int selfSide) {
        super(Component.literal("战斗结算"));
        this.winnerSide = packet.winnerSide();
        this.reason = packet.reason();
        this.killsA = packet.killsA();
        this.killsB = packet.killsB();
        this.damageA = packet.damageA();
        this.damageB = packet.damageB();
        this.selfSide = selfSide;
    }

    private boolean selfWon() {
        return this.winnerSide >= 0 && this.winnerSide == this.selfSide;
    }

    private int selfKills() {
        return this.selfSide == 0 ? this.killsA : this.killsB;
    }

    private int enemyKills() {
        return this.selfSide == 0 ? this.killsB : this.killsA;
    }

    private double selfDamage() {
        return this.selfSide == 0 ? this.damageA : this.damageB;
    }

    private double enemyDamage() {
        return this.selfSide == 0 ? this.damageB : this.damageA;
    }

    @Override
    protected void init() {
        this.addRenderableWidget(Button.builder(Component.literal("返回大厅"), b -> {
                    NetworkHandler.sendToServer(new C2S_ReturnToLobbyPacket());
                    ClientBattleState.clear();
                    Minecraft.getInstance().setScreen(new VersusSelectScreen());
                })
                .bounds(this.width / 2 - 60, this.height / 2 + 90, 120, 22)
                .build());
    }

    @Override
    public void renderBackground(GuiGraphics guiGraphics) {
        guiGraphics.fill(0, 0, this.width, this.height, 0xFF000000);
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);

        boolean draw = this.winnerSide < 0;
        String title = this.winnerSide < 0 ? "平局" : (selfWon() ? "大捷" : "败北");
        int titleColor = this.winnerSide < 0 ? 0xFFB0B0B0 : (selfWon() ? 0xFFFFD770 : 0xFFFF5555);

        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(this.width / 2.0F, this.height / 2.0F - 110.0F, 0.0F);
        guiGraphics.pose().scale(3.0F, 3.0F, 1.0F);
        guiGraphics.drawCenteredString(this.font, title, 0, 0, titleColor);
        guiGraphics.pose().popPose();

        guiGraphics.drawCenteredString(this.font,
                Component.literal("结束原因：" + (this.reason.isEmpty() ? "—" : this.reason)),
                this.width / 2, this.height / 2 - 45, 0xFFA0A0A0);

        int panelW = 260;
        int panelH = 96;
        int x1 = this.width / 2 - panelW / 2;
        int y1 = this.height / 2 - 20;
        guiGraphics.fill(x1, y1, x1 + panelW, y1 + panelH, 0xFF141414);
        guiGraphics.fill(x1, y1, x1 + panelW, y1 + 1, 0xFF3D3D3D);
        guiGraphics.fill(x1, y1 + panelH - 1, x1 + panelW, y1 + panelH, 0xFF3D3D3D);
        guiGraphics.fill(x1, y1, x1 + 1, y1 + panelH, 0xFF3D3D3D);
        guiGraphics.fill(x1 + panelW - 1, y1, x1 + panelW, y1 + panelH, 0xFF3D3D3D);

        int left = x1 + 16;
        int top = y1 + 14;
        guiGraphics.drawString(this.font, "战报", left, top, 0xFFFFD770, false);
        guiGraphics.drawString(this.font, "我方击沉：" + selfKills(), left, top + 22, 0xFFE6EEF7, false);
        guiGraphics.drawString(this.font, "敌方击沉：" + enemyKills(), left, top + 40, 0xFFE6EEF7, false);
        guiGraphics.drawString(this.font, String.format("我方伤害：%.0f", selfDamage()),
                left, top + 58, 0xFFE6EEF7, false);
        guiGraphics.drawString(this.font, String.format("敌方伤害：%.0f", enemyDamage()),
                left + 130, top + 58, 0xFFE6EEF7, false);

        if (this.winnerSide < 0) {
            guiGraphics.drawCenteredString(this.font, Component.literal("§7双方均未取得决定性战果"),
                    this.width / 2, this.height / 2 + 120, 0xFF808080);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
