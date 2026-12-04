package com.tacticalwargame.client.screen;

import com.tacticalwargame.map.IslandData;
import com.tacticalwargame.map.MapConfig;
import com.tacticalwargame.network.NetworkHandler;
import com.tacticalwargame.network.packet.C2SEnterFleetSelectPacket;
import com.tacticalwargame.network.packet.C2SRequestMapsPacket;
import com.tacticalwargame.network.packet.C2SSelectMapPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 海战准备 · 选图。双方都选好后才允许进入配兵。
 */
public class MapSelectScreen extends Screen implements com.tacticalwargame.client.MapSelectView {

    private static final Component TITLE = Component.literal("海战准备 - 选择地图");

    private final String challengerName;
    private final String targetName;

    private final List<MapConfig> maps = new ArrayList<>();
    private MapConfig selected;
    /** 选中地图的战场坐标视图（渲染/显示统一用它，避免和 JSON 原始坐标混用）。 */
    private MapConfig selectedView;
    private boolean requested;

    private String ownMapId = "";
    private String ownMapName = "";
    private String opponentMapId = "";
    private String opponentMapName = "";
    private boolean bothSelected;
    private boolean sameMapSelected;
    private String notice = "";

    public MapSelectScreen(String challengerName, String targetName) {
        super(TITLE);
        this.challengerName = challengerName;
        this.targetName = targetName;
    }

    @Override
    protected void init() {
        if (!this.requested) {
            this.requested = true;
            NetworkHandler.sendToServer(new C2SRequestMapsPacket());
        }

        int listLeft = 30;
        int listTop = 92;
        int rowHeight = 30;
        int listWidth = 250;

        int shown = Math.min(this.maps.size(), 11);
        for (int i = 0; i < shown; i++) {
            MapConfig map = this.maps.get(i);
            String label = String.format("%s  ·  %.0fkm  ·  %d",
                    map.getName(), map.getWorldSize() / 1000.0D, map.getMaxCapacity());
            boolean isSelected = this.selected != null && this.selected.getId().equals(map.getId());
            boolean isOpponentPick = !this.opponentMapId.isEmpty() && this.opponentMapId.equals(map.getId());
            String nightTag = map.isNightBattle() ? "  §9[夜战]" : "  §7[昼战]";
            String prefix = (isSelected ? ">> " : "") + (isOpponentPick ? "§c[对手] §r" : "");
            Button button = Button.builder(Component.literal(prefix + label + nightTag), b -> {
                this.selected = map;
                this.selectedView = map.battleView();
                NetworkHandler.sendToServer(new C2SSelectMapPacket(map.getId()));
                this.refresh();
            }).bounds(listLeft, listTop + i * rowHeight, listWidth, 26).build();
            this.addRenderableWidget(button);
        }

        Button enter = Button.builder(Component.literal("进入配兵"), b ->
                        NetworkHandler.sendToServer(new C2SEnterFleetSelectPacket()))
                .bounds(listLeft, this.height - 40, 120, 22).build();
        // 只有“双方都选了”且“选的是同一张”才允许进入配兵
        enter.active = this.bothSelected && this.sameMapSelected;
        this.addRenderableWidget(enter);

        this.addRenderableWidget(Button.builder(Component.literal("返回大厅"), b ->
                        Minecraft.getInstance().setScreen(new VersusSelectScreen()))
                .bounds(listLeft + 130, this.height - 40, 120, 22).build());

        // 热加载：点一下就让服务端重扫地图目录
        this.addRenderableWidget(Button.builder(Component.literal("刷新地图列表"), b -> {
                    this.notice = "正在重载地图配置…";
                    NetworkHandler.sendToServer(new C2SRequestMapsPacket());
                })
                .bounds(this.width - 140, this.height - 40, 120, 22).build());
    }

    public void onMapsSynced(List<MapConfig> synced) {
        this.notice = synced.isEmpty() ? "重载完成：仍没有可用的地图配置" : "已重载：" + synced.size() + " 张地图";
        this.maps.clear();
        this.maps.addAll(synced);
        if (this.selected != null) {
            String id = this.selected.getId();
            this.selected = this.maps.stream()
                    .filter(m -> m.getId().equals(id))
                    .findFirst().orElse(null);
            this.selectedView = this.selected == null ? null : this.selected.battleView();
        }
        this.refresh();
    }

    public void onSelectionSynced(String ownId, String ownName, String opponentId, String opponentName,
                                 boolean both, boolean same) {
        this.ownMapId = ownId == null ? "" : ownId;
        this.ownMapName = ownName == null ? "" : ownName;
        this.opponentMapId = opponentId == null ? "" : opponentId;
        this.opponentMapName = opponentName == null ? "" : opponentName;
        this.bothSelected = both;
        this.sameMapSelected = same;
        this.refresh();
    }

    private void refresh() {
        this.clearWidgets();
        this.init(Minecraft.getInstance(), this.width, this.height);
    }

