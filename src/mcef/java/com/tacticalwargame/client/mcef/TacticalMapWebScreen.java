package com.tacticalwargame.client.mcef;

import com.cinemamod.mcef.MCEF;
import com.cinemamod.mcef.MCEFBrowser;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.logging.LogUtils;
import com.tacticalwargame.client.ClientBattleState;
import com.tacticalwargame.map.IslandData;
import com.tacticalwargame.map.MapConfig;
import com.tacticalwargame.network.NetworkHandler;
import com.tacticalwargame.network.packet.C2S_LeaveBattlePacket;
import com.tacticalwargame.combat.FireStrategy;
import com.tacticalwargame.combat.FireWeaponMode;
import com.tacticalwargame.combat.FireWeaponType;
import com.tacticalwargame.network.packet.C2S_FireWeaponPacket;
import com.tacticalwargame.network.packet.C2SSteerFleetPacket;
import com.tacticalwargame.network.packet.C2S_FormationPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraftforge.fml.loading.FMLPaths;
import org.cef.browser.CefBrowser;
import org.cef.browser.CefFrame;
import org.cef.browser.CefMessageRouter;
import org.cef.callback.CefQueryCallback;
import org.cef.handler.CefMessageRouterHandler;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;

import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.List;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * MCEF 版战术海图（静态底图阶段）。
 *
 * <p>只负责：地形数据下发、摄像机/缩放输入转发、ESC 退出确认。
 * 不接实体、阵型、开火 —— 这些仍由旧的 {@code TacticalMapScreen} 处理。</p>
 */
public class TacticalMapWebScreen extends Screen implements CefMessageRouterHandler, com.tacticalwargame.client.TacticalMapView {

    private static final Logger LOGGER = LogUtils.getLogger();

    private final int side;
    private MCEFBrowser browser;
    private CefMessageRouter router;
    private boolean browserFocused;
    private String status = "正在初始化 MCEF…";
    private int pushTimer = 10;
    private int worldTimer = 4;
    private long lastMouseMoveAt;
    private boolean panning;
    private double panLastX;
    private double panLastY;
    private double panAccumX;
    private double panAccumY;
    private long lastPanFlushAt;
    private int pushCount;
    private boolean exitConfirmOpen;
    private int ticks;

    public TacticalMapWebScreen(int side) {
        super(Component.literal("战术海图（Web）"));
        this.side = side;
    }

    @Override
    protected void init() {
        super.init();
        this.ensureBrowser();
    }

    @Override
    public void tick() {
        this.ticks++;
        if (this.browser == null) {
            return;
        }
        if (this.pushCount < 15) {
            if (--this.pushTimer <= 0) {
                this.pushTimer = 10;
                this.pushCount++;
                this.pushData();
            }
        }
        // 实时层：每 4 tick（0.2s）推一次舰船快照，前端负责 200ms 插值
        if (--this.worldTimer <= 0) {
            this.worldTimer = 4;
            this.pushWorld();
        }
    }

    private void ensureBrowser() {
        if (this.browser != null) {
            this.resizeBrowser();
            return;
        }
        if (!MCEF.isInitialized()) {
            this.status = "MCEF 尚未初始化";
            return;
        }
        try {
            String url = this.extractPage() + "?scale=" + this.guiScale();
            this.installRouter();
            this.browser = MCEF.createBrowser(url, false);
            if (this.browser == null) {
                this.status = "createBrowser 返回 null";
                return;
            }
            this.browser.setFocus(true);
            this.resizeBrowser();
            this.pushData();
        } catch (Throwable t) {
            LOGGER.error("[MCEF] 海图初始化失败", t);
            this.status = "初始化失败：" + t.getMessage();
        }
    }

    private void installRouter() {
        if (this.router != null) {
            return;
        }
        CefMessageRouter.CefMessageRouterConfig config =
                new CefMessageRouter.CefMessageRouterConfig("cefQuery", "cefQueryCancel");
        this.router = CefMessageRouter.create(config, this);
        MCEF.getClient().getHandle().addMessageRouter(this.router);
    }

    private void removeRouter() {
        if (this.router == null) {
            return;
        }
        try {
            if (MCEF.isInitialized()) {
                MCEF.getClient().getHandle().removeMessageRouter(this.router);
            }
            this.router.dispose();
        } catch (Throwable t) {
            LOGGER.warn("[MCEF] 移除路由失败", t);
        }
        this.router = null;
    }

