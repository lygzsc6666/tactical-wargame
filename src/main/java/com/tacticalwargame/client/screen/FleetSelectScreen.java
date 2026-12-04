package com.tacticalwargame.client.screen;

import com.tacticalwargame.client.CatalogClientState;
import com.tacticalwargame.map.MapConfig;
import com.tacticalwargame.network.NetworkHandler;
import com.tacticalwargame.network.packet.C2S_PlayerReadyPacket;
import com.tacticalwargame.network.packet.C2S_FleetCompositionPacket;
import com.tacticalwargame.network.packet.C2S_RequestShipCatalogPacket;
import com.tacticalwargame.network.packet.S2C_SyncShipCatalogPacket;
import com.tacticalwargame.ship.SelectedShip;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 配兵界面：左侧可用型号（可滚动）、右侧已选舰队、底部固定按钮。
 * 全部坐标由 {@link #updateLayout()} 计算，任何列表都不会画出面板。
 */
public class FleetSelectScreen extends Screen implements com.tacticalwargame.client.FleetSelectView {

    private static final Component TITLE = Component.literal("海战准备 - 配兵");
    private static final int ROW_HEIGHT = 24;
    private static final int PANEL_COLOR = 0xFF2A2A2A;
    private static final int PANEL_BORDER = 0xFF4A4A4A;
    private static final int TOP_HEIGHT = 96;
    private static final int BOTTOM_HEIGHT = 56;

    private final int maxCapacity;
    private final MapConfig map;

    /** 已选型号 id（重复表示带多艘）。 */
    private final List<String> fleet = new ArrayList<>();
    private int usedCapacity;

    private boolean selfReady;
    private boolean opponentReady;
    private boolean submitting;
    private String message = "";
    private boolean catalogRequested;

    // ---- 布局 ----
    private int leftX1;
    private int leftX2;
    private int rightX1;
    private int rightX2;
    private int panelTop;
    private int panelBottom;
    private int listTop;
    private int visibleRows;
    private int leftScroll;
    private int rightScroll;

    public FleetSelectScreen(int maxCapacity, MapConfig map) {
        super(TITLE);
        this.maxCapacity = maxCapacity;
        this.map = map;
    }

    private void updateLayout() {
        this.panelTop = TOP_HEIGHT;
        this.panelBottom = this.height - BOTTOM_HEIGHT;
        this.leftX1 = 24;
        this.leftX2 = Math.max(this.leftX1 + 120, (int) (this.width * 0.55D));
        this.rightX1 = this.leftX2 + 12;
        this.rightX2 = this.width - 24;
        this.listTop = this.panelTop + 40;
        this.visibleRows = Math.max(1, (this.panelBottom - this.listTop - 10) / ROW_HEIGHT);
    }

    @Override
    protected void init() {
        this.updateLayout();

        if (!this.catalogRequested) {
            this.catalogRequested = true;
            NetworkHandler.sendToServer(new C2S_RequestShipCatalogPacket());
        }

        int buttonW = 120;
        int gap = 10;
        int total = buttonW * 2 + gap;
        int startX = (this.width - total) / 2;
        int buttonY = this.height - 40;

        Button ready = Button.builder(
                        Component.literal(this.selfReady ? "已准备" : "准备就绪"), b -> this.ready())
                .bounds(startX, buttonY, buttonW, 22)
                .build();
        ready.active = !this.selfReady && !this.submitting && this.usedCapacity > 0;
        this.addRenderableWidget(ready);

        this.addRenderableWidget(Button.builder(Component.literal("返回大厅"), b ->
                        Minecraft.getInstance().setScreen(new VersusSelectScreen()))
                .bounds(startX + buttonW + gap, buttonY, buttonW, 22).build());
    }

    // ---------------------------------------------------------------- 操作

    private void addShip(S2C_SyncShipCatalogPacket.Entry entry) {
        if (this.selfReady) {
            this.message = "已就绪，不能再改配兵";
            return;
        }
        if (this.usedCapacity + entry.pointCost() > this.maxCapacity) {
            this.message = "容量不足";
            return;
        }
        this.fleet.add(entry.modelId());
        this.usedCapacity += entry.pointCost();
        this.message = "";
        this.refresh();
    }

    private void removeAt(int index) {
        if (this.selfReady || index < 0 || index >= this.fleet.size()) {
            return;
        }
        String removed = this.fleet.remove(index);
        this.usedCapacity -= CatalogClientState.pointCost(removed);
        this.message = "";
        this.refresh();
    }

    /** 第一步：提交配兵清单（按型号聚合成 modelId + count），等 Ack。 */
    private void ready() {
        if (this.fleet.isEmpty()) {
            this.message = "至少选择一艘战舰";
            return;
        }
        if (this.submitting) {
            return;
        }
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String modelId : this.fleet) {
            counts.merge(modelId, 1, Integer::sum);
        }
        List<SelectedShip> payload = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            payload.add(new SelectedShip(entry.getKey(), entry.getValue()));
        }
        NetworkHandler.sendToServer(new C2S_FleetCompositionPacket(payload));
        this.submitting = true;
        this.message = "";
        this.refresh();
    }

    public void onFleetCompositionAck(boolean accepted, String reason) {
        this.submitting = false;
        if (accepted) {
            NetworkHandler.sendToServer(new C2S_PlayerReadyPacket());
            this.message = "配兵已确认，等待服务端登记就绪...";
        } else {
            this.message = reason == null || reason.isEmpty() ? "配兵被拒绝" : reason;
        }
        this.refresh();
    }

    public void onCatalogSynced() {
        this.leftScroll = 0;
        this.refresh();
    }

    public void onReadyState(boolean self, boolean opponent) {
        this.selfReady = self;
        this.opponentReady = opponent;
        this.refresh();
    }

    private void refresh() {
        this.clearWidgets();
        this.init(Minecraft.getInstance(), this.width, this.height);
    }

    // ---------------------------------------------------------------- 输入

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        int step = (int) Math.round(-delta);
        if (step == 0) {
            step = delta > 0 ? 1 : -1;
        }
        if (this.overLeft(mouseX, mouseY)) {
            int max = Math.max(0, this.entries().size() - this.visibleRows);
            this.leftScroll = Mth.clamp(this.leftScroll + step * 2, 0, max);
            return true;
        }
        if (this.overRight(mouseX, mouseY)) {
            int max = Math.max(0, this.fleet.size() - this.visibleRows);
            this.rightScroll = Mth.clamp(this.rightScroll + step * 2, 0, max);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (this.overLeft(mouseX, mouseY) && button == 0) {
            int index = this.leftScroll + (int) ((mouseY - this.listTop) / ROW_HEIGHT);
            List<S2C_SyncShipCatalogPacket.Entry> entries = this.entries();
            if (index >= 0 && index < entries.size()) {
                this.addShip(entries.get(index));
                return true;
            }
        }
        if (this.overRight(mouseX, mouseY) && button == 1) {
            int index = this.rightScroll + (int) ((mouseY - this.listTop) / ROW_HEIGHT);
            if (index >= 0 && index < this.fleet.size()) {
                this.removeAt(index);
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private boolean overLeft(double x, double y) {
        return x >= this.leftX1 && x <= this.leftX2 && y >= this.listTop && y <= this.panelBottom - 6;
    }

    private boolean overRight(double x, double y) {
        return x >= this.rightX1 && x <= this.rightX2 && y >= this.listTop && y <= this.panelBottom - 6;
    }

    private List<S2C_SyncShipCatalogPacket.Entry> entries() {
        return CatalogClientState.models();
    }

    // ---------------------------------------------------------------- 渲染

    @Override
    public void renderBackground(GuiGraphics guiGraphics) {
        guiGraphics.fill(0, 0, this.width, this.height, 0xFF1A1A1A);
        this.panel(guiGraphics, this.leftX1, this.panelTop, this.leftX2, this.panelBottom);
        this.panel(guiGraphics, this.rightX1, this.panelTop, this.rightX2, this.panelBottom);
    }

    private void panel(GuiGraphics guiGraphics, int x1, int y1, int x2, int y2) {
        guiGraphics.fill(x1, y1, x2, y2, PANEL_COLOR);
        guiGraphics.fill(x1, y1, x2, y1 + 1, PANEL_BORDER);
        guiGraphics.fill(x1, y2 - 1, x2, y2, PANEL_BORDER);
        guiGraphics.fill(x1, y1, x1 + 1, y2, PANEL_BORDER);
        guiGraphics.fill(x2 - 1, y1, x2, y2, PANEL_BORDER);
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);

        guiGraphics.drawCenteredString(this.font, TITLE, this.width / 2, 16, 0xFFFFFF);
        String mapName = this.map == null ? "未知海域" : this.map.getName();
        String nation = CatalogClientState.nationName().isEmpty()
                ? "国家：未下发" : "国家：" + CatalogClientState.nationName();
        guiGraphics.drawCenteredString(this.font,
                Component.literal("战场：" + mapName + "    " + nation), this.width / 2, 40, 0xA0A0A0);

        this.drawLeftPanel(guiGraphics, mouseX, mouseY);
        this.drawRightPanel(guiGraphics, mouseX, mouseY);

        if (this.submitting) {
            guiGraphics.drawCenteredString(this.font, Component.literal("§e提交配兵中..."),
                    this.width / 2, this.height - 58, 0xFFD770);
        } else if (!this.message.isEmpty()) {
            guiGraphics.drawCenteredString(this.font, Component.literal("§c" + this.message),
                    this.width / 2, this.height - 58, 0xFF6B6B);
        } else if (this.selfReady) {
            String readyText = this.opponentReady ? "§a双方已就绪，正在进入战场..." : "§e你已准备，等待对手...";
            guiGraphics.drawCenteredString(this.font, Component.literal(readyText),
                    this.width / 2, this.height - 58, 0xA0FFA0);
        }
    }

    private void drawLeftPanel(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        guiGraphics.drawString(this.font, "可用型号（点击添加）", this.leftX1 + 10, this.panelTop + 12,
                0xA0A0A0, false);
        List<S2C_SyncShipCatalogPacket.Entry> entries = this.entries();
        if (entries.isEmpty()) {
            guiGraphics.drawString(this.font, "舰船目录加载中...", this.leftX1 + 10, this.listTop, 0x909090, false);
            return;
        }

        int maxScroll = Math.max(0, entries.size() - this.visibleRows);
        this.leftScroll = Mth.clamp(this.leftScroll, 0, maxScroll);
        int hoveredIndex = -1;

        guiGraphics.enableScissor(this.leftX1 + 4, this.listTop, this.leftX2 - 4, this.panelBottom - 6);
        try {
            for (int row = 0; row < this.visibleRows; row++) {
                int index = this.leftScroll + row;
                if (index >= entries.size()) {
                    break;
                }
                S2C_SyncShipCatalogPacket.Entry entry = entries.get(index);
                int y = this.listTop + row * ROW_HEIGHT;
                boolean hover = mouseX >= this.leftX1 + 6 && mouseX <= this.leftX2 - 6
                        && mouseY >= y && mouseY < y + ROW_HEIGHT;
                if (hover) {
                    hoveredIndex = index;
                }
                int bg = hover ? 0xFF3A3A3A : 0xFF232323;
                guiGraphics.fill(this.leftX1 + 6, y, this.leftX2 - 6, y + ROW_HEIGHT - 2, bg);
                guiGraphics.drawString(this.font,
                        entry.displayName() + "  (" + entry.pointCost() + " 点)",
                        this.leftX1 + 14, y + 8, 0xE8E8E8, false);
                guiGraphics.drawString(this.font, entry.classDisplayName(),
                        this.leftX2 - 14 - this.font.width(entry.classDisplayName()), y + 8, 0x8A8A8A, false);
            }
        } finally {
            guiGraphics.disableScissor();
        }

        this.drawScrollBar(guiGraphics, this.leftX1 + 2, this.leftX2 - 6, maxScroll, this.leftScroll);

        // 只读武器面板：悬停型号时展示出厂武器
        if (hoveredIndex >= 0 && hoveredIndex < entries.size()) {
            S2C_SyncShipCatalogPacket.Entry entry = entries.get(hoveredIndex);
            if (!entry.weaponLines().isEmpty()) {
                List<Component> lines = new ArrayList<>();
                lines.add(Component.literal(entry.displayName()).withStyle(net.minecraft.ChatFormatting.GOLD));
                for (String weaponLine : entry.weaponLines()) {
                    lines.add(Component.literal("• " + weaponLine)
                            .withStyle(net.minecraft.ChatFormatting.GRAY));
                }
                guiGraphics.renderComponentTooltip(this.font, lines, (int) mouseX, (int) mouseY);
            }
        }
    }

    private void drawRightPanel(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        guiGraphics.drawString(this.font, "已选舰队（右键移除）", this.rightX1 + 10, this.panelTop + 12,
                0xA0A0A0, false);

        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(this.rightX1 + 10, this.panelTop + 26, 0);
        guiGraphics.pose().scale(1.25F, 1.25F, 1.0F);
        guiGraphics.drawString(this.font,
                "当前舰队容量：" + this.usedCapacity + " / " + this.maxCapacity, 0, 0,
                this.usedCapacity > this.maxCapacity ? 0xFF6B6B : 0xFFD770, false);
        guiGraphics.pose().popPose();

        if (this.fleet.isEmpty()) {
            guiGraphics.drawString(this.font, "尚未选择战舰", this.rightX1 + 10, this.listTop, 0x909090, false);
            return;
        }

        int maxScroll = Math.max(0, this.fleet.size() - this.visibleRows);
        this.rightScroll = Mth.clamp(this.rightScroll, 0, maxScroll);

        guiGraphics.enableScissor(this.rightX1 + 4, this.listTop, this.rightX2 - 4, this.panelBottom - 6);
        try {
            for (int row = 0; row < this.visibleRows; row++) {
                int index = this.rightScroll + row;
                if (index >= this.fleet.size()) {
                    break;
                }
                String modelId = this.fleet.get(index);
                int y = this.listTop + row * ROW_HEIGHT;
                boolean hover = mouseX >= this.rightX1 + 6 && mouseX <= this.rightX2 - 6
                        && mouseY >= y && mouseY < y + ROW_HEIGHT;
                guiGraphics.fill(this.rightX1 + 6, y, this.rightX2 - 6, y + ROW_HEIGHT - 2,
                        hover ? 0xFF3A3A3A : 0xFF232323);
                guiGraphics.drawString(this.font, (index + 1) + ". " + CatalogClientState.displayName(modelId),
                        this.rightX1 + 14, y + 8, 0xE8E8E8, false);
                String cost = CatalogClientState.pointCost(modelId) + " 点";
                guiGraphics.drawString(this.font, cost,
                        this.rightX2 - 14 - this.font.width(cost), y + 8, 0xFFD770, false);
            }
        } finally {
            guiGraphics.disableScissor();
        }

        this.drawScrollBar(guiGraphics, this.rightX1 + 2, this.rightX2 - 6, maxScroll, this.rightScroll);
    }

    /** 右侧细滚动条；内容不足一屏时不画。 */
    private void drawScrollBar(GuiGraphics guiGraphics, int x, int right, int maxScroll, int scroll) {
        if (maxScroll <= 0) {
            return;
        }
        int trackTop = this.listTop;
        int trackBottom = this.panelBottom - 8;
        guiGraphics.fill(right - 3, trackTop, right, trackBottom, 0xFF1A1A1A);
        int trackHeight = trackBottom - trackTop;
        int thumbHeight = Math.max(16, trackHeight * this.visibleRows / (this.visibleRows + maxScroll));
        int thumbTop = trackTop + (trackHeight - thumbHeight) * scroll / maxScroll;
        guiGraphics.fill(right - 3, thumbTop, right, thumbTop + thumbHeight, 0xFF7A7A7A);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
