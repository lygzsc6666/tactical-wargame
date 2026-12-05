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
import com.tacticalwargame.client.MapSelectView;
import com.tacticalwargame.client.screen.VersusSelectScreen;
import com.tacticalwargame.map.MapConfig;
import com.tacticalwargame.network.NetworkHandler;
import com.tacticalwargame.network.packet.C2SEnterFleetSelectPacket;
import com.tacticalwargame.network.packet.C2SRequestMapsPacket;
import com.tacticalwargame.network.packet.C2SSelectMapPacket;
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

/** MCEF 版选图界面。 */
public class MapSelectWebScreen extends Screen implements CefMessageRouterHandler, MapSelectView {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int MARGIN = 8;

    private final String challengerName;
    private final String targetName;

    private final List<MapConfig> maps = new ArrayList<>();
    private String ownMapId = "";
    private String ownMapName = "";
    private String opponentMapId = "";
    private String opponentMapName = "";
    private boolean bothSelected;
    private boolean sameMapSelected;

    private MCEFBrowser browser;
    private CefMessageRouter router;
    private boolean browserFocused;
    private String status = "正在初始化 MCEF…";
    private int requestCooldown;
    private int pushTimer = 10;
    private int pushCount;

    public MapSelectWebScreen(String challengerName, String targetName) {
        super(Component.literal("选择战场（Web）"));
        this.challengerName = challengerName;
        this.targetName = targetName;
    }

    @Override
    protected void init() {
        super.init();
        NetworkHandler.sendToServer(new C2SRequestMapsPacket());
        this.requestCooldown = 20;
        this.ensureBrowser();
    }

    @Override
    public void tick() {
        if (this.browser != null && this.pushCount < 15) {
            if (--this.pushTimer <= 0) {
                this.pushTimer = 10;
                this.pushCount++;
                this.pushData();
            }
        }
        if (this.maps.isEmpty()) {
            if (--this.requestCooldown <= 0) {
                this.requestCooldown = 20;
                NetworkHandler.sendToServer(new C2SRequestMapsPacket());
            }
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
            LOGGER.error("[MCEF] 选图界面初始化失败", t);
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
        // 切到配兵界面时必须注销路由，否则旧页面会抢走新页面的 cefQuery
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
        if (this.browser != null) {
            this.browser.resize(this.pixelWidth(), this.pixelHeight());
        }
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
        for (String name : List.of("map.html", "map.css", "map.js")) {
            Path target = dir.resolve(name);
            try (InputStream in = MapSelectWebScreen.class.getResourceAsStream(
                    "/assets/tactical_wargame/web/" + name)) {
                if (in == null) {
                    throw new IllegalStateException("jar 内缺少 web/" + name);
                }
                Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
            }
        }
        return dir.resolve("map.html").toUri().toString();
    }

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

    private boolean inBrowser(double mx, double my) {
        return mx >= MARGIN && mx < this.width - MARGIN
                && my >= MARGIN && my < this.height - MARGIN;
    }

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

    private void pushData() {
        if (this.browser == null) {
            return;
        }
        JsonObject root = new JsonObject();
        JsonArray array = new JsonArray();
        for (MapConfig map : this.maps) {
            JsonObject item = new JsonObject();
            item.addProperty("id", map.getId());
            item.addProperty("name", map.getName());
            item.addProperty("sizeKm", Math.round(map.getWorldSize() / 1000.0D));
            item.addProperty("maxCapacity", map.getMaxCapacity());
            item.addProperty("isNight", map.isNightBattle());
            array.add(item);
        }
        root.add("maps", array);
        root.addProperty("selfSelected", this.ownMapId);
        root.addProperty("selfName", this.ownMapName);
        root.addProperty("opponentSelected", this.opponentMapId);
        root.addProperty("opponentName", this.opponentMapName);
        root.addProperty("bothSelected", this.bothSelected);
        root.addProperty("sameSelected", this.sameMapSelected);
        root.addProperty("challenger", this.challengerName);
        root.addProperty("target", this.targetName);

        try {
            this.browser.executeJavaScript("window.receiveMapData(" + root + ");", "", 0);
        } catch (Throwable t) {
            LOGGER.error("[MCEF] 下发地图数据失败", t);
        }
    }

    @Override
    public boolean onQuery(CefBrowser browser, CefFrame frame, long queryId, String request,
                           boolean persistent, CefQueryCallback callback) {
        try {
            JsonObject json = JsonParser.parseString(request).getAsJsonObject();
            String action = json.has("action") ? json.get("action").getAsString() : "";
            LOGGER.info("[MCEF] 前端消息 action={}", action);
            switch (action) {
                case "SELECT_MAP" -> {
                    String mapId = json.get("mapId").getAsString();
                    NetworkHandler.sendToServer(new C2SSelectMapPacket(mapId));
                    callback.success("OK");
                }
                case "ENTER_FLEET" -> {
                    NetworkHandler.sendToServer(new C2SEnterFleetSelectPacket());
                    callback.success("OK");
                }
                case "RETURN_TO_LOBBY" -> {
                    Minecraft.getInstance().setScreen(new VersusSelectScreen());
                    callback.success("OK");
                }
                case "REQUEST_DATA" -> {
                    this.pushData();
                    callback.success("OK");
                }
                default -> callback.failure(400, "unknown action");
            }
        } catch (Throwable t) {
            LOGGER.error("[MCEF] 处理选图消息失败: {}", request, t);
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
    public void onMapsSynced(List<MapConfig> synced) {
        this.maps.clear();
        if (synced != null) {
            this.maps.addAll(synced);
        }
        this.pushData();
    }

    @Override
    public void onSelectionSynced(String ownMapId, String ownMapName,
                                  String opponentMapId, String opponentMapName,
                                  boolean bothSelected, boolean sameMapSelected) {
        this.ownMapId = ownMapId == null ? "" : ownMapId;
        this.ownMapName = ownMapName == null ? "" : ownMapName;
        this.opponentMapId = opponentMapId == null ? "" : opponentMapId;
        this.opponentMapName = opponentMapName == null ? "" : opponentMapName;
        this.bothSelected = bothSelected;
        this.sameMapSelected = sameMapSelected;
        this.pushData();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