    @Override
    public void removed() {
        this.removeRouter();
        if (this.browser != null) {
            try {
                this.browser.close();
            } catch (Throwable ignored) {
            }
            this.browser = null;
        }
        super.removed();
    }

    private void resizeBrowser() {
        if (this.browser == null) {
            return;
        }
        this.browser.resize(this.pixelWidth(), this.pixelHeight());
    }

    private double guiScale() {
        return Math.max(1.0D, Minecraft.getInstance().getWindow().getGuiScale());
    }

    /** 渲染缩放系数：全屏时封顶 1600x900，由 MC 放大贴图，降低 CEF 光栅化开销。 */
    private double renderFactor() {
        double scale = this.guiScale();
        double pw = this.width * scale;
        double ph = this.height * scale;
        double f = Math.min(1.0D, Math.min(1600.0D / Math.max(1.0D, pw),
                900.0D / Math.max(1.0D, ph)));
        return Math.max(0.5D, f);
    }

    private int pixelWidth() {
        return Math.max(64, (int) Math.round(this.width * this.guiScale() * this.renderFactor()));
    }

    private int pixelHeight() {
        return Math.max(64, (int) Math.round(this.height * this.guiScale() * this.renderFactor()));
    }

    @Override
    public void resize(Minecraft minecraft, int width, int height) {
        super.resize(minecraft, width, height);
        this.resizeBrowser();
    }

    private String extractPage() throws Exception {
        Path dir = FMLPaths.CONFIGDIR.get().resolve("tactical_wargame").resolve("web");
        Files.createDirectories(dir);
        Path target = dir.resolve("tactical_map.html");
        try (InputStream in = TacticalMapWebScreen.class.getResourceAsStream(
                "/assets/tactical_wargame/web/tactical_map.html")) {
            if (in == null) {
                throw new IllegalStateException("jar 内缺少 web/tactical_map.html");
            }
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        }
        Path spriteDir = dir.resolve("ships");
        Files.createDirectories(spriteDir);
        String[] classes = {"destroyer", "light_cruiser", "heavy_cruiser", "torpedo_cruiser",
                "fast_battleship", "battleship", "light_carrier", "carrier", "transport"};
        for (String cls : classes) {
            for (String side : new String[]{"blue", "red"}) {
                String name = "ship_" + cls + "_" + side + ".png";
                try (InputStream sprite = TacticalMapWebScreen.class.getResourceAsStream(
                        "/assets/tactical_wargame/textures/gui/ships/" + name)) {
                    if (sprite != null) {
                        Files.copy(sprite, spriteDir.resolve(name), StandardCopyOption.REPLACE_EXISTING);
                    }
                }
            }
        }
        return target.toUri().toString();    }

