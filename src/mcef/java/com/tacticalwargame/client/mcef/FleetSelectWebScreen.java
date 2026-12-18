package com.tacticalwargame.client.mcef;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.logging.LogUtils;
import com.tacticalwargame.client.CatalogClientState;
import com.tacticalwargame.client.FleetSelectView;
import com.tacticalwargame.client.screen.FleetSelectScreen;
import com.tacticalwargame.map.MapConfig;
import com.tacticalwargame.network.NetworkHandler;
import com.tacticalwargame.network.packet.C2S_FleetCompositionPacket;
import com.tacticalwargame.network.packet.C2S_PlayerReadyPacket;
import com.tacticalwargame.network.packet.C2S_RequestShipCatalogPacket;
import com.tacticalwargame.network.packet.S2C_SyncShipCatalogPacket;
import com.tacticalwargame.ship.SelectedShip;
import com.cinemamod.mcef.MCEF;
import com.cinemamod.mcef.MCEFBrowser;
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

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

/**
 * MCEF 版配兵界面（灰度）。数据与旧 {@link FleetSelectScreen} 完全一致：
 * 目录来自 {@link CatalogClientState}，提交走同一个网络包。
 *
 * <p>Java → JS：{@code window.receiveData(json)}
 * <p>JS → Java：{@code window.cefQuery({request: json})}，action = READY / RETURN_TO_JAVA / REQUEST_DATA
 */
