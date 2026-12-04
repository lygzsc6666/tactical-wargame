package com.tacticalwargame.client.mcef;

import com.cinemamod.mcef.MCEF;
import com.cinemamod.mcef.MCEFBrowser;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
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

/**
 * MCEF 连通性测试界面（V3.0 第一步）。
 *
 * <p>只验证：浏览器加载本地 HTML、Java 执行 JS、JS 回传 JSON，以及鼠标键盘转发。
 * 不参与任何现有 Screen 的逻辑；默认构建不编译本类（需要 -Pmcef）。</p>
 *
 * <p>API 依据 MCEF 2.1.4-1.20.1 实际 jar 校验：
 * {@code MCEFBrowser.getRenderer().getTextureID()} 取原始 GL 纹理，
 * {@code executeJavaScript} 下发 JS，JS→Java 用 JCEF 的
 * {@link CefMessageRouter} + {@link CefMessageRouterHandler}。</p>
 */
public class McefTestScreen extends Screen implements CefMessageRouterHandler {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int MARGIN = 24;
    private static final int BOTTOM_BAR = 34;

    private MCEFBrowser browser;
    private CefMessageRouter router;
    private String status = "正在初始化 MCEF…";

    public McefTestScreen() {
        super(Component.literal("MCEF 测试"));
    }

    // ---------------------------------------------------------------- 生命周期

    @Override
    protected void init() {
        super.init();
        this.addRenderableWidget(Button.builder(Component.literal("关闭"), button -> this.onClose())
                .bounds(this.width / 2 - 40, this.height - BOTTOM_BAR + 6, 80, 20)
                .build());
        this.ensureBrowser();
    }

    @Override
    public void resize(Minecraft minecraft, int width, int height) {
        super.resize(minecraft, width, height);
        this.resizeBrowser();
    }

    @Override
    public void onClose() {
        if (this.router != null) {
            try {
                if (MCEF.isInitialized()) {
                    MCEF.getClient().getHandle().removeMessageRouter(this.router);
                }
                this.router.dispose();
            } catch (Throwable t) {
                LOGGER.warn("[MCEF] 移除消息路由失败", t);
            }
            this.router = null;
        }
        if (this.browser != null) {
            try {
                this.browser.close();
            } catch (Throwable t) {
                LOGGER.warn("[MCEF] 关闭浏览器失败", t);
            }
            this.browser = null;
        }
        super.onClose();
    }

    private void ensureBrowser() {
        if (this.browser != null) {
            this.resizeBrowser();
            return;
        }
        if (!MCEF.isInitialized()) {
            this.status = "MCEF 尚未初始化：请把 mcef-forge 放进 mods（1.20.1）";
            return;
        }
        try {
            String url = this.extractPage();
            // 必须先注册消息路由再创建浏览器：window.cefQuery 是在页面加载时注入的，
            // 浏览器创建后再 addMessageRouter 就晚了，页面里拿不到 cefQuery。
            this.installRouter();
            this.browser = MCEF.createBrowser(url, false);
            if (this.browser == null) {
                this.status = "MCEF.createBrowser 返回 null";
                return;
            }
            this.browser.setFocus(true);
            this.resizeBrowser();
            this.status = "已连接 · " + this.browserPixelWidth() + "×" + this.browserPixelHeight();
            LOGGER.info("[MCEF] 浏览器已创建，URL={}", url);
        } catch (Throwable t) {
            this.status = "MCEF 初始化失败：" + t.getClass().getSimpleName() + ": " + t.getMessage();
            LOGGER.error("[MCEF] 初始化失败", t);
        }
    }

    /** JS -> Java：注册 cefQuery 消息路由。 */
    private void installRouter() {
        CefMessageRouter.CefMessageRouterConfig config =
                new CefMessageRouter.CefMessageRouterConfig("cefQuery", "cefQueryCancel");
        this.router = CefMessageRouter.create(config, this);
        MCEF.getClient().getHandle().addMessageRouter(this.router);
    }

    private void resizeBrowser() {
        if (this.browser == null) {
            return;
        }
        try {
            // 关键：CEF 按「物理像素」渲染，否则 GUI 缩放会把小纹理放大 → 字又大又糊
            this.browser.resize(this.browserPixelWidth(), this.browserPixelHeight());
        } catch (Throwable t) {
            LOGGER.warn("[MCEF] resize 失败", t);
        }
    }

    private double guiScale() {
        return Math.max(1.0D, Minecraft.getInstance().getWindow().getGuiScale());
    }