    // ---------------------------------------------------------------- 渲染

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        guiGraphics.fill(0, 0, this.width, this.height, 0xFF0A1118);
        if (this.browser != null) {
            this.drawBrowserTexture(guiGraphics);
        } else {
            guiGraphics.drawString(this.font, this.status, 8, 8, 0xFFFFC24B, false);
        }
        super.render(guiGraphics, mouseX, mouseY, partialTick);
    }

    private void drawBrowserTexture(GuiGraphics guiGraphics) {
        int textureId = this.browser.getRenderer().getTextureID();
        if (textureId <= 0) {
            return;
        }
        int w = this.width;
        int h = this.height;
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, textureId);
        RenderSystem.enableBlend();
        Matrix4f matrix = guiGraphics.pose().last().pose();
        BufferBuilder buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        buffer.vertex(matrix, 0, h, 0.0F).uv(0.0F, 1.0F).endVertex();
        buffer.vertex(matrix, w, h, 0.0F).uv(1.0F, 1.0F).endVertex();
        buffer.vertex(matrix, w, 0, 0.0F).uv(1.0F, 0.0F).endVertex();
        buffer.vertex(matrix, 0, 0, 0.0F).uv(0.0F, 0.0F).endVertex();
        BufferUploader.drawWithShader(buffer.end());
        RenderSystem.disableBlend();
    }

    // ---------------------------------------------------------------- 输入

    private boolean inBrowser(double mx, double my) {
        return mx >= 0 && mx < this.width && my >= 0 && my < this.height;
    }

    private int localX(double mx) {
        return (int) Math.round(mx * this.guiScale() * this.renderFactor());
    }

    private int localY(double my) {
        return (int) Math.round(my * this.guiScale() * this.renderFactor());
    }

    private static int cefButton(int mcButton) {
        return switch (mcButton) {
            case 1 -> 2;
            case 2 -> 1;
            default -> mcButton;
        };
    }

    /** 把累积的拖拽位移合并成一次 JS 调用（最多 16ms 一次），避免事件洪泛。 */
    private void flushPan() {
        if (this.browser == null) {
            this.panAccumX = 0.0D;
            this.panAccumY = 0.0D;
            return;
        }
        long now = System.currentTimeMillis();
        if (now - this.lastPanFlushAt < 16L) {
            return;
        }
        if (Math.abs(this.panAccumX) < 0.01D && Math.abs(this.panAccumY) < 0.01D) {
            return;
        }
        this.lastPanFlushAt = now;
        double cssPerGui = this.guiScale() * this.renderFactor();
        double dx = this.panAccumX * cssPerGui;
        double dy = this.panAccumY * cssPerGui;
        this.panAccumX = 0.0D;
        this.panAccumY = 0.0D;
        try {
            this.browser.executeJavaScript("window.panBy(" + dx + "," + dy + ");", "", 0);
        } catch (Throwable ignored) {
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (this.browser != null && inBrowser(mx, my)) {
            this.browserFocused = true;
            this.browser.setFocus(true);
            // 右键（MC button 1）开始平移：由 Java 直接驱动 JS，绕过 CEF 右键事件
            if (button == 1) {
                this.panning = true;
                this.panLastX = mx;
                this.panLastY = my;
                return true;
            }
            int px = localX(mx);
            int py = localY(my);
            this.browser.sendMouseMove(px, py);
            this.browser.sendMousePress(px, py, cefButton(button));
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (button == 1) {
            this.panning = false;
            this.flushPan();
        }
        if (this.browser != null) {
            this.browser.sendMouseRelease(localX(mx), localY(my), cefButton(button));
        }
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public void mouseMoved(double mx, double my) {
        // 节流：最多每 16ms 转发一次，避免高频事件压垮 CEF
        long now = System.currentTimeMillis();
        if (this.browser != null && now - this.lastMouseMoveAt >= 16L) {
            this.lastMouseMoveAt = now;
            this.browser.sendMouseMove(localX(mx), localY(my));
        }
        super.mouseMoved(mx, my);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (this.panning) {
            this.panAccumX += mx - this.panLastX;
            this.panAccumY += my - this.panLastY;
            this.panLastX = mx;
            this.panLastY = my;
            this.flushPan();
            return true;
        }
        long now = System.currentTimeMillis();
        if (this.browser != null && now - this.lastMouseMoveAt >= 16L) {
            this.lastMouseMoveAt = now;
            this.browser.sendMouseMove(localX(mx), localY(my));
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        if (this.browser != null && inBrowser(mx, my)) {
            // 缩放也走 Java 直接调用，坐标用 GUI 像素（= 页面 CSS 像素）
            double cssPerGui = this.guiScale() * this.renderFactor();
            double px = mx * cssPerGui;
            double py = my * cssPerGui;
            try {
                this.browser.executeJavaScript(
                        "window.zoomAtScreen(" + px + "," + py + "," + delta + ");", "", 0);
            } catch (Throwable ignored) {
            }
            return true;
        }
        return super.mouseScrolled(mx, my, delta);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_A) {
            if (this.browser != null) {
                this.browser.executeJavaScript("window.setAimMode(true);", "", 0);
            }
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_C) {
            if (this.browser != null) {
                this.browser.executeJavaScript("window.centerOnFleet();", "", 0);
            }
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_F) {
            if (this.browser != null) {
                this.browser.executeJavaScript("window.toggleAutoFire();", "", 0);
            }
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            this.exitConfirmOpen = true;
            this.showExitConfirm();
            return true;
        }
        if (this.browser != null && this.browserFocused) {
            this.browser.sendKeyPress(keyCode, scanCode, modifiers);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (this.browser != null && this.browserFocused) {
            this.browser.sendKeyRelease(keyCode, scanCode, modifiers);
            return true;
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (this.browser != null && this.browserFocused) {
            this.browser.sendKeyTyped(codePoint, modifiers);
            return true;
        }
        return super.charTyped(codePoint, modifiers);
    }

    private void showExitConfirm() {
        if (this.browser == null) {
            return;
        }
        try {
            this.browser.executeJavaScript("window.showExitConfirm();", "", 0);
        } catch (Throwable t) {
            LOGGER.warn("[MCEF] 显示退出确认失败", t);
        }
    }

    // ---------------------------------------------------------------- 数据

    private void pushData() {
        if (this.browser == null) {
            return;
        }
        MapConfig map = ClientBattleState.map();
        if (map == null) {
            LOGGER.warn("[MCEF] 海图缺少 MapConfig，暂不下发地形");
            return;
        }
        JsonObject root = new JsonObject();
        root.addProperty("minX", map.minX());
        root.addProperty("minY", map.minY());
        root.addProperty("maxX", map.maxX());
        root.addProperty("maxY", map.maxY());
        root.addProperty("worldSize", map.getWorldSize());
        root.addProperty("night", map.isNightBattle());
        root.addProperty("side", this.side);

        JsonArray islands = new JsonArray();
        for (IslandData island : map.getIslands()) {
            JsonObject item = new JsonObject();
            JsonArray points = new JsonArray();
            for (Point2D.Double point : island.getPoints()) {
                JsonObject p = new JsonObject();
                p.addProperty("x", point.x);
                p.addProperty("y", point.y);
                points.add(p);
            }
            item.add("points", points);
            islands.add(item);
        }
        root.add("islands", islands);

        try {
            this.browser.executeJavaScript("window.receiveTerrain(" + root + ");", "", 0);
        } catch (Throwable t) {
            LOGGER.error("[MCEF] 下发地形失败", t);
        }
    }

    /** 实时层：舰船位置/朝向/血量（只读）。 */
    private void pushWorld() {
        if (this.browser == null) {
            return;
        }
        long now = System.currentTimeMillis();
        JsonObject root = new JsonObject();
        JsonArray ships = new JsonArray();
        for (com.tacticalwargame.client.ClientShip ship : ClientBattleState.ships()) {
            JsonObject item = new JsonObject();
            item.addProperty("id", ship.getId());
            item.addProperty("mine", ship.isMine());
            item.addProperty("name", ship.getDisplayName());
            item.addProperty("x", ship.renderX(now));
            item.addProperty("y", ship.renderY(now));
            item.addProperty("heading", ship.renderHeading(now));
            item.addProperty("hp", ship.getHp());
            item.addProperty("maxHp", ship.getMaxHp());
            item.addProperty("buoyancy", ship.getBuoyancy());
            item.addProperty("floodRate", ship.getFloodRate());
            item.addProperty("hull", ship.getHullLength());
            item.addProperty("speed", ship.getSpeed());
            item.addProperty("classId", ship.getClassId());
            item.addProperty("ai", ship.isAi());
            item.addProperty("vis", ship.getVisibility());
            item.addProperty("gunCd", ship.getMainGunCooldown());
            item.addProperty("gunAmmo", ship.getMainGunAmmo());
            item.addProperty("torpAmmo", ship.getTorpedoAmmo());
            item.addProperty("wreck", ship.isWreck());
            item.addProperty("grounded", ship.isGrounded());
            item.addProperty("fire", ship.getFireCount());
            item.addProperty("torpType", ship.getTorpedoWeaponId());
            ships.add(item);
        }
        com.tacticalwargame.map.MapConfig map = ClientBattleState.map();
        if (map != null) {
            root.addProperty("missionType", map.getVictory().getType());
            root.addProperty("missionDefender", map.getVictory().getDefender());
        }
        root.add("ships", ships);
        try {
            this.browser.executeJavaScript("window.receiveWorld(" + root + ");", "", 0);
        } catch (Throwable t) {
            LOGGER.error("[MCEF] 下发实时数据失败", t);
        }
    }

    @Override
    public void onFireResult(java.util.List<String> failures) {
        if (this.browser == null || failures == null || failures.isEmpty()) {
            return;
        }
        com.google.gson.JsonArray arr = new com.google.gson.JsonArray();
        for (String f : failures) {
            arr.add(f);
        }
        try {
            this.browser.executeJavaScript("window.onFireResult(" + arr + ");", "", 0);
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onPlanes(java.util.List<com.tacticalwargame.network.packet.S2C_SyncPlanesPacket.Entry> planes) {
        if (this.browser == null || planes == null) {
            return;
        }
        com.google.gson.JsonArray arr = new com.google.gson.JsonArray();
        for (com.tacticalwargame.network.packet.S2C_SyncPlanesPacket.Entry e : planes) {
            com.google.gson.JsonObject o = new com.google.gson.JsonObject();
            o.addProperty("id", e.id());
            o.addProperty("x", e.x());
            o.addProperty("y", e.y());
            o.addProperty("high", e.high());
            o.addProperty("remain", e.remainTicks());
            o.addProperty("mine", e.mine());
            arr.add(o);
        }
        try {
            this.browser.executeJavaScript("window.receivePlanes(" + arr + ");", "", 0);
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onBattleLog(String line) {
        if (this.browser == null || line == null) {
            return;
        }
        String json = new com.google.gson.Gson().toJson(line);
        try {
            this.browser.executeJavaScript("window.pushLog(" + json + ");", "", 0);
        } catch (Throwable ignored) {
        }
    }

    // ---------------------------------------------------------------- 实时层事件

    @Override
    public void onShellFiredCurve(int attackerId, double startX, double startY,
                                 double targetX, double targetY, int flightTicks, boolean torpedo,
                                 float[] curve) {
        if (this.browser == null) {
            return;
        }
        JsonObject json = new JsonObject();
        json.addProperty("attackerId", attackerId);
        json.addProperty("startX", startX);
        json.addProperty("startY", startY);
        json.addProperty("targetX", targetX);
        json.addProperty("targetY", targetY);
        json.addProperty("flightTicks", flightTicks);
        if (curve != null) {
            com.google.gson.JsonArray curveArray = new com.google.gson.JsonArray();
            for (float v : curve) {
                curveArray.add(v);
            }
            json.add("curve", curveArray);
        }
        try {
            this.browser.executeJavaScript("window.spawnShell(" + json + ");", "", 0);
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onShellFired(double startX, double startY, double targetX, double targetY,
                             int flightTicks) {
        if (this.browser == null) {
            return;
        }
        JsonObject json = new JsonObject();
        json.addProperty("startX", startX);
        json.addProperty("startY", startY);
        json.addProperty("targetX", targetX);
        json.addProperty("targetY", targetY);
        json.addProperty("flightTicks", flightTicks);

        try {
            this.browser.executeJavaScript("window.spawnShell(" + json + ");", "", 0);
        } catch (Throwable t) {
            LOGGER.warn("[MCEF] spawnShell 失败", t);
        }
    }

    @Override
    public void onShellFiredCurve(long id, int attackerId, double startX, double startY,
                                 double targetX, double targetY, int flightTicks, boolean torpedo,
                                 float[] curve) {
        if (this.browser == null) {
            return;
        }
        JsonObject json = new JsonObject();
        json.addProperty("id", id);
        json.addProperty("attackerId", attackerId);
        json.addProperty("startX", startX);
        json.addProperty("startY", startY);
        json.addProperty("targetX", targetX);
        json.addProperty("targetY", targetY);
        json.addProperty("flightTicks", flightTicks);
        json.addProperty("torpedo", torpedo);
        if (curve != null) {
            com.google.gson.JsonArray curveArray = new com.google.gson.JsonArray();
            for (float v : curve) {
                curveArray.add(v);
            }
            json.add("curve", curveArray);
        }
        try {
            this.browser.executeJavaScript("window.spawnShell(" + json + ");", "", 0);
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onShellFiredCurve(long id, int attackerId, double startX, double startY,
                                 double targetX, double targetY, int flightTicks, boolean torpedo,
                                 float[] curve, double weakM, double strongM, double wakeScale) {
        if (this.browser == null) {
            return;
        }
        JsonObject json = new JsonObject();
        json.addProperty("id", id);
        json.addProperty("attackerId", attackerId);
        json.addProperty("startX", startX);
        json.addProperty("startY", startY);
        json.addProperty("targetX", targetX);
        json.addProperty("targetY", targetY);
        json.addProperty("flightTicks", flightTicks);
        json.addProperty("torpedo", torpedo);
        json.addProperty("weakM", weakM);
        json.addProperty("strongM", strongM);
        json.addProperty("wakeScale", wakeScale);
        if (curve != null) {
            com.google.gson.JsonArray curveArray = new com.google.gson.JsonArray();
            for (float v : curve) {
                curveArray.add(v);
            }
            json.add("curve", curveArray);
        }
        try {
            this.browser.executeJavaScript("window.spawnShell(" + json + ");", "", 0);
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onShellImpact(long id, double x, double y, boolean hit, double damage) {
        if (this.browser == null) {
            return;
        }
        JsonObject json = new JsonObject();
        json.addProperty("id", id);
        json.addProperty("x", x);
        json.addProperty("y", y);
        json.addProperty("hit", hit);
        json.addProperty("damage", damage);
        try {
            this.browser.executeJavaScript("window.spawnImpact(" + json + ");", "", 0);
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onShellImpact(double x, double y, boolean hit, double damage) {
        if (this.browser == null) {
            return;
        }
        JsonObject json = new JsonObject();
        json.addProperty("x", x);
        json.addProperty("y", y);
        json.addProperty("hit", hit);
        json.addProperty("damage", damage);
        try {
            this.browser.executeJavaScript("window.spawnImpact(" + json + ");", "", 0);
        } catch (Throwable t) {
            LOGGER.warn("[MCEF] spawnImpact 失败", t);
        }
    }

    // ---------------------------------------------------------------- JS 消息

    @Override
    public boolean onQuery(CefBrowser browser, CefFrame frame, long queryId, String request,
                           boolean persistent, CefQueryCallback callback) {
        try {
            JsonObject json = JsonParser.parseString(request).getAsJsonObject();
            String action = json.has("action") ? json.get("action").getAsString() : "";
            LOGGER.debug("[MCEF] 海图消息 action={}", action);
            switch (action) {
                case "REQUEST_DATA" -> {
                    this.pushData();
                    callback.success("OK");
                }
                case "FIRE" -> {
                    List<Integer> attackers = new ArrayList<>();
                    JsonArray array = json.has("attackers")
                            ? json.getAsJsonArray("attackers") : new JsonArray();
                    for (com.google.gson.JsonElement el : array) {
                        attackers.add(el.getAsInt());
                    }
                    int targetId = json.has("targetId") ? json.get("targetId").getAsInt() : -1;
                    String weaponId = json.has("weapon") ? json.get("weapon").getAsString() : "MAIN_GUN";
                    FireWeaponType weapon = "TORPEDO".equalsIgnoreCase(weaponId)
                            ? FireWeaponType.TORPEDO : FireWeaponType.MAIN_GUN;
                    com.tacticalwargame.client.ClientShip target = ClientBattleState.ship(targetId);
                    if (!attackers.isEmpty() && target != null) {
                        long now = System.currentTimeMillis();
                        NetworkHandler.sendToServer(new C2S_FireWeaponPacket(
                                attackers, List.of(targetId), FireWeaponMode.AUTO,
                                FireStrategy.NEAREST, weapon,
                                target.renderX(now), target.renderY(now)));
                        callback.success("OK");
                    } else {
                        callback.failure(400, "no selection");
                    }
                }
                case "TORPEDO_FIRE" -> {
                    List<Integer> ships = new ArrayList<>();
                    JsonArray shipArr = json.has("ships") ? json.getAsJsonArray("ships") : new JsonArray();
                    for (com.google.gson.JsonElement el : shipArr) {
                        ships.add(el.getAsInt());
                    }
                    double tx = json.has("targetX") ? json.get("targetX").getAsDouble() : 0.0D;
                    double ty = json.has("targetY") ? json.get("targetY").getAsDouble() : 0.0D;
                    double depth = json.has("depth") ? json.get("depth").getAsDouble() : 4.0D;
                    double trange = json.has("range") ? json.get("range").getAsDouble() : 20000.0D;
                    if (!ships.isEmpty()) {
                        NetworkHandler.sendToServer(new C2S_FireWeaponPacket(
                                ships, new ArrayList<>(), FireWeaponMode.MANUAL,
                                FireStrategy.NEAREST, FireWeaponType.TORPEDO, tx, ty, depth, trange));
                        callback.success("OK");
                    } else {
                        callback.failure(400, "no ships");
                    }
                }
                case "MANUAL_FIRE" -> {
                    List<Integer> ids = new ArrayList<>();
                    JsonArray arr = json.has("ships") ? json.getAsJsonArray("ships") : new JsonArray();
                    for (com.google.gson.JsonElement el : arr) {
                        ids.add(el.getAsInt());
                    }
                    double tx = json.has("targetX") ? json.get("targetX").getAsDouble() : 0.0D;
                    double ty = json.has("targetY") ? json.get("targetY").getAsDouble() : 0.0D;
                    if (!ids.isEmpty()) {
                        NetworkHandler.sendToServer(new C2S_FireWeaponPacket(
                                ids, new ArrayList<>(), FireWeaponMode.MANUAL,
                                FireStrategy.NEAREST, FireWeaponType.MAIN_GUN, tx, ty));
                        callback.success("OK");
                    } else {
                        callback.failure(400, "no ships");
                    }
                }
                case "LAUNCH_PLANE" -> {
                    JsonArray arr = json.has("ships") ? json.getAsJsonArray("ships") : new JsonArray();
                    if (arr.size() == 0) {
                        callback.failure(400, "no ships");
                    } else {
                        int shipId = arr.get(0).getAsInt();
                        double px = json.has("x") ? json.get("x").getAsDouble() : 0.0D;
                        double py = json.has("y") ? json.get("y").getAsDouble() : 0.0D;
                        boolean high = json.has("high") && json.get("high").getAsBoolean();
                        NetworkHandler.sendToServer(
                                new com.tacticalwargame.network.packet.C2S_LaunchPlanePacket(
                                        shipId, px, py, high));
                        callback.success("OK");
                    }
                }
                case "STEER" -> {
                    List<Integer> ids = new ArrayList<>();
                    JsonArray arr = json.has("ships") ? json.getAsJsonArray("ships") : new JsonArray();
                    for (com.google.gson.JsonElement el : arr) {
                        ids.add(el.getAsInt());
                    }
                    double heading = json.has("heading") ? json.get("heading").getAsDouble() : 0.0D;
                    double pct = json.has("speedPct") ? json.get("speedPct").getAsDouble() : 1.0D;
                    pct = Math.max(0.0D, Math.min(1.0D, pct));
                    if (!ids.isEmpty()) {
                        NetworkHandler.sendToServer(new C2SSteerFleetPacket(ids, heading, 180.0D * pct));
                        callback.success("OK");
                    } else {
                        callback.failure(400, "no ships");
                    }
                }
                case "FORMATION" -> {
                    List<Integer> ids = new ArrayList<>();
                    JsonArray arr = json.has("ships") ? json.getAsJsonArray("ships") : new JsonArray();
                    for (com.google.gson.JsonElement el : arr) {
                        ids.add(el.getAsInt());
                    }
                    String type = json.has("formation") ? json.get("formation").getAsString() : "LINE_AHEAD";
                    int flagship = json.has("flagship") ? json.get("flagship").getAsInt() : (ids.isEmpty() ? -1 : ids.get(0));
                    double fx = json.has("x") ? json.get("x").getAsDouble() : 0.0D;
                    double fy = json.has("y") ? json.get("y").getAsDouble() : 0.0D;
                    double fh = json.has("heading") ? json.get("heading").getAsDouble() : 0.0D;
                    if (!ids.isEmpty()) {
                        NetworkHandler.sendToServer(new C2S_FormationPacket(
                                ids, type, flagship, fx, fy, fh));
                        callback.success("OK");
                    } else {
                        callback.failure(400, "no ships");
                    }
                }
                case "CONFIRM_EXIT" -> {
                    this.exitConfirmOpen = false;
                    NetworkHandler.sendToServer(new C2S_LeaveBattlePacket());
                    ClientBattleState.clear();
                    Minecraft.getInstance().setScreen(null);
                    callback.success("OK");
                }
                case "CANCEL_EXIT" -> {
                    this.exitConfirmOpen = false;
                    if (this.browser != null) {
                        this.browser.executeJavaScript("window.hideExitConfirm();", "", 0);
                    }
                    callback.success("OK");
                }
                default -> callback.failure(400, "unknown action");
            }
        } catch (Throwable t) {
            LOGGER.error("[MCEF] 处理海图消息失败: {}", request, t);
            if (callback != null) {
                callback.failure(500, "bad json");
            }
        }
        return true;
    }

    @Override
    public void onQueryCanceled(CefBrowser browser, CefFrame frame, long queryId) {
    }

    @Override
    public void setNativeRef(String ident, long nativeRef) {
    }

    @Override
    public long getNativeRef(String ident) {
        return 0L;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