    @Override
    public void renderBackground(GuiGraphics guiGraphics) {
        // 纯色底：完全遮住背后的世界
        guiGraphics.fill(0, 0, this.width, this.height, 0xFF1A1A1A);
        // 左侧列表分栏
        int listBottom = Math.min(this.height - 84, 92 + Math.min(this.maps.size(), 11) * 30 + 12);
        this.panel(guiGraphics, 20, 66, 292, Math.max(140, listBottom));
    }

    /** 分栏面板：稍浅的灰 + 一圈深色边框。 */
    private void panel(GuiGraphics guiGraphics, int x1, int y1, int x2, int y2) {
        guiGraphics.fill(x1, y1, x2, y2, 0xFF2A2A2A);
        guiGraphics.fill(x1, y1, x2, y1 + 1, 0xFF3D3D3D);
        guiGraphics.fill(x1, y2 - 1, x2, y2, 0xFF3D3D3D);
        guiGraphics.fill(x1, y1, x1 + 1, y2, 0xFF3D3D3D);
        guiGraphics.fill(x2 - 1, y1, x2, y2, 0xFF3D3D3D);
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);

        guiGraphics.drawCenteredString(this.font, TITLE, this.width / 2, 20, 0xFFFFFF);
        String versus = (this.challengerName == null || this.targetName == null)
                ? "对战双方：待同步"
                : this.challengerName + "  vs  " + this.targetName;
        guiGraphics.drawCenteredString(this.font, Component.literal(versus), this.width / 2, 40, 0xFFD770);

        if (this.maps.isEmpty()) {
            guiGraphics.drawString(this.font, "未找到地图配置", 30, 96, 0xE0C060, false);
            guiGraphics.drawString(this.font, "把 JSON 放进 config/tactical_wargame/maps/", 30, 112, 0x999999, false);
            guiGraphics.drawString(this.font, "再点右下角「刷新地图列表」，无需重启", 30, 126, 0x999999, false);
        }

        guiGraphics.drawString(this.font, "地图列表", 30, 76, 0xA0A0A0, false);
        this.renderDetails(guiGraphics);

        String own = this.ownMapName.isEmpty() ? "尚未选择" : this.ownMapName;
        String opp = this.opponentMapName.isEmpty() ? "尚未选择" : this.opponentMapName;
        guiGraphics.drawString(this.font, "你选择了 §b" + own, 30, this.height - 66, 0xC0C0C0, false);
        guiGraphics.drawString(this.font, "对手选择了 §c" + opp, 30, this.height - 52, 0xC0C0C0, false);
        if (!this.notice.isEmpty()) {
            guiGraphics.drawString(this.font, "§e" + this.notice, 30, this.height - 80, 0xFFD770, false);
        }
        if (!this.bothSelected) {
            guiGraphics.drawString(this.font, "§7双方都选好后才能进入配兵", 160, this.height - 59, 0x909090, false);
        } else if (!this.sameMapSelected) {
            guiGraphics.drawString(this.font, "§c双方选择不一致，请协商后重选。",
                    160, this.height - 59, 0xFF6B6B, false);
        }
    }

    private void renderDetails(GuiGraphics guiGraphics) {
        int left = 300;
        int top = 92;
        int right = this.width - 30;
        this.panel(guiGraphics, left - 10, top - 12, right,
                Math.min(this.height - 74, top + 210));

        MapConfig map = this.selected;
        if (map == null) {
            guiGraphics.drawString(this.font, "点击左侧地图查看详情", left, top, 0x808080, false);
            return;
        }

        guiGraphics.drawString(this.font, map.getName(), left, top, 0xFFFFFF, false);
        guiGraphics.drawString(this.font, "ID   " + map.getId(), left, top + 18, 0xA0A0A0, false);
        guiGraphics.drawString(this.font, String.format("尺寸   %.0f km", map.getWorldSize() / 1000.0D),
                left, top + 34, 0xA0A0A0, false);
        guiGraphics.drawString(this.font, "舰队上限   " + map.getMaxCapacity(), left, top + 50, 0xA0A0A0, false);
        guiGraphics.drawString(this.font, "岛屿数量   " + map.getIslands().size(), left, top + 66, 0xA0A0A0, false);

        // 坐标一律用战场坐标系（原点在地图中心），JSON 原始坐标只留在文件里
        MapConfig view = this.selectedView == null ? map.battleView() : this.selectedView;
        guiGraphics.drawString(this.font, String.format("蓝方出生点 (%.0f, %.0f) 范围 %.0f",
                view.getSpawnAX(), view.getSpawnAY(), view.getSpawnARadius()), left, top + 88, 0x6FA8FF, false);
        guiGraphics.drawString(this.font, String.format("红方出生点 (%.0f, %.0f) 范围 %.0f",
                view.getSpawnBX(), view.getSpawnBY(), view.getSpawnBRadius()), left, top + 104, 0xFF8080, false);

        int y = top + 130;
        for (IslandData island : map.getIslands()) {
            if (y > this.height - 90) {
                guiGraphics.drawString(this.font, "…", left, y, 0x808080, false);
                break;
            }
            guiGraphics.drawString(this.font, island.getId() + "   " + island.getPoints().size() + " 个顶点",
                    left, y, 0x7EC88C, false);
            y += 14;
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