    private int browserPixelWidth() {
        return Math.max(64, (int) Math.round((this.width - MARGIN * 2) * this.guiScale()));
    }

    private int browserPixelHeight() {
        return Math.max(64, (int) Math.round(
                (this.height - MARGIN * 2 - BOTTOM_BAR) * this.guiScale()));
    }

    /** 把 jar 内的 index.html 释放到 config/tactical_wargame/web/，用 file:// 加载。 */
    private String extractPage() throws Exception {
        Path dir = FMLPaths.CONFIGDIR.get().resolve("tactical_wargame").resolve("web");
        Files.createDirectories(dir);
        Path target = dir.resolve("mcef_test.html");
        try (InputStream in = McefTestScreen.class.getResourceAsStream(
                "/assets/tactical_wargame/web/index.html")) {
            if (in == null) {
                throw new IllegalStateException("jar 内缺少 assets/tactical_wargame/web/index.html");
            }
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        }
        return target.toUri().toString() + "?scale=" + this.guiScale();
    }

    // ---------------------------------------------------------------- 渲染

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        guiGraphics.fill(0, 0, this.width, this.height, 0xFF202428);

        if (this.browser != null) {
            try {
                this.drawBrowserTexture(guiGraphics);
            } catch (Throwable t) {
                guiGraphics.drawString(this.font, "浏览器渲染失败: " + t.getMessage(),
                        MARGIN, MARGIN, 0xFFFF5555, false);
            }
        } else {
            guiGraphics.drawString(this.font, this.status, MARGIN, MARGIN, 0xFFFFD770, false);
            guiGraphics.drawString(this.font, "按 ESC 退出", MARGIN, MARGIN + 16, 0xFFA0A0A0, false);
        }