public class FleetSelectWebScreen extends Screen
        implements CefMessageRouterHandler, FleetSelectView {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int MARGIN = 8;

    private final int maxCapacity;
    private final MapConfig map;

    private MCEFBrowser browser;
    private CefMessageRouter router;
    private boolean browserFocused;
    private String status = "正在初始化 MCEF…";
    private boolean submitting;
    private boolean selfReady;
    private boolean opponentReady;
    private int catalogRequestCooldown;
    private int pushTimer = 10;
    private int pushCount;

    public FleetSelectWebScreen(int maxCapacity, MapConfig map) {
        super(Component.literal("配兵（Web）"));
        this.maxCapacity = maxCapacity;
        this.map = map;
    }

    // ---------------------------------------------------------------- 生命周期

    @Override
    protected void init() {
        super.init();
        // 旧 FleetSelectScreen 在 init 里请求目录；Web 版也必须发，否则服务端不会下发舰船列表
        NetworkHandler.sendToServer(new C2S_RequestShipCatalogPacket());
        this.catalogRequestCooldown = 20;
        this.ensureBrowser();
    }

    @Override
    public void tick() {
        // 页面脚本可能比首包晚加载：前几秒定时重推，确保 window.receiveData 已就绪后还能拿到数据
        if (this.browser != null && this.pushCount < 15) {
            if (--this.pushTimer <= 0) {
                this.pushTimer = 10;
                this.pushCount++;
                this.pushData();
            }
        }
        // 目录没到就每秒重试一次，避免首包丢失/时序问题
        if (CatalogClientState.isEmpty()) {
            if (--this.catalogRequestCooldown <= 0) {
                this.catalogRequestCooldown = 20;
                NetworkHandler.sendToServer(new C2S_RequestShipCatalogPacket());
                LOGGER.info("[MCEF] 舰船目录仍为空，重新请求");
            }
        }
    }

    @Override
    public void removed() {
        // 界面被替换（例如进入配兵）或关闭时都会走这里。必须注销消息路由，
        // 否则旧页面的路由会继续接管新页面的 cefQuery，导致 "unknown action"。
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
                this.status = "MCEF.createBrowser 返回 null";
                return;
            }
            this.browser.setFocus(true);
            this.resizeBrowser();
            this.pushData();
            this.status = "已连接";
        } catch (Throwable t) {
            LOGGER.error("[MCEF] 配兵界面初始化失败", t);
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

    private void resizeBrowser() {
        if (this.browser == null) {
            return;
        }
        this.browser.resize(this.pixelWidth(), this.pixelHeight());
    }

    private double guiScale() {
        return Math.max(1.0D, Minecraft.getInstance().getWindow().getGuiScale());
    }

    private int pixelWidth() {
        return Math.max(64, (int) Math.round((this.width - MARGIN * 2) * this.guiScale()));
    }

    private int pixelHeight() {
        return Math.max(64, (int) Math.round((this.height - MARGIN * 2) * this.guiScale()));
    }

    @Override
    public void resize(Minecraft minecraft, int width, int height) {
        super.resize(minecraft, width, height);
        this.resizeBrowser();
    }

    private String extractPage() throws Exception {
        Path dir = FMLPaths.CONFIGDIR.get().resolve("tactical_wargame").resolve("web");
        Files.createDirectories(dir);
        for (String name : List.of("fleet.html", "fleet.css", "fleet.js")) {
            Path target = dir.resolve(name);
            try (InputStream in = FleetSelectWebScreen.class.getResourceAsStream(
                    "/assets/tactical_wargame/web/" + name)) {
                if (in == null) {
                    throw new IllegalStateException("jar 内缺少 web/" + name);
                }
                Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
            }
        }
        return dir.resolve("fleet.html").toUri().toString();
    }

    // ---------------------------------------------------------------- 渲染

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        guiGraphics.fill(0, 0, this.width, this.height, 0xFF101410);
        if (this.browser != null) {
            this.drawBrowserTexture(guiGraphics);
        } else {
            guiGraphics.drawString(this.font, this.status, MARGIN, MARGIN, 0xFFFFC24B, false);
        }
        super.render(guiGraphics, mouseX, mouseY, partialTick);
    }

    private void drawBrowserTexture(GuiGraphics guiGraphics) {
        int textureId = this.browser.getRenderer().getTextureID();
        if (textureId <= 0) {
            return;
        }
        int x = MARGIN;
        int y = MARGIN;
        int w = this.width - MARGIN * 2;
        int h = this.height - MARGIN * 2;
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, textureId);
        RenderSystem.enableBlend();
        Matrix4f matrix = guiGraphics.pose().last().pose();
        BufferBuilder buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        buffer.vertex(matrix, x, y + h, 0.0F).uv(0.0F, 1.0F).endVertex();
        buffer.vertex(matrix, x + w, y + h, 0.0F).uv(1.0F, 1.0F).endVertex();
        buffer.vertex(matrix, x + w, y, 0.0F).uv(1.0F, 0.0F).endVertex();
        buffer.vertex(matrix, x, y, 0.0F).uv(0.0F, 0.0F).endVertex();
        BufferUploader.drawWithShader(buffer.end());
        RenderSystem.disableBlend();
    }

    // ---------------------------------------------------------------- 输入转发

    private boolean inBrowser(double mx, double my) {
        return mx >= MARGIN && mx < this.width - MARGIN
                && my >= MARGIN && my < this.height - MARGIN;
    }

    // CEF 的鼠标坐标是「视口 DIP」，而我们把浏览器放大到物理像素、再用页面 zoom 缩回，
    // 因此实际命中位置 = GUI 坐标 × guiScale。
    private int localX(double mx) {
        return (int) Math.round((mx - MARGIN) * this.guiScale());
    }

    private int localY(double my) {
        return (int) Math.round((my - MARGIN) * this.guiScale());
    }

    private static int cefButton(int mcButton) {
        return switch (mcButton) {
            case 1 -> 2;
            case 2 -> 1;
            default -> mcButton;
        };
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (this.browser != null && inBrowser(mx, my)) {
            this.browserFocused = true;
            this.browser.setFocus(true);
            int px = localX(mx);
            int py = localY(my);
            this.browser.sendMouseMove(px, py);
            this.browser.sendMousePress(px, py, cefButton(button));
            return true;
        }
        this.browserFocused = false;
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (this.browser != null) {
            this.browser.sendMouseRelease(localX(mx), localY(my), cefButton(button));
        }
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public void mouseMoved(double mx, double my) {
        if (this.browser != null) {
            this.browser.sendMouseMove(localX(mx), localY(my));
        }
        super.mouseMoved(mx, my);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (this.browser != null) {
            this.browser.sendMouseMove(localX(mx), localY(my));
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        if (this.browser != null && inBrowser(mx, my)) {
            this.browser.sendMouseWheel(localX(mx), localY(my), delta, 0);
            return true;
        }
        return super.mouseScrolled(mx, my, delta);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            this.onClose();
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

    // ---------------------------------------------------------------- Java -> JS

    private void pushData() {
        if (this.browser == null) {
            return;
        }
        JsonObject root = new JsonObject();
        root.addProperty("maxCapacity", this.maxCapacity);
        root.addProperty("nation", CatalogClientState.nationName());
        root.addProperty("submitting", this.submitting);
        root.addProperty("selfReady", this.selfReady);
        root.addProperty("opponentReady", this.opponentReady);

        JsonArray ships = new JsonArray();
        for (S2C_SyncShipCatalogPacket.Entry entry : CatalogClientState.models()) {
            JsonObject ship = new JsonObject();
            ship.addProperty("modelId", entry.modelId());
            ship.addProperty("name", entry.displayName());
            ship.addProperty("classId", entry.classId());
            ship.addProperty("className", entry.classDisplayName());
            ship.addProperty("pointCost", entry.pointCost());
            JsonArray weapons = new JsonArray();
            for (String line : entry.weaponLines()) {
                weapons.add(line);
            }
            ship.add("weapons", weapons);
            ships.add(ship);
        }
        root.add("ships", ships);

        LOGGER.info("[MCEF] 下发配兵数据：ships={} capacity={}", ships.size(), this.maxCapacity);
        String js = "window.receiveData(" + root + ");";
        try {
            this.browser.executeJavaScript(js, "", 0);
        } catch (Throwable t) {
            LOGGER.error("[MCEF] 下发配兵数据失败", t);
        }
    }

    private void pushStatus(String text) {
        this.status = text;
        if (this.browser == null) {
            return;
        }
        JsonObject json = new JsonObject();
        json.addProperty("text", text);
        try {
            this.browser.executeJavaScript("window.onStatus(" + json + ");", "", 0);
        } catch (Throwable ignored) {
        }
    }

    // ---------------------------------------------------------------- JS -> Java

    @Override
    public boolean onQuery(CefBrowser browser, CefFrame frame, long queryId, String request,
                           boolean persistent, CefQueryCallback callback) {
        try {
            JsonObject json = JsonParser.parseString(request).getAsJsonObject();
            String action = json.has("action") ? json.get("action").getAsString() : "";
            LOGGER.info("[MCEF] 前端消息 action={}", action);
            switch (action) {
                case "READY" -> {
                    List<SelectedShip> selected = new ArrayList<>();
                    JsonArray array = json.has("selectedShips")
                            ? json.getAsJsonArray("selectedShips") : new JsonArray();
                    for (JsonElement element : array) {
                        JsonObject item = element.getAsJsonObject();
                        String modelId = item.get("modelId").getAsString();
                        int count = item.has("count") ? item.get("count").getAsInt() : 1;
                        double ammoLoad = item.has("ammoLoad") ? item.get("ammoLoad").getAsDouble() : 1.0D;
                        if (count > 0) {
                            selected.add(new SelectedShip(modelId, count, ammoLoad));
                        }
                    }
                    if (selected.isEmpty()) {
                        this.pushStatus("至少选择一艘舰船");
                        callback.failure(400, "empty");
                        return true;
                    }
                    this.submitting = true;
                    NetworkHandler.sendToServer(new C2S_FleetCompositionPacket(selected));
                    this.pushStatus("配兵已提交，等待服务端确认…");
                    callback.success("OK");
                }
                case "RETURN_TO_JAVA" -> {
                    // 只切回旧界面，全局开关保持原样：下次进配兵仍然默认 MCEF
                    if (this.map == null) {
                        this.onClose();
                    } else {
                        Minecraft.getInstance().setScreen(
                                new FleetSelectScreen(this.maxCapacity, this.map));
                    }
                    callback.success("OK");
                }
                case "REQUEST_DATA" -> {
                    String nation = json.has("nation") ? json.get("nation").getAsString() : "";
                    com.tacticalwargame.network.NetworkHandler.sendToServer(
                            new com.tacticalwargame.network.packet.C2S_RequestShipCatalogPacket(nation));
                    callback.success("OK");
                }
                default -> callback.failure(400, "unknown action");
            }
        } catch (Throwable t) {
            LOGGER.error("[MCEF] 处理前端消息失败: {}", request, t);
            if (callback != null) {
                callback.failure(500, "bad json");
            }
        }
        return true;
    }

    @Override
    public void onQueryCanceled(CefBrowser browser, CefFrame frame, long queryId) {
    }

    // CefNative
    @Override
    public void setNativeRef(String ident, long nativeRef) {
    }

    @Override
    public long getNativeRef(String ident) {
        return 0L;
    }

    // ---------------------------------------------------------------- FleetSelectView

    @Override
    public void onFleetCompositionAck(boolean accepted, String reason) {
        this.submitting = false;
        if (accepted) {
            NetworkHandler.sendToServer(new C2S_PlayerReadyPacket());
            this.pushStatus("配兵已确认，已登记就绪");
        } else {
            this.pushStatus(reason == null || reason.isEmpty() ? "配兵被拒绝" : reason);
        }
        this.pushData();
    }

    @Override
    public void onReadyState(boolean selfReady, boolean opponentReady) {
        this.selfReady = selfReady;
        this.opponentReady = opponentReady;
        this.pushData();
    }

    @Override
    public void onCatalogSynced() {
        this.pushData();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
