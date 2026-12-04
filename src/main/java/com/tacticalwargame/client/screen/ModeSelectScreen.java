package com.tacticalwargame.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class ModeSelectScreen extends Screen {

    private static final Component TITLE = Component.literal("战术推演模拟器 - 模式选择");

    public ModeSelectScreen() {
        super(TITLE);
    }

    @Override
    protected void init() {
        int centerX = this.width / 2;
        int buttonWidth = 220;
        int buttonHeight = 24;
        int startY = this.height / 2 - 50;

        Button landButton = Button.builder(Component.literal("陆战模式"), button -> {
        }).bounds(centerX - buttonWidth / 2, startY, buttonWidth, buttonHeight).build();
        landButton.active = false;
        this.addRenderableWidget(landButton);

        this.addRenderableWidget(Button.builder(Component.literal("海战模式"), button ->
                        Minecraft.getInstance().setScreen(new VersusSelectScreen()))
                .bounds(centerX - buttonWidth / 2, startY + 34, buttonWidth, buttonHeight).build());

        Button spaceButton = Button.builder(Component.literal("太空战模式"), button -> {
        }).bounds(centerX - buttonWidth / 2, startY + 68, buttonWidth, buttonHeight).build();
        spaceButton.active = false;
        this.addRenderableWidget(spaceButton);
    }

    @Override
    public void renderBackground(GuiGraphics guiGraphics) {
        // 纯色底：完全遮住背后的世界
        guiGraphics.fill(0, 0, this.width, this.height, 0xFF1A1A1A);
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        guiGraphics.drawCenteredString(this.font, TITLE, this.width / 2, 40, 0xFFFFFF);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