        guiGraphics.drawCenteredString(this.font, this.status, this.width / 2,
                this.height - BOTTOM_BAR + 12, 0xFF9AA7B4);
        super.render(guiGraphics, mouseX, mouseY, partialTick);
    }

    /** 用原始 GL 纹理 id 直接画四边形（MCEF 的渲染器不返回 ResourceLocation）。 */
    private void drawBrowserTexture(GuiGraphics guiGraphics) {
        int textureId = this.browser.getRenderer().getTextureID();
        if (textureId <= 0) {
            return;
        }
        int x = MARGIN;
        int y = MARGIN;
        int w = this.width - MARGIN * 2;
        int h = this.height - MARGIN * 2 - BOTTOM_BAR;

        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, textureId);
        RenderSystem.enableBlend();
        Matrix4f matrix = guiGraphics.pose().last().pose();
        BufferBuilder buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        // CEF 的 OSR 缓冲是上下翻转的，这里把 v 反过来
        buffer.vertex(matrix, x, y + h, 0.0F).uv(0.0F, 1.0F).endVertex();
        buffer.vertex(matrix, x + w, y + h, 0.0F).uv(1.0F, 1.0F).endVertex();
        buffer.vertex(matrix, x + w, y, 0.0F).uv(1.0F, 0.0F).endVertex();
        buffer.vertex(matrix, x, y, 0.0F).uv(0.0F, 0.0F).endVertex();
        BufferUploader.drawWithShader(buffer.end());
        RenderSystem.disableBlend();
    }

    // ---------------------------------------------------------------- 输入转发
    //
    // 渲染区域：(MARGIN, MARGIN)，宽 = width - 2*MARGIN，高 = height - 2*MARGIN - BOTTOM_BAR，
    // 与 browser.resize(w, h) 完全一致 —— 所以是 1:1 像素映射，没有额外缩放；
    // 但 CEF 要的是「浏览器内局部坐标」，因此必须减去 MARGIN。

    private static final int CEF_BUTTON_LEFT = 0;
    private static final int CEF_BUTTON_MIDDLE = 1;
    private static final int CEF_BUTTON_RIGHT = 2;

    private boolean browserFocused;

    private boolean inBrowser(double mouseX, double mouseY) {
        return mouseX >= MARGIN && mouseX < this.width - MARGIN
                && mouseY >= MARGIN && mouseY < this.height - MARGIN - BOTTOM_BAR;
    }

    private int localX(double mouseX) {
        // CEF 的鼠标事件用 CSS 像素；页面里用 zoom 把 CSS 空间缩回 GUI 尺寸
        return (int) Math.round(mouseX - MARGIN);
    }

    private int localY(double mouseY) {
        return (int) Math.round(mouseY - MARGIN);
    }

    /** MC 鼠标键：0 左 / 1 右 / 2 中；CEF：0 左 / 1 中 / 2 右。 */
    private static int cefButton(int mcButton) {
        return switch (mcButton) {
            case 0 -> CEF_BUTTON_LEFT;
            case 1 -> CEF_BUTTON_RIGHT;
            case 2 -> CEF_BUTTON_MIDDLE;
            default -> mcButton;
        };
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (this.browser != null && inBrowser(mouseX, mouseY)) {
            this.browserFocused = true;
            this.browser.setFocus(true);
            this.browser.sendMousePress(localX(mouseX), localY(mouseY), cefButton(button));
            return true;
        }
        // 点到网页外面：交还焦点给 MC 的按钮
        this.browserFocused = false;
        if (this.browser != null) {
            this.browser.setFocus(false);
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (this.browser != null) {
            this.browser.sendMouseRelease(localX(mouseX), localY(mouseY), cefButton(button));
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        if (this.browser != null && (this.browserFocused || inBrowser(mouseX, mouseY))) {
            this.browser.sendMouseMove(localX(mouseX), localY(mouseY));
        }
        super.mouseMoved(mouseX, mouseY);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button,
                                double dragX, double dragY) {
        if (this.browser != null && (this.browserFocused || inBrowser(mouseX, mouseY))) {
            this.browser.sendMouseMove(localX(mouseX), localY(mouseY));
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (this.browser != null && inBrowser(mouseX, mouseY)) {
            this.browser.sendMouseWheel(localX(mouseX), localY(mouseY), delta, 0);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            this.onClose();
            return true;
        }
        // J 保留为 Java -> JS 的自检键（即使网页未获得焦点也能用）
        if (keyCode == GLFW.GLFW_KEY_J) {
            this.sendTestPing();
            return true;
        }
        if (this.browser != null) {
            this.browserFocused = true;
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

    // ---------------------------------------------------------------- 双向通信

    /** Java -> JS：执行 window.onJavaMessage(<json>)。 */
    public void sendTestPing() {
        if (this.browser == null) {
            this.toast("MCEF 尚未就绪，无法发送");
            return;
        }
        String json = "{\"type\":\"TEST_PING\",\"message\":\"来自 Java 的消息\"}";
        String js = "window.onJavaMessage(" + jsString(json) + ");";
        try {
            this.browser.executeJavaScript(js, "", 0);
            this.toast("已向网页发送 TEST_PING");
        } catch (Throwable t) {
            LOGGER.error("[MCEF] 执行 JS 失败", t);
            this.toast("执行 JS 失败：" + t.getMessage());
        }
    }

    /** JS -> Java：cefQuery 回调。 */
    @Override
    public boolean onQuery(CefBrowser browser, CefFrame frame, long queryId, String request,
                           boolean persistent, CefQueryCallback callback) {
        try {
            JsonObject json = JsonParser.parseString(request).getAsJsonObject();
            String action = json.has("action") ? json.get("action").getAsString() : "(无 action)";
            String payload = json.has("payload") ? json.get("payload").getAsString() : "";
            String text = "[MCEF] 收到前端发来的数据: " + payload;
            LOGGER.info("[MCEF] action={} payload={}", action, payload);
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.player != null) {
                minecraft.player.displayClientMessage(Component.literal(text), false);
            }
            if (callback != null) {
                callback.success("OK");
            }
        } catch (Throwable t) {
            LOGGER.error("[MCEF] 解析前端数据失败: {}", request, t);
            if (callback != null) {
                callback.failure(400, "bad json");
            }
        }
        return true;
    }

    @Override
    public void onQueryCanceled(CefBrowser browser, CefFrame frame, long queryId) {
        // 测试界面不维持长连接查询
    }

    // CefMessageRouterHandler 继承 CefNative，这两个方法是 JCEF 的原生引用桥，Java 侧不用
    @Override
    public void setNativeRef(String ident, long nativeRef) {
    }

    @Override
    public long getNativeRef(String ident) {
        return 0L;
    }

    private void toast(String message) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null) {
            minecraft.player.displayClientMessage(Component.literal("[MCEF] " + message), true);
        }
    }

    /** 把 JSON 字符串转成 JS 单引号字符串字面量。 */
    private static String jsString(String raw) {
        StringBuilder out = new StringBuilder("'");
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            switch (c) {
                case '\\' -> out.append("\\\\");
                case '\'' -> out.append("\\'");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\u2028' -> out.append("\\u2028");
                case '\u2029' -> out.append("\\u2029");
                default -> out.append(c);
            }
        }
        return out.append('\'').toString();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
