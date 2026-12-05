package com.tacticalwargame.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.tacticalwargame.client.ClientBattleState;
import com.tacticalwargame.client.ClientShell;
import com.tacticalwargame.client.ClientShip;
import com.tacticalwargame.map.IslandData;
import com.tacticalwargame.map.MapConfig;
import com.tacticalwargame.network.NetworkHandler;
import com.tacticalwargame.network.packet.C2SSteerFleetPacket;
import com.tacticalwargame.network.packet.C2S_FireWeaponPacket;
import com.tacticalwargame.network.packet.C2S_LeaveBattlePacket;
import com.tacticalwargame.network.packet.C2S_FormationPacket;
import com.tacticalwargame.combat.FireStrategy;
import com.tacticalwargame.combat.FireWeaponMode;
import com.tacticalwargame.combat.FireWeaponType;
import com.tacticalwargame.ship.FormationType;
import com.tacticalwargame.ship.FormationUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 战术海图：摄像机 / 岛屿 / 军标 / 框选 / 操舵 / 结阵 / 选目标开火。
 *
 * <p>航向约定：0° = 正北 = -Y，90° = 正东 = +X。所有三角函数都先 {@code Math.toRadians}。</p>
 */
public class TacticalMapScreen extends Screen implements com.tacticalwargame.client.TacticalMapView {

    private static final double MIN_ZOOM = 0.005D;
    private static final double MAX_ZOOM = 1.0D;
    private static final int OCEAN_DAY = 0xFF1E6FA8;
    private static final int OCEAN_NIGHT = 0xFF0A1A33;
    /** 低于这个缩放就退化为 3×3 色块。 */
    private static final double LOD_ZOOM = 0.01D;

    /** 小地图：固定 200×200，距左/下各 20，窗口太小时等比缩小。 */
    private int minimapSize = 200;
    private int minimapX1;
    private int minimapY1;
    private int minimapX2;
    private int minimapY2;
    private static final int MENU_NONE = 0;
    private static final int MENU_FORMATION = 1;
    private static final int MENU_FORMATION_PREVIEW = 2;
    private static final int MENU_FIRE_CHOOSE = 3;
    private static final int MENU_AUTO = 4;
    private static final int MENU_MANUAL = 5;

    private final int side;
    private double camX;
    private double camY;
    private double zoom = 0.02D;

    private boolean selecting;
    private double selectStartX;
    private double selectStartY;
    private double selectEndX;
    private double selectEndY;
    private final List<Integer> selectedShipIds = new ArrayList<>();

    private boolean steering;
    private boolean panning;
    private double panLastX;
    private double panLastY;
    /** AUTO 模式下勾选的敌方目标。 */
    private final Set<Integer> autoTargets = new HashSet<>();
    /** modelId → 贴图（null 表示缺图，走几何兜底）。 */
    private final Map<String, ResourceLocation> shipTextures = new HashMap<>();
    /** AUTO 目标分配策略，默认优先近战。 */
    private FireStrategy autoStrategy = FireStrategy.NEAREST;
    /** 旗舰：阵型锚点与整体航向都取它。 */
    private int flagshipId = -1;
    /** ESC 退出确认弹窗。 */
    private boolean exitConfirmOpen;
    private double steerStartX;
    private double steerStartY;
    private double steerEndX;
    private double steerEndY;

    private int menu = MENU_NONE;
    private FormationType previewType;
    private final List<double[]> previewTargets = new ArrayList<>();
    private String notice = "";
    private long noticeUntil;

    private final List<String> tacticalLog = new ArrayList<>();
    private final Set<Integer> groundedShips = new HashSet<>();
    private final List<double[]> splashes = new ArrayList<>();

    /** 伤害飘字：文字 / 世界坐标 / 剩余 tick。 */
    private final List<FloatingText> floatingTexts = new ArrayList<>();

    private static final class FloatingText {
        private final String text;
        private final double worldX;
        private final double worldY;
        private int life;
        private final int maxLife;

        private FloatingText(String text, double worldX, double worldY, int life) {
            this.text = text;
            this.worldX = worldX;
            this.worldY = worldY;
            this.life = life;
            this.maxLife = life;
        }
    }

    public TacticalMapScreen(int side) {
        super(Component.literal("战术海图"));
        this.side = side;
    }

    @Override
    protected void init() {
        this.updateLayout();
        MapConfig map = ClientBattleState.map();
        double size = map == null ? 50000.0D : map.getWorldSize();
        this.zoom = Mth.clamp(Math.min((this.width - 60.0D) / size, (this.height - 140.0D) / size),
                MIN_ZOOM, MAX_ZOOM);
        this.camX = 0.0D;
        this.camY = 0.0D;
    }

    @Override
    public void resize(Minecraft minecraft, int width, int height) {
        super.resize(minecraft, width, height);
        // 只重算布局；camX/camY 是世界坐标，保持不动，玩家看到的是“取景框变了”
        this.updateLayout();
    }

    /** 所有 UI 坐标都从这里来，禁止在绘制时写死像素。 */
    private void updateLayout() {
        this.minimapSize = Math.max(90, Math.min(200, this.height - 260));
        this.minimapX1 = 20;
        this.minimapY1 = this.height - this.minimapSize - 20;
        this.minimapX2 = this.minimapX1 + this.minimapSize;
        this.minimapY2 = this.minimapY1 + this.minimapSize;
    }

    // ---------------------------------------------------------------- 摄像机

    private double worldToScreenX(double worldX) {
        return (worldX - this.camX) * this.zoom + this.width / 2.0D;
    }

    private double worldToScreenY(double worldY) {
        return (worldY - this.camY) * this.zoom + this.height / 2.0D;
    }

    private double screenToWorldX(double screenX) {
        return (screenX - this.width / 2.0D) / this.zoom + this.camX;
    }

    private double screenToWorldY(double screenY) {
        return (screenY - this.height / 2.0D) / this.zoom + this.camY;
    }

    @Override
    public void tick() {
        for (int i = this.floatingTexts.size() - 1; i >= 0; i--) {
            FloatingText text = this.floatingTexts.get(i);
            text.life--;
            if (text.life <= 0) {
                this.floatingTexts.remove(i);
            }
        }
        if (this.exitConfirmOpen) {
            return;
        }
        double panPixels = 3.0D;
        double dx = 0.0D;
        double dy = 0.0D;
        if (InputConstants.isKeyDown(Minecraft.getInstance().getWindow().getWindow(), GLFW.GLFW_KEY_W)) {
            dy -= panPixels;
        }
        if (InputConstants.isKeyDown(Minecraft.getInstance().getWindow().getWindow(), GLFW.GLFW_KEY_S)) {
            dy += panPixels;
        }
        if (InputConstants.isKeyDown(Minecraft.getInstance().getWindow().getWindow(), GLFW.GLFW_KEY_A)) {
            dx -= panPixels;
        }
        if (InputConstants.isKeyDown(Minecraft.getInstance().getWindow().getWindow(), GLFW.GLFW_KEY_D)) {
            dx += panPixels;
        }
        if (dx != 0.0D || dy != 0.0D) {
            this.camX += dx / this.zoom;
            this.camY += dy / this.zoom;
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (this.exitConfirmOpen) {
            return true;
        }
        double before = this.screenToWorldX(mouseX);
        double beforeY = this.screenToWorldY(mouseY);
        this.zoom = Mth.clamp(this.zoom * Math.pow(1.18D, delta), MIN_ZOOM, MAX_ZOOM);
        double after = this.screenToWorldX(mouseX);
        double afterY = this.screenToWorldY(mouseY);
        this.camX += before - after;
        this.camY += beforeY - afterY;
        return true;
    }

    // ---------------------------------------------------------------- 日志与提示

    @Override
    public void onFireResult(java.util.List<String> failures) {
        for (String failure : failures) {
            this.appendServerLog("[开火] " + failure);
        }
    }

    public void onBattleLog(String line) {
        this.appendServerLog(line);
    }

    public void appendServerLog(String line) {
        this.tacticalLog.add(line);
        while (this.tacticalLog.size() > 20) {
            this.tacticalLog.remove(0);
        }
    }

    public void onFireResult(List<Integer> fired, List<String> failures) {
        if (!fired.isEmpty()) {
            this.appendServerLog("[开火] 已开火舰船：" + fired.size() + " 艘。");
        }
        for (String failure : failures) {
            this.appendServerLog("[开火] " + failure);
        }
    }

    @Override
    public void onShellFired(double startX, double startY, double targetX, double targetY,
                             int flightTicks) {
        // 旧界面直接从 ClientBattleState 读取在飞炮弹，无需额外处理
    }

    @Override
    public void onShellImpact(double x, double y, boolean hit, double damage) {
        // 旧界面走带 sunk / targetId 的完整重载
    }

    @Override
    public void onShellImpactPacket(com.tacticalwargame.network.packet.S2C_ShellImpactPacket msg) {
        this.onShellImpact(msg.x(), msg.y(), msg.hit(), msg.sunk(), msg.damage(), msg.targetId());
    }
    public void onShellImpact(double x, double y, boolean hit, boolean sunk,
                              double damage, int targetId) {
        this.splashes.add(new double[]{x, y, System.currentTimeMillis() + 700.0D, hit ? 1.0D : 0.0D});
        if (hit && damage > 0.0D) {
            this.floatingTexts.add(new FloatingText("-" + Math.round(damage), x, y, 20));
        }
        if (sunk) {
            this.appendServerLog("[战果] 敌舰被击沉。");
            com.tacticalwargame.client.ClientBattleState.markWreck(targetId);
            // 大号爆炸 + 黑烟残留
            this.splashes.add(new double[]{x, y, System.currentTimeMillis() + 1400.0D, 2.0D});
            this.splashes.add(new double[]{x + 40, y + 30, System.currentTimeMillis() + 2200.0D, 3.0D});
        }
    }

    // ---------------------------------------------------------------- 输入

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (this.exitConfirmOpen) {
            if (inside(mouseX, mouseY, this.stayButtonBounds())) {
                this.exitConfirmOpen = false;
            } else if (inside(mouseX, mouseY, this.quitButtonBounds())) {
                this.confirmExit();
            }
            return true;
        }
        if (this.handleMenuClick(mouseX, mouseY, button)) {
            return true;
        }
        if (button == 1) {
            if (this.menu != MENU_NONE) {
                this.menu = MENU_NONE;
                this.previewTargets.clear();
                this.autoTargets.clear();
                return true;
            }
            ClientShip under = this.shipAt(mouseX, mouseY);
            boolean onSelectedOwnShip = under != null && under.isMine()
                    && this.selectedShipIds.contains(under.getId());

            if (onSelectedOwnShip) {
                // 只有从“已框选的己方舰船”上起手，才是画航向箭头
                this.steering = true;
                this.steerStartX = mouseX;
                this.steerStartY = mouseY;
                this.steerEndX = mouseX;
                this.steerEndY = mouseY;
            } else {
                // 空白海面：拖拽平移视角
                this.panning = true;
                this.panLastX = mouseX;
                this.panLastY = mouseY;
            }
            return true;
        }
        if (button != 0) {
            return super.mouseClicked(mouseX, mouseY, button);
        }

        // Shift + 左键：把框选中的某艘指定为旗舰
        if (this.menu == MENU_NONE && Screen.hasShiftDown()) {
            ClientShip hovered = this.shipAt(mouseX, mouseY);
            if (hovered != null && hovered.isMine() && this.selectedShipIds.contains(hovered.getId())) {
                this.flagshipId = hovered.getId();
                this.showNotice("旗舰：" + hovered.getDisplayName());
                return true;
            }
        }

        // 底部菜单按钮
        if (this.menu == MENU_NONE && inside(mouseX, mouseY, this.menuButtonBounds(0))) {
            if (this.selectedShipIds.isEmpty()) {
                this.showNotice("先框选己方舰船");
            } else {
                this.ensureFlagship(mouseX, mouseY);
                this.menu = MENU_FORMATION;
            }
            return true;
        }
        if (this.menu == MENU_NONE && inside(mouseX, mouseY, this.menuButtonBounds(1))) {
            if (this.selectedShipIds.isEmpty()) {
                this.showNotice("先框选己方舰船");
            } else {
                this.menu = MENU_FIRE_CHOOSE;
                this.autoTargets.clear();
            }
            return true;
        }

        this.selecting = true;
        this.selectStartX = mouseX;
        this.selectStartY = mouseY;
        this.selectEndX = mouseX;
        this.selectEndY = mouseY;
        return true;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (this.exitConfirmOpen) {
            return true;
        }
        if (this.panning) {
            this.camX -= dragX / this.zoom;
            this.camY -= dragY / this.zoom;
            return true;
        }
        if (this.steering) {
            this.steerEndX = mouseX;
            this.steerEndY = mouseY;
            return true;
        }
        if (this.selecting) {
            this.selectEndX = mouseX;
            this.selectEndY = mouseY;
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (this.exitConfirmOpen) {
            return true;
        }
        if (button == 1 && this.panning) {
            this.panning = false;
            return true;
        }
        if (button == 1 && this.steering) {
            this.steering = false;
            double dx = this.steerEndX - this.steerStartX;
            double dy = this.steerEndY - this.steerStartY;
            double pixels = Math.hypot(dx, dy);
            if (pixels < 12.0D || this.selectedShipIds.isEmpty()) {
                return true;
            }
            // 屏幕 -Y 是北；航向 0 = 北
            double heading = Math.toDegrees(Math.atan2(dx, -dy));
            double nominalMax = 180.0D;
            double speed = Math.min(nominalMax, pixels / 150.0D * nominalMax);
            NetworkHandler.sendToServer(new C2SSteerFleetPacket(
                    new ArrayList<>(this.selectedShipIds), heading, speed));
            this.appendServerLog("[航行] 编队转向 " + Math.round(heading) + "°，航速 "
                    + Math.round(speed) + "。");
            return true;
        }
        if (button == 0 && this.selecting) {
            this.selecting = false;
            double dx = this.selectEndX - this.selectStartX;
            double dy = this.selectEndY - this.selectStartY;
            if (Math.abs(dx) < 8.0D && Math.abs(dy) < 8.0D) {
                // 单击：若在己方船上则只选这一艘
                ClientShip hit = this.shipAt(mouseX, mouseY);
                if (hit != null && hit.isMine()) {
                    this.selectedShipIds.clear();
                    this.selectedShipIds.add(hit.getId());
                }
            } else {
                this.selectedShipIds.clear();
                this.flagshipId = -1;
                double minX = Math.min(this.selectStartX, this.selectEndX);
                double maxX = Math.max(this.selectStartX, this.selectEndX);
                double minY = Math.min(this.selectStartY, this.selectEndY);
                double maxY = Math.max(this.selectStartY, this.selectEndY);
                long now = System.currentTimeMillis();
                for (ClientShip ship : ClientBattleState.ownShips()) {
                    double sx = this.worldToScreenX(ship.renderX(now));
                    double sy = this.worldToScreenY(ship.renderY(now));
                    if (sx >= minX && sx <= maxX && sy >= minY && sy <= maxY) {
                        this.selectedShipIds.add(ship.getId());
                    }
                }
            }
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // 1.20.1 的 ESC 是 256，用常量与数字双保险
        if (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == 256) {
            if (this.exitConfirmOpen) {
                this.exitConfirmOpen = false;
                return true;
            }
            // 不再直接关界面，先弹确认框
            this.exitConfirmOpen = true;
            this.menu = MENU_NONE;
            this.previewTargets.clear();
            this.autoTargets.clear();
            return true;
        }
        if (this.exitConfirmOpen) {
            return true;   // 弹窗期间屏蔽其它快捷键
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    // ---------------------------------------------------------------- 菜单命中

    /** 没有旗舰时，选距离鼠标最近的己方舰船。 */
    private void ensureFlagship(double mouseX, double mouseY) {
        if (this.selectedShipIds.contains(this.flagshipId)) {
            return;
        }
        long now = System.currentTimeMillis();
        ClientShip best = null;
        double bestDist = Double.MAX_VALUE;
        for (ClientShip ship : this.selectedShips()) {
            double sx = this.worldToScreenX(ship.renderX(now));
            double sy = this.worldToScreenY(ship.renderY(now));
            double d = Math.hypot(sx - mouseX, sy - mouseY);
            if (d < bestDist) {
                bestDist = d;
                best = ship;
            }
        }
        this.flagshipId = best == null ? -1 : best.getId();
    }

    private ClientShip flagship() {
        if (this.flagshipId < 0) {
            return null;
        }
        for (ClientShip ship : this.selectedShips()) {
            if (ship.getId() == this.flagshipId) {
                return ship;
            }
        }
        return null;
    }

    private boolean handleMenuClick(double mouseX, double mouseY, int button) {
        if (this.menu == MENU_NONE) {
            return false;
        }
        if (this.menu == MENU_FORMATION) {
            for (int i = 0; i < FormationType.values().length; i++) {
                int[] r = this.formationTileBounds(i);
                if (inside(mouseX, mouseY, r)) {
                    FormationType type = FormationType.values()[i];
                    if (!type.allows(this.selectedShipIds.size())) {
                        this.showNotice(type.getDisplayName() + " 至少需要 " + type.getMinShips() + " 艘舰船");
                        return true;
                    }
                    this.previewType = type;
                    this.previewTargets.clear();
                    this.computePreview(type);
                    this.menu = MENU_FORMATION_PREVIEW;
                    return true;
                }
            }
            return true;
        }
        if (this.menu == MENU_FORMATION_PREVIEW) {
            int[] confirm = this.confirmButtonBounds();
            if (inside(mouseX, mouseY, confirm)) {
                this.sendFormation();
                return true;
            }
            int[] cancel = this.cancelButtonBounds();
            if (inside(mouseX, mouseY, cancel)) {
                this.menu = MENU_FORMATION;
                this.previewTargets.clear();
                return true;
            }
            return true;
        }
        if (this.menu == MENU_FIRE_CHOOSE) {
            if (inside(mouseX, mouseY, this.autoButtonBounds())) {
                this.menu = MENU_AUTO;
                this.autoTargets.clear();
                return true;
            }
            if (inside(mouseX, mouseY, this.manualButtonBounds())) {
                this.menu = MENU_MANUAL;
                return true;
            }
            return true;
        }
        if (this.menu == MENU_AUTO) {
            for (int i = 0; i < FireStrategy.values().length; i++) {
                if (inside(mouseX, mouseY, this.strategyButtonBounds(i))) {
                    this.autoStrategy = FireStrategy.values()[i];
                    return true;
                }
            }
            if (inside(mouseX, mouseY, this.autoConfirmBounds())) {
                this.sendAutoFire();
                return true;
            }
            ClientShip target = this.shipAt(mouseX, mouseY);
            if (target != null && !target.isMine()) {
                if (!this.autoTargets.remove(target.getId())) {
                    this.autoTargets.add(target.getId());
                }
            }
            return true;
        }
        if (this.menu == MENU_MANUAL) {
            double wx = this.screenToWorldX(mouseX);
            double wy = this.screenToWorldY(mouseY);
            this.sendManualFire(wx, wy);
            return true;
        }
        return false;
    }

    private int[] autoButtonBounds() {
        return new int[]{this.width / 2 - 110, this.height - 54, 100, 20};
    }

    private int[] manualButtonBounds() {
        return new int[]{this.width / 2 + 10, this.height - 54, 100, 20};
    }

    private int[] autoConfirmBounds() {
        return new int[]{this.width / 2 - 60, this.height - 86, 120, 20};
    }

    /** AUTO 策略按钮：三个并排。 */
    private int[] strategyButtonBounds(int index) {
        int w = 92;
        int gap = 6;
        int total = FireStrategy.values().length * w + (FireStrategy.values().length - 1) * gap;
        int startX = (this.width - total) / 2;
        return new int[]{startX + index * (w + gap), this.height - 54, w, 20};
    }

    private static boolean inside(double x, double y, int[] r) {
        return x >= r[0] && x <= r[0] + r[2] && y >= r[1] && y <= r[1] + r[3];
    }

    private int[] formationTileBounds(int index) {
        int gap = 8;
        int count = FormationType.values().length;
        int tileW = Math.max(56, Math.min(84, (this.width - 60 - (count - 1) * gap) / count));
        int tileH = 62;
        int total = count * tileW + (count - 1) * gap;
        int startX = (this.width - total) / 2;
        int y = this.height - 172;
        return new int[]{startX + index * (tileW + gap), y, tileW, tileH};
    }

    private int[] confirmButtonBounds() {
        return new int[]{this.width / 2 - 70, this.height - 54, 64, 20};
    }

    private int[] cancelButtonBounds() {
        return new int[]{this.width / 2 + 6, this.height - 54, 64, 20};
    }

    private int[] menuButtonBounds(int index) {
        int gap = 8;
        int total = 2 * 64 + gap;
        int startX = (this.width - total) / 2;
        return new int[]{startX + index * (64 + gap), this.height - 40, 64, 20};
    }

    private void showNotice(String text) {
        this.notice = text;
        this.noticeUntil = System.currentTimeMillis() + 2500L;
    }

    // ---------------------------------------------------------------- 指令

    private void computePreview(FormationType type) {
        ClientShip flag = this.flagship();
        if (flag == null) {
            return;
        }
        long now = System.currentTimeMillis();
        double heading = flag.renderHeading(now);
        List<com.tacticalwargame.core.math.SimplePoint> targets = FormationUtil.compute(
                type, this.selectedShipIds.size(), flag.renderX(now), flag.renderY(now),
                heading, FormationUtil.DEFAULT_SPACING);
        for (com.tacticalwargame.core.math.SimplePoint target : targets) {
            this.previewTargets.add(new double[]{target.x(), target.y()});
        }
    }

    private void sendFormation() {
        if (this.previewType == null || this.selectedShipIds.isEmpty()) {
            return;
        }
        ClientShip flag = this.flagship();
        if (flag == null) {
            this.showNotice("请先指定旗舰（Shift + 左键点击舰船）");
            return;
        }
        long now = System.currentTimeMillis();
        NetworkHandler.sendToServer(new C2S_FormationPacket(
                new ArrayList<>(this.selectedShipIds), this.previewType.getId(), this.flagshipId,
                flag.renderX(now), flag.renderY(now), flag.renderHeading(now)));
        // 日志由服务端单发回来（只发给本方），客户端不再本地重复打印
        this.menu = MENU_NONE;
        this.previewTargets.clear();
    }

    /** AUTO：把勾选的敌舰列表交给服务端，由服务端分配目标 + 算提前量。 */    /** AUTO：把勾选的敌舰列表交给服务端，由服务端分配目标 + 算提前量。 */
    private void sendAutoFire() {
        if (this.selectedShipIds.isEmpty()) {
            this.showNotice("先框选己方舰船");
            return;
        }
        if (this.autoTargets.isEmpty()) {
            this.showNotice("请先点选敌方目标（可多选）");
            return;
        }
        NetworkHandler.sendToServer(new C2S_FireWeaponPacket(
                new ArrayList<>(this.selectedShipIds), new ArrayList<>(this.autoTargets),
                FireWeaponMode.AUTO, this.autoStrategy, FireWeaponType.MAIN_GUN, 0.0D, 0.0D));
        this.appendServerLog("[开火] 自动射击：对 " + this.autoTargets.size() + " 个目标请求火力。");
        this.menu = MENU_NONE;
        this.autoTargets.clear();
    }

    /** MANUAL：客户端自己算提前量，直接把落点坐标发过去。 */
    private void sendManualFire(double aimX, double aimY) {
        if (this.selectedShipIds.isEmpty()) {
            this.showNotice("先框选己方舰船");
            return;
        }
        NetworkHandler.sendToServer(new C2S_FireWeaponPacket(
                new ArrayList<>(this.selectedShipIds), new ArrayList<>(),
                FireWeaponMode.MANUAL, this.autoStrategy, FireWeaponType.MAIN_GUN, aimX, aimY));
        this.appendServerLog(String.format("[开火] 手动射击：落点 (%.0f, %.0f)。", aimX, aimY));
        this.menu = MENU_NONE;
    }

    private List<ClientShip> selectedShips() {
        List<ClientShip> out = new ArrayList<>();
        for (ClientShip ship : ClientBattleState.ownShips()) {
            if (this.selectedShipIds.contains(ship.getId())) {
                out.add(ship);
            }
        }
        return out;
    }

    private ClientShip shipAt(double mouseX, double mouseY) {
        long now = System.currentTimeMillis();
        ClientShip best = null;
        double bestDist = 18.0D;
        for (ClientShip ship : ClientBattleState.ships()) {
            double sx = this.worldToScreenX(ship.renderX(now));
            double sy = this.worldToScreenY(ship.renderY(now));
            double d = Math.hypot(sx - mouseX, sy - mouseY);
            if (d < bestDist) {
                bestDist = d;
                best = ship;
            }
        }
        return best;
    }

    /** 该敌舰是否在任一被选舰船的主炮射程内（客户端只做提示，最终由服务端裁决）。 */
    private boolean inRange(ClientShip target) {
        for (ClientShip ship : this.selectedShips()) {
            double range = this.estimatedMainGunRange(ship);
            if (Math.hypot(target.getX() - ship.getX(), target.getY() - ship.getY()) <= range) {
                return true;
            }
        }
        return false;
    }

    private boolean isAutoTarget(ClientShip ship) {
        return this.autoTargets.contains(ship.getId());
    }

    /** 客户端没有属性表，用点成本粗估主炮射程（仅用于高亮提示）。 */
    private double estimatedMainGunRange(ClientShip ship) {
        int cost = ship.getPointCost();
        return 8000.0D + cost * 800.0D;
    }

    // ---------------------------------------------------------------- 渲染

    @Override
    public void renderBackground(GuiGraphics guiGraphics) {
        guiGraphics.fill(0, 0, this.width, this.height, 0xFF070C12);
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);

        MapConfig map = ClientBattleState.map();
        if (map == null) {
            guiGraphics.drawCenteredString(this.font, Component.literal("战斗数据缺失"),
                    this.width / 2, this.height / 2, 0xFF8080);
            return;
        }

        this.drawOcean(guiGraphics, map);
        this.drawGrid(guiGraphics, map);
        if (map.isNightBattle()) {
            this.drawMoonGlow(guiGraphics);
        }
        this.drawWorldBorder(guiGraphics, map);
        this.drawIslands(guiGraphics, map);
        this.drawFormationLines(guiGraphics);
        this.drawSplashes(guiGraphics);
        this.drawShips(guiGraphics, mouseX, mouseY);
        this.drawShells(guiGraphics, partialTick);
        this.drawFloatingTexts(guiGraphics);
        this.drawSelectionBox(guiGraphics);
        this.drawSteerArrow(guiGraphics);
        this.drawPreview(guiGraphics);
        this.drawMinimap(guiGraphics, map, mouseX, mouseY);
        this.drawHud(guiGraphics, map, mouseX, mouseY);
        this.drawMenus(guiGraphics, mouseX, mouseY);
        this.drawTacticalLog(guiGraphics);
        if (this.exitConfirmOpen) {
            this.drawExitConfirm(guiGraphics, mouseX, mouseY);
        }
    }

    // ---------------------------------------------------------------- 退出确认

    private int[] stayButtonBounds() {
        return new int[]{this.width / 2 - 150, this.height / 2 + 38, 130, 22};
    }

    private int[] quitButtonBounds() {
        return new int[]{this.width / 2 + 20, this.height / 2 + 38, 130, 22};
    }

    private void confirmExit() {
        this.exitConfirmOpen = false;
        NetworkHandler.sendToServer(new C2S_LeaveBattlePacket());
        Minecraft.getInstance().setScreen(null);
    }

    private void drawExitConfirm(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        guiGraphics.fill(0, 0, this.width, this.height, 0xAA000000);

        int panelW = 340;
        int panelH = 150;
        int x1 = (this.width - panelW) / 2;
        int y1 = (this.height - panelH) / 2;
        int x2 = x1 + panelW;
        int y2 = y1 + panelH;

        guiGraphics.fill(x1, y1, x2, y2, 0xFF2A2A2A);
        guiGraphics.fill(x1, y1, x2, y1 + 2, 0xFFB05050);
        guiGraphics.fill(x1, y2 - 2, x2, y2, 0xFF3D3D3D);
        guiGraphics.fill(x1, y1, x1 + 2, y2, 0xFF3D3D3D);
        guiGraphics.fill(x2 - 2, y1, x2, y2, 0xFF3D3D3D);

        guiGraphics.drawCenteredString(this.font, Component.literal("§c警告"), this.width / 2, y1 + 14, 0xFFFF8080);
        guiGraphics.drawCenteredString(this.font,
                Component.literal("当前正处于战术交战中，退出将视为放弃本局。"),
                this.width / 2, y1 + 48, 0xFFE6EEF7);
        guiGraphics.drawCenteredString(this.font, Component.literal("确认退出吗？"),
                this.width / 2, y1 + 66, 0xFFE6EEF7);

        this.drawButton(guiGraphics, this.stayButtonBounds(), "继续战斗", true, mouseX, mouseY);
        this.drawButton(guiGraphics, this.quitButtonBounds(), "放弃并退出", true, mouseX, mouseY);
    }

    private void drawOcean(GuiGraphics guiGraphics, MapConfig map) {
        guiGraphics.fill(0, 0, this.width, this.height, map.isNightBattle() ? OCEAN_NIGHT : OCEAN_DAY);
    }

    private void drawGrid(GuiGraphics guiGraphics, MapConfig map) {
        double step = 5000.0D;
        if (step * this.zoom < 18.0D) {
            return;
        }
        int alpha = map.isNightBattle() ? 0x10 : 0x22;
        int color = (alpha << 24) | 0x8FB6D8;
        for (double x = Math.ceil(map.minX() / step) * step; x <= map.maxX() + 1.0E-9D; x += step) {
            int sx = (int) Math.round(this.worldToScreenX(x));
            if (sx < 0 || sx > this.width) {
                continue;
            }
            guiGraphics.fill(sx, 0, sx + 1, this.height, color);
        }
        for (double y = Math.ceil(map.minY() / step) * step; y <= map.maxY() + 1.0E-9D; y += step) {
            int sy = (int) Math.round(this.worldToScreenY(y));
            if (sy < 0 || sy > this.height) {
                continue;
            }
            guiGraphics.fill(0, sy, this.width, sy + 1, color);
        }
    }

    private void drawMoonGlow(GuiGraphics guiGraphics) {
        double phase = (System.currentTimeMillis() % 6000L) / 6000.0D;
        float flicker = (float) (0.88D + 0.12D * Math.sin(phase * Math.PI * 2.0D));
        int radius = Math.max(24, (int) (this.height * 0.15D));
        int cx = (int) (radius * 0.30D);
        int cy = (int) (radius * 0.30D);
        this.fillCircle(guiGraphics, cx, cy, radius, this.alpha(0x1E, 0xC8E4FF, flicker));
        this.fillCircle(guiGraphics, cx, cy, (int) (radius * 0.70D), this.alpha(0x2A, 0xD8EEFF, flicker));
        this.fillCircle(guiGraphics, cx, cy, (int) (radius * 0.42D), this.alpha(0x38, 0xE8F6FF, flicker));
        this.fillCircle(guiGraphics, cx, cy, (int) (radius * 0.20D), this.alpha(0x50, 0xFFFFFF, flicker));
    }

    private int alpha(int baseAlpha, int rgb, float flicker) {
        int a = Math.max(0, Math.min(255, (int) (baseAlpha * flicker)));
        return (a << 24) | (rgb & 0xFFFFFF);
    }

    private void fillCircle(GuiGraphics guiGraphics, int cx, int cy, int radius, int color) {
        for (int dy = -radius; dy <= radius; dy++) {
            int half = (int) Math.sqrt((double) radius * radius - (double) dy * dy);
            if (half > 0) {
                guiGraphics.fill(cx - half, cy + dy, cx + half, cy + dy + 1, color);
            }
        }
    }

    private void drawWorldBorder(GuiGraphics guiGraphics, MapConfig map) {
        int x1 = (int) Math.round(this.worldToScreenX(map.minX()));
        int y1 = (int) Math.round(this.worldToScreenY(map.minY()));
        int x2 = (int) Math.round(this.worldToScreenX(map.maxX()));
        int y2 = (int) Math.round(this.worldToScreenY(map.maxY()));
        guiGraphics.fill(x1, y1, x2, y1 + 1, 0xFF2B4A66);
        guiGraphics.fill(x1, y2, x2, y2 + 1, 0xFF2B4A66);
        guiGraphics.fill(x1, y1, x1 + 1, y2, 0xFF2B4A66);
        guiGraphics.fill(x2, y1, x2 + 1, y2, 0xFF2B4A66);
    }

    private void drawIslands(GuiGraphics guiGraphics, MapConfig map) {
        for (IslandData island : map.getIslands()) {
            List<Point2D.Double> points = island.getPoints();
            if (points.size() < 3) {
                continue;
            }
            int sox = (int) Math.round(this.worldToScreenX(points.get(0).x));
            int soy = (int) Math.round(this.worldToScreenY(points.get(0).y));
            for (int i = 1; i < points.size() - 1; i++) {
                int x1 = (int) Math.round(this.worldToScreenX(points.get(i).x));
                int y1 = (int) Math.round(this.worldToScreenY(points.get(i).y));
                int x2 = (int) Math.round(this.worldToScreenX(points.get(i + 1).x));
                int y2 = (int) Math.round(this.worldToScreenY(points.get(i + 1).y));
                this.fillTriangle(guiGraphics, sox, soy, x1, y1, x2, y2, 0xFF2F5D3A);
            }
            for (int i = 0; i < points.size(); i++) {
                Point2D.Double a = points.get(i);
                Point2D.Double b = points.get((i + 1) % points.size());
                this.drawLine(guiGraphics,
                        (int) Math.round(this.worldToScreenX(a.x)), (int) Math.round(this.worldToScreenY(a.y)),
                        (int) Math.round(this.worldToScreenX(b.x)), (int) Math.round(this.worldToScreenY(b.y)),
                        0xFF63A878);
            }
        }
    }

    private void drawFormationLines(GuiGraphics guiGraphics) {
        if (this.zoom <= LOD_ZOOM) {
            return;
        }
        for (ClientShip ship : ClientBattleState.ownShips()) {
            if (!ship.hasFormationTarget()) {
                continue;
            }
            int sx = (int) Math.round(this.worldToScreenX(ship.getX()));
            int sy = (int) Math.round(this.worldToScreenY(ship.getY()));
            int tx = (int) Math.round(this.worldToScreenX(ship.getFormationTargetX()));
            int ty = (int) Math.round(this.worldToScreenY(ship.getFormationTargetY()));
            this.drawDashedLine(guiGraphics, sx, sy, tx, ty, 0x99FFD770, 4, 4);
            guiGraphics.fill(tx - 2, ty - 2, tx + 3, ty + 3, 0xCCFFD770);
        }
    }

    /** 水柱/爆炸：半径用世界米（50m 基准）× zoom，宏观视角下只剩 1px 光点。 */
    private void drawSplashes(GuiGraphics guiGraphics) {
        if (this.zoom <= LOD_ZOOM) {
            this.splashes.clear();
            return;
        }
        long now = System.currentTimeMillis();
        for (int i = this.splashes.size() - 1; i >= 0; i--) {
            double[] splash = this.splashes.get(i);
            if (now > splash[2]) {
                this.splashes.remove(i);
                continue;
            }
            double t = 1.0D - (splash[2] - now) / 700.0D;
            int x = (int) Math.round(this.worldToScreenX(splash[0]));
            int y = (int) Math.round(this.worldToScreenY(splash[1]));
            int type = (int) splash[3];
            double worldRadius = type >= 2 ? 140.0D * (0.35D + t) : 50.0D * (0.35D + t);
            int radius = (int) Math.max(1, worldRadius * this.zoom);
            int color;
            if (type == 3) {
                color = 0x55202020;
            } else if (type == 2) {
                color = 0xBBFF7722;
            } else if (type == 1) {
                color = 0x99FF8844;
            } else {
                color = 0x88FFFFFF;
            }
            this.fillCircle(guiGraphics, x, y, radius, color);
        }
    }

    // ---------------------------------------------------------------- 舰船渲染

    private void drawShips(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        long now = System.currentTimeMillis();
        boolean macro = this.zoom <= LOD_ZOOM;

        for (ClientShip ship : ClientBattleState.ships()) {
            double sx = this.worldToScreenX(ship.renderX(now));
            double sy = this.worldToScreenY(ship.renderY(now));
            if (sx < -200 || sy < -200 || sx > this.width + 200 || sy > this.height + 200) {
                continue;
            }

            if (macro) {
                // 宏观视角：只允许一个 3×3 纯色方块
                int color = ship.isMine() ? 0xFF4FC3FF : 0xFFFF5252;
                guiGraphics.fill((int) Math.round(sx) - 1, (int) Math.round(sy) - 1,
                        (int) Math.round(sx) + 2, (int) Math.round(sy) + 2, color);
                continue;
            }

            if (ship.isWreck()) {
                int len = (int) Math.max(6.0D, Math.min(40.0D, ship.getHullLength() * this.zoom));
                guiGraphics.fill((int) Math.round(sx) - len / 2, (int) Math.round(sy) - 3,
                        (int) Math.round(sx) + len / 2, (int) Math.round(sy) + 4, 0xFF3A3A3A);
                this.fillCircle(guiGraphics, (int) Math.round(sx), (int) Math.round(sy), 3, 0xFF5A2A2A);
                continue;
            }

            boolean selected = this.selectedShipIds.contains(ship.getId());
            boolean targetable = this.menu == MENU_AUTO && !ship.isMine();
            boolean highlight = targetable && (this.isAutoTarget(ship) || this.inRange(ship));

            this.drawShipSprite(guiGraphics, ship, sx, sy, ship.renderHeading(now), selected, highlight);

            if (ship.isGrounded()) {
                if (this.groundedShips.add(ship.getId())) {
                    this.appendServerLog("[航行] 舰船触礁搁浅，正在抢修。");
                }
                this.drawGroundedMarker(guiGraphics, sx, sy, 14.0D);
            } else {
                this.groundedShips.remove(ship.getId());
            }

            this.drawHpBar(guiGraphics, ship, sx, sy);
            if (ship.getId() == this.flagshipId) {
                this.drawFlagshipStar(guiGraphics, sx, sy);
            }
            if (selected) {
                guiGraphics.drawCenteredString(this.font, ship.getDisplayName(),
                        (int) Math.round(sx), (int) Math.round(sy) + 16, 0xFFE6EEF7);
            }
        }
    }

    /**
     * 贴图渲染：动态读 textures/gui/ships/ship_&lt;modelId&gt;.png，
     * 用 PoseStack 做非等比拉伸（宽 = 舰宽、长 = 舰长），缺失时按 classId 画北约军标。
     */
    private void drawShipSprite(GuiGraphics guiGraphics, ClientShip ship, double sx, double sy,
                                double headingDeg, boolean selected, boolean highlight) {
        double screenLength = Math.max(4.0D, ship.getHullLength() * this.zoom);
        // 视觉宽长比按舰种取，直接决定“胖瘦”：真实 1:8 在屏幕上细成针，这里用 1:4~1:6
        double screenWidth = Math.max(3.0D, ship.getHullLength() * this.visualBeamRatio(ship) * this.zoom);

        ResourceLocation texture = this.textureFor(ship.getModelId());

        PoseStack pose = guiGraphics.pose();
        pose.pushPose();
        pose.translate((float) sx, (float) sy, 0.0F);
        pose.mulPose(Axis.ZP.rotationDegrees((float) headingDeg));
        pose.scale((float) (screenWidth / 64.0D), (float) (screenLength / 64.0D), 1.0F);

        if (texture != null) {
            // 贴图是白色剪影，按阵营染色
            if (ship.isMine()) {
                guiGraphics.setColor(0.45F, 0.65F, 1.0F, 1.0F);
            } else {
                guiGraphics.setColor(1.0F, 0.55F, 0.55F, 1.0F);
            }
            guiGraphics.blit(texture, -32, -32, 0, 0, 64, 64, 64, 64);
            guiGraphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        } else {
            this.drawFallbackGlyph(guiGraphics, ship, selected, highlight);
        }
        pose.popPose();

        if (selected || highlight) {
            this.drawSelectionBrackets(guiGraphics, sx, sy, Math.max(screenLength, 12.0D),
                    highlight && !selected ? 0xFFFFD770 : 0xFFFFD770);
        }
    }

    /** 视觉宽长比：驱逐 1/6、巡洋 1/5、战列 1/4、航母 1/4.5。 */
    private double visualBeamRatio(ClientShip ship) {
        String classId = ship.getClassId().toLowerCase();
        if (classId.contains("destroyer")) {
            return 1.0D / 6.0D;
        }
        if (classId.contains("battleship")) {
            return 1.0D / 4.0D;
        }
        if (classId.contains("carrier")) {
            return 1.0D / 4.5D;
        }
        return 1.0D / 5.0D;
    }

    /** 无贴图时的北约军标：按 classId 分支，绝不再用同一种默认图形。 */
    private void drawFallbackGlyph(GuiGraphics guiGraphics, ClientShip ship, boolean selected, boolean highlight) {
        String classId = ship.getClassId().toLowerCase();
        int hull = ship.isMine() ? 0xFF2F6FC9 : 0xFFB23A3A;
        int edge = highlight ? 0xFFFFD770 : (ship.isMine() ? 0xFF8FC1FF : 0xFFFF9A9A);

        int[][] points;
        if (classId.contains("carrier")) {
            // 航母：长条矩形 + 甲板中线
            points = rect(-11, -31, 11, 31);
            fillPolygon(guiGraphics, points, hull);
            outlinePolygon(guiGraphics, points, edge);
            guiGraphics.fill(-1, -27, 1, 27, 0xAAE8F3FF);
        } else if (classId.contains("battleship")) {
            // 战列舰：厚实矩形 + 舰艏
            points = rect(-14, -28, 14, 28);
            fillPolygon(guiGraphics, points, hull);
            outlinePolygon(guiGraphics, points, edge);
            fillPolygon(guiGraphics, new int[][]{{0, -34}, {-14, -27}, {14, -27}}, hull);
            outlinePolygon(guiGraphics, new int[][]{{0, -34}, {-14, -27}, {14, -27}}, edge);
        } else if (classId.contains("destroyer")) {
            // 驱逐舰：细长多边形
            points = new int[][]{{0, -32}, {5, -20}, {7, 20}, {4, 30}, {-4, 30}, {-7, 20}, {-5, -20}};
            fillPolygon(guiGraphics, points, hull);
            outlinePolygon(guiGraphics, points, edge);
        } else {
            // 巡洋舰：六边形
            points = new int[][]{{0, -32}, {12, -22}, {12, 22}, {0, 30}, {-12, 22}, {-12, -22}};
            fillPolygon(guiGraphics, points, hull);
            outlinePolygon(guiGraphics, points, edge);
            guiGraphics.fill(-1, -20, 1, 16, 0x99E8F3FF);
        }
    }

    private static int[][] rect(int x1, int y1, int x2, int y2) {
        return new int[][]{{x1, y1}, {x2, y1}, {x2, y2}, {x1, y2}};
    }

    private void fillPolygon(GuiGraphics guiGraphics, int[][] points, int color) {
        for (int i = 1; i < points.length - 1; i++) {
            this.fillTriangle(guiGraphics, points[0][0], points[0][1],
                    points[i][0], points[i][1], points[i + 1][0], points[i + 1][1], color);
        }
    }

    private void outlinePolygon(GuiGraphics guiGraphics, int[][] points, int color) {
        for (int i = 0; i < points.length; i++) {
            int[] a = points[i];
            int[] b = points[(i + 1) % points.length];
            this.drawLine(guiGraphics, a[0], a[1], b[0], b[1], color);
        }
    }

    /** 选中/目标括号：固定像素大小，不随 zoom 变化。 */
    private void drawSelectionBrackets(GuiGraphics guiGraphics, double sx, double sy,
                                       double screenLength, int color) {
        int r = (int) Math.max(9.0D, Math.min(40.0D, screenLength * 0.6D));
        int cx = (int) Math.round(sx);
        int cy = (int) Math.round(sy);
        int tick = Math.max(3, r / 3);
        guiGraphics.fill(cx - r, cy - r, cx - r + tick, cy - r + 1, color);
        guiGraphics.fill(cx - r, cy - r, cx - r + 1, cy - r + tick, color);
        guiGraphics.fill(cx + r - tick, cy - r, cx + r, cy - r + 1, color);
        guiGraphics.fill(cx + r - 1, cy - r, cx + r, cy - r + tick, color);
        guiGraphics.fill(cx - r, cy + r - 1, cx - r + tick, cy + r, color);
        guiGraphics.fill(cx - r, cy + r - tick, cx - r + 1, cy + r, color);
        guiGraphics.fill(cx + r - tick, cy + r - 1, cx + r, cy + r, color);
        guiGraphics.fill(cx + r - 1, cy + r - tick, cx + r, cy + r, color);
    }

    /** 旗舰星标：固定屏幕像素。 */
    private void drawFlagshipStar(GuiGraphics guiGraphics, double sx, double sy) {
        int cx = (int) Math.round(sx);
        int cy = (int) Math.round(sy) + 10;
        this.fillTriangle(guiGraphics, cx, cy - 4, cx - 4, cy + 2, cx + 4, cy + 2, 0xFFFFD770);
        this.fillTriangle(guiGraphics, cx, cy + 5, cx - 4, cy - 1, cx + 4, cy - 1, 0xFFFFD770);
    }

    /** 血条：固定屏幕像素，只在战术视角绘制。 */
    private void drawHpBar(GuiGraphics guiGraphics, ClientShip ship, double sx, double sy) {
        if (!ship.isMine() || this.zoom <= LOD_ZOOM) {
            return;
        }
        double ratio = ship.hpRatio();
        int width = 18;
        int x = (int) Math.round(sx) - width / 2;
        int y = (int) Math.round(sy) - 16;
        int color = ratio > 0.6D ? 0xFF56C46A : (ratio > 0.3D ? 0xFFE0B040 : 0xFFE05050);
        guiGraphics.fill(x, y, x + width, y + 2, 0xAA000000);
        guiGraphics.fill(x, y, x + (int) Math.round(width * ratio), y + 2, color);
    }

    /** 贴图查找：缺失或加载失败都返回 null，走几何兜底，不会 NPE。 */
    private ResourceLocation textureFor(String modelId) {
        if (this.shipTextures.containsKey(modelId)) {
            return this.shipTextures.get(modelId);
        }
        ResourceLocation result = null;
        try {
            ResourceLocation candidate = new ResourceLocation(
                    com.tacticalwargame.TacticalWargame.MOD_ID,
                    "textures/gui/ships/ship_" + modelId + ".png");
            if (Minecraft.getInstance().getResourceManager().getResource(candidate).isPresent()) {
                result = candidate;
            }
        } catch (Exception ignored) {
            result = null;
        }
        this.shipTextures.put(modelId, result);
        return result;
    }
    private void drawGroundedMarker(GuiGraphics guiGraphics, double sx, double sy, double lenPx) {
        int baseY = (int) Math.round(sy - lenPx * 0.5D - 10.0D);
        int cx = (int) Math.round(sx);
        this.fillTriangle(guiGraphics, cx, baseY, cx - 5, baseY + 9, cx + 5, baseY + 9, 0xFFFFB020);
    }

    private void drawShells(GuiGraphics guiGraphics, float partialTick) {
        if (this.zoom <= LOD_ZOOM) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        long gameTime = minecraft.level == null ? 0L : minecraft.level.getGameTime();
        for (ClientShell shell : ClientBattleState.shells()) {
            double p = shell.progress(gameTime, partialTick);
            double x = shell.getStartX() + (shell.getTargetX() - shell.getStartX()) * p;
            double y = shell.getStartY() + (shell.getTargetY() - shell.getStartY()) * p;
            int sx = (int) Math.round(this.worldToScreenX(x));
            int sy = (int) Math.round(this.worldToScreenY(y));
            int color = shell.isTorpedo() ? 0xFFFFD770 : 0xFFFFF0C0;
            this.fillCircle(guiGraphics, sx, sy, 2, color);
            if (shell.isTorpedo()) {
                this.fillCircle(guiGraphics, sx, sy, 4, 0x44FFD770);
            }
        }
    }

    /** 伤害飘字：1 秒内上浮、渐隐，固定屏幕像素。 */
    private void drawFloatingTexts(GuiGraphics guiGraphics) {
        if (this.zoom <= LOD_ZOOM) {
            return;
        }
        for (FloatingText text : this.floatingTexts) {
            double progress = 1.0D - text.life / (double) text.maxLife;
            int x = (int) Math.round(this.worldToScreenX(text.worldX));
            int y = (int) Math.round(this.worldToScreenY(text.worldY) - progress * 18.0D);
            int alpha = (int) (255.0D * Math.max(0.0D, 1.0D - progress));
            int color = (alpha << 24) | 0x00FF4444;
            guiGraphics.drawCenteredString(this.font, text.text, x, y, color);
        }
    }

    private void drawSelectionBox(GuiGraphics guiGraphics) {
        if (!this.selecting) {
            return;
        }
        int x1 = (int) Math.round(Math.min(this.selectStartX, this.selectEndX));
        int y1 = (int) Math.round(Math.min(this.selectStartY, this.selectEndY));
        int x2 = (int) Math.round(Math.max(this.selectStartX, this.selectEndX));
        int y2 = (int) Math.round(Math.max(this.selectStartY, this.selectEndY));
        guiGraphics.fill(x1, y1, x2, y1 + 1, 0xFF7FB6FF);
        guiGraphics.fill(x1, y2, x2, y2 + 1, 0xFF7FB6FF);
        guiGraphics.fill(x1, y1, x1 + 1, y2, 0xFF7FB6FF);
        guiGraphics.fill(x2, y1, x2 + 1, y2, 0xFF7FB6FF);
    }

    private void drawSteerArrow(GuiGraphics guiGraphics) {
        if (!this.steering) {
            return;
        }
        int x1 = (int) Math.round(this.steerStartX);
        int y1 = (int) Math.round(this.steerStartY);
        int x2 = (int) Math.round(this.steerEndX);
        int y2 = (int) Math.round(this.steerEndY);
        this.drawLine(guiGraphics, x1, y1, x2, y2, 0xFFFFD770);
        double angle = Math.atan2(y2 - y1, x2 - x1);
        int ax = (int) Math.round(x2 - Math.cos(angle) * 8.0D);
        int ay = (int) Math.round(y2 - Math.sin(angle) * 8.0D);
        this.fillTriangle(guiGraphics, x2, y2,
                (int) Math.round(ax - Math.sin(angle) * 5.0D), (int) Math.round(ay + Math.cos(angle) * 5.0D),
                (int) Math.round(ax + Math.sin(angle) * 5.0D), (int) Math.round(ay - Math.cos(angle) * 5.0D),
                0xFFFFD770);
    }

    private void drawPreview(GuiGraphics guiGraphics) {
        if (this.menu != MENU_FORMATION_PREVIEW) {
            return;
        }
        List<ClientShip> selected = this.selectedShips();
        for (int i = 0; i < Math.min(selected.size(), this.previewTargets.size()); i++) {
            ClientShip ship = selected.get(i);
            double[] target = this.previewTargets.get(i);
            int sx = (int) Math.round(this.worldToScreenX(ship.getX()));
            int sy = (int) Math.round(this.worldToScreenY(ship.getY()));
            int tx = (int) Math.round(this.worldToScreenX(target[0]));
            int ty = (int) Math.round(this.worldToScreenY(target[1]));
            this.drawDashedLine(guiGraphics, sx, sy, tx, ty, 0xAA7FE1FF, 5, 5);
            this.fillCircle(guiGraphics, tx, ty, 4, 0xAA7FE1FF);
            guiGraphics.drawString(this.font, String.valueOf(i + 1), tx + 5, ty - 5, 0xCCFFFFFF, false);
        }
    }

    // ---------------------------------------------------------------- 菜单

    private void drawMenus(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        if (this.menu == MENU_NONE) {
            boolean enabled = !this.selectedShipIds.isEmpty();
            this.drawButton(guiGraphics, this.menuButtonBounds(0), "结阵", enabled, mouseX, mouseY);
            this.drawButton(guiGraphics, this.menuButtonBounds(1), "攻击", enabled, mouseX, mouseY);
            if (enabled) {
                guiGraphics.drawString(this.font, "已选 " + this.selectedShipIds.size() + " 艘",
                        this.menuButtonBounds(0)[0], this.height - 74, 0xFFD770, false);
            }
            return;
        }

        if (this.menu == MENU_FORMATION || this.menu == MENU_FORMATION_PREVIEW) {
            for (int i = 0; i < FormationType.values().length; i++) {
                FormationType type = FormationType.values()[i];
                int[] r = this.formationTileBounds(i);
                boolean enabled = type.allows(this.selectedShipIds.size());
                boolean hover = inside(mouseX, mouseY, r);
                int bg = enabled ? (hover ? 0xFF1F3A55 : 0xFF15263A) : 0xFF1A1A1A;
                guiGraphics.fill(r[0], r[1], r[0] + r[2], r[1] + r[3], bg);
                guiGraphics.fill(r[0], r[1], r[0] + r[2], r[1] + 1, enabled ? 0xFF4C7BA6 : 0xFF333333);
                guiGraphics.fill(r[0], r[1] + r[3] - 1, r[0] + r[2], r[1] + r[3], enabled ? 0xFF4C7BA6 : 0xFF333333);
                this.drawFormationDots(guiGraphics, type, r[0], r[1] + 6, r[2], 30, enabled);
                guiGraphics.drawCenteredString(this.font, type.getDisplayName(),
                        r[0] + r[2] / 2, r[1] + r[3] - 14, enabled ? 0xFFD9E6F2 : 0xFF666666);
            }
            guiGraphics.drawCenteredString(this.font,
                    Component.literal("选择阵型（灰色表示舰船数量不足）"),
                    this.width / 2, this.height - 186, 0xFF9FB3C8);
        }

        if (this.menu == MENU_FORMATION_PREVIEW) {
            this.drawButton(guiGraphics, this.confirmButtonBounds(), "确认结阵", true, mouseX, mouseY);
            this.drawButton(guiGraphics, this.cancelButtonBounds(), "取消", true, mouseX, mouseY);
        }

        if (this.menu == MENU_FIRE_CHOOSE) {
            this.drawButton(guiGraphics, this.autoButtonBounds(), "自动射击", true, mouseX, mouseY);
            this.drawButton(guiGraphics, this.manualButtonBounds(), "手动射击", true, mouseX, mouseY);
            guiGraphics.drawCenteredString(this.font,
                    Component.literal("自动：服务端算提前量（散布较大）  手动：自己算提前量（散布 15m）"),
                    this.width / 2, this.height - 76, 0xFF9FB3C8);
        }

        if (this.menu == MENU_AUTO) {
            for (int i = 0; i < FireStrategy.values().length; i++) {
                FireStrategy strategy = FireStrategy.values()[i];
                int[] r = this.strategyButtonBounds(i);
                boolean active = strategy == this.autoStrategy;
                boolean hover = inside(mouseX, mouseY, r);
                int bg = active ? 0xFF2D5B3A : (hover ? 0xFF2B4A66 : 0xFF1B2E42);
                guiGraphics.fill(r[0], r[1], r[0] + r[2], r[1] + r[3], bg);
                guiGraphics.fill(r[0], r[1], r[0] + r[2], r[1] + 1,
                        active ? 0xFF6FCF8B : 0xFF5A8CB8);
                guiGraphics.drawCenteredString(this.font, strategy.getDisplayName(),
                        r[0] + r[2] / 2, r[1] + 6, active ? 0xFFEAFFEA : 0xFFC9D1D9);
            }
            this.drawButton(guiGraphics, this.autoConfirmBounds(),
                    "确认开火 (" + this.autoTargets.size() + ")", !this.autoTargets.isEmpty(), mouseX, mouseY);
            guiGraphics.drawCenteredString(this.font,
                    Component.literal("点击敌舰勾选目标（可多选），上方按钮切换集火策略"),
                    this.width / 2, this.height - 108, 0xFFFFD770);
        }

        if (this.menu == MENU_MANUAL) {
            this.drawManualHud(guiGraphics, mouseX, mouseY);
        }

        if (System.currentTimeMillis() < this.noticeUntil) {
            guiGraphics.drawCenteredString(this.font, Component.literal("§c" + this.notice),
                    this.width / 2, this.height - 210, 0xFF6B6B);
        }
    }

    /** MANUAL 火控 HUD：距离、飞行时间、瞄准虚线、悬停敌舰时的建议提前量。 */
    private void drawManualHud(GuiGraphics guiGraphics, double mouseX, double mouseY) {
        int cx = (int) Math.round(mouseX);
        int cy = (int) Math.round(mouseY);

        double aimX = this.screenToWorldX(mouseX);
        double aimY = this.screenToWorldY(mouseY);

        // 舰队中心（框选舰船的平均位置）
        long now = System.currentTimeMillis();
        List<ClientShip> selected = this.selectedShips();
        double fx = 0.0D;
        double fy = 0.0D;
        for (ClientShip ship : selected) {
            fx += ship.renderX(now);
            fy += ship.renderY(now);
        }
        if (!selected.isEmpty()) {
            fx /= selected.size();
            fy /= selected.size();
        }

        double distance = Math.hypot(aimX - fx, aimY - fy);
        double flightSeconds = distance / 800.0D;

        // 极细虚线：舰队中心 → 落点
        if (!selected.isEmpty()) {
            this.drawDashedLine(guiGraphics,
                    (int) Math.round(this.worldToScreenX(fx)), (int) Math.round(this.worldToScreenY(fy)),
                    cx, cy, 0x55FFFFFF, 3, 5);
        }

        this.drawLine(guiGraphics, cx - 14, cy, cx - 5, cy, 0xFFFFD770);
        this.drawLine(guiGraphics, cx + 5, cy, cx + 14, cy, 0xFFFFD770);
        this.drawLine(guiGraphics, cx, cy - 14, cx, cy - 5, 0xFFFFD770);
        this.drawLine(guiGraphics, cx, cy + 5, cx, cy + 14, 0xFFFFD770);

        int textX = cx + 18;
        int textY = cy - 4;
        guiGraphics.drawString(this.font, String.format("距离：%.0f m", distance), textX, textY,
                0xFF3FBF6F, false);
        guiGraphics.drawString(this.font, String.format("飞行时间：%.1fs", flightSeconds), textX, textY + 12,
                0xFFE8F3FF, false);

        ClientShip hover = this.shipAt(mouseX, mouseY);
        if (hover != null && !hover.isMine()) {
            double lead = hover.getSpeed() * flightSeconds;
            guiGraphics.drawString(this.font, String.format("建议提前量：%.0f m", lead), textX, textY + 24,
                    0xFFFFD770, false);
        }

        guiGraphics.drawString(this.font, "左键开火 · 右键取消", 20, this.height - 58, 0xFF9FB3C8, false);
    }

    private void drawButton(GuiGraphics guiGraphics, int[] r, String label, boolean enabled,
                            int mouseX, int mouseY) {
        boolean hover = enabled && inside(mouseX, mouseY, r);
        guiGraphics.fill(r[0], r[1], r[0] + r[2], r[1] + r[3], enabled ? (hover ? 0xFF2B4A66 : 0xFF1B2E42) : 0xFF1A1A1A);
        guiGraphics.fill(r[0], r[1], r[0] + r[2], r[1] + 1, enabled ? 0xFF5A8CB8 : 0xFF333333);
        guiGraphics.drawCenteredString(this.font, label, r[0] + r[2] / 2, r[1] + 6,
                enabled ? 0xFFE6EEF7 : 0xFF666666);
    }

    private void drawFormationDots(GuiGraphics guiGraphics, FormationType type, int x, int y,
                                   int width, int height, boolean enabled) {
        int cx = x + width / 2;
        int cy = y + height / 2;
        int color = enabled ? 0xFF9FD3FF : 0xFF555555;
        int n = Math.max(2, Math.min(6, type == FormationType.RING ? 6 : 5));
        if (type == FormationType.LINE_AHEAD) {
            for (int i = 0; i < n; i++) {
                this.fillCircle(guiGraphics, cx, cy - 10 + i * 5, 1, color);
            }
        } else if (type == FormationType.DOUBLE_LINE) {
            for (int i = 0; i < n; i++) {
                this.fillCircle(guiGraphics, cx - 4, cy - 10 + i * 5, 1, color);
                this.fillCircle(guiGraphics, cx + 4, cy - 10 + i * 5, 1, color);
            }
        } else if (type == FormationType.RING) {
            for (int i = 0; i < n; i++) {
                double a = Math.PI * 2.0D * i / n;
                this.fillCircle(guiGraphics, cx + (int) (10 * Math.sin(a)), cy + (int) (10 * Math.cos(a)), 1, color);
            }
        } else if (type == FormationType.ECHELON) {
            for (int i = 0; i < n; i++) {
                this.fillCircle(guiGraphics, cx - 8 + i * 4, cy + 6 - i * 4, 1, color);
            }
        } else {
            for (int i = 0; i < n; i++) {
                this.fillCircle(guiGraphics, cx - 10 + i * 5, cy, 1, color);
            }
        }
    }

    // ---------------------------------------------------------------- 小地图 / HUD

    private void drawMinimap(GuiGraphics guiGraphics, MapConfig map, int mouseX, int mouseY) {
        int x1 = this.minimapX1;
        int y1 = this.minimapY1;
        int x2 = this.minimapX2;
        int y2 = this.minimapY2;

        // 外框（先画在裁剪之外，避免被裁掉）
        guiGraphics.fill(x1 - 2, y1 - 2, x2 + 2, y2 + 2, 0xFF3D5A78);
        guiGraphics.drawString(this.font, "海图", x1, y1 - 13, 0xFF9FB3C8, false);

        // 裁剪：小地图里的岛屿/白框/舰位绝不外溢
        guiGraphics.enableScissor(x1, y1, x2, y2);
        try {
            guiGraphics.fill(x1, y1, x2, y2, 0xAA000000);

            double worldW = Math.max(1.0D, map.maxX() - map.minX());
            double worldH = Math.max(1.0D, map.maxY() - map.minY());
            double scale = Math.min((x2 - x1) / worldW, (y2 - y1) / worldH);

            for (IslandData island : map.getIslands()) {
                List<Point2D.Double> points = island.getPoints();
                if (points.size() < 3) {
                    continue;
                }
                int sox = this.minimapX(map, points.get(0).x, scale);
                int soy = this.minimapY(map, points.get(0).y, scale);
                for (int i = 1; i < points.size() - 1; i++) {
                    int tx1 = this.minimapX(map, points.get(i).x, scale);
                    int ty1 = this.minimapY(map, points.get(i).y, scale);
                    int tx2 = this.minimapX(map, points.get(i + 1).x, scale);
                    int ty2 = this.minimapY(map, points.get(i + 1).y, scale);
                    this.fillTriangle(guiGraphics, sox, soy, tx1, ty1, tx2, ty2, 0xFF3E7A52);
                }
            }

            long now = System.currentTimeMillis();
            for (ClientShip ship : ClientBattleState.ships()) {
                int mx = this.minimapX(map, ship.renderX(now), scale);
                int my = this.minimapY(map, ship.renderY(now), scale);
                boolean selected = this.selectedShipIds.contains(ship.getId());
                int color = ship.isMine() ? (selected ? 0xFFFFD770 : 0xFF7FD8FF) : 0xFFFF7070;
                guiGraphics.fill(mx - 1, my - 1, mx + 2, my + 2, color);
            }

            // 主视图取景框：先映射再夹到小地图范围内
            double halfW = this.width / 2.0D / this.zoom;
            double halfH = this.height / 2.0D / this.zoom;
            double vx1 = Math.max(map.minX(), this.camX - halfW);
            double vx2 = Math.min(map.maxX(), this.camX + halfW);
            double vy1 = Math.max(map.minY(), this.camY - halfH);
            double vy2 = Math.min(map.maxY(), this.camY + halfH);

            int rx1 = Mth.clamp(this.minimapX(map, vx1, scale), x1, x2 - 1);
            int rx2 = Mth.clamp(this.minimapX(map, vx2, scale), x1 + 1, x2 - 1);
            int ry1 = Mth.clamp(this.minimapY(map, vy1, scale), y1, y2 - 1);
            int ry2 = Mth.clamp(this.minimapY(map, vy2, scale), y1 + 1, y2 - 1);
            guiGraphics.fill(rx1, ry1, rx2, ry1 + 1, 0xCCFFFFFF);
            guiGraphics.fill(rx1, ry2 - 1, rx2, ry2, 0xCCFFFFFF);
            guiGraphics.fill(rx1, ry1, rx1 + 1, ry2, 0xCCFFFFFF);
            guiGraphics.fill(rx2 - 1, ry1, rx2, ry2, 0xCCFFFFFF);
        } finally {
            guiGraphics.disableScissor();
        }

        // 点击小地图跳转视角
        if (mouseX >= x1 && mouseX <= x2 && mouseY >= y1 && mouseY <= y2) {
            guiGraphics.fill(x1, y1, x2, y1 + 1, 0x88FFFFFF);
        }
    }

    private int minimapX(MapConfig map, double worldX, double scale) {
        return this.minimapX1 + (int) Math.round((worldX - map.minX()) * scale);
    }

    private int minimapY(MapConfig map, double worldY, double scale) {
        return this.minimapY1 + (int) Math.round((worldY - map.minY()) * scale);
    }

    private void drawHud(GuiGraphics guiGraphics, MapConfig map, int mouseX, int mouseY) {
        String title = "战术海图  " + map.getName() + (map.isNightBattle() ? "  §9[夜战]" : "  §7[昼战]");
        guiGraphics.drawString(this.font, title, 20, 14, 0xFFE6EEF7, false);
        guiGraphics.drawString(this.font, String.format("缩放 %.3f   已选 %d 艘   舰船 %d 艘",
                this.zoom, this.selectedShipIds.size(), ClientBattleState.ships().size()), 20, 28, 0xFF9FB3C8, false);
        guiGraphics.drawString(this.font, String.format("光标 %.0f, %.0f",
                this.screenToWorldX(mouseX), this.screenToWorldY(mouseY)), 20, 42, 0xFF9FB3C8, false);
    }

    private void drawTacticalLog(GuiGraphics guiGraphics) {
        int start = Math.max(0, this.tacticalLog.size() - 6);
        for (int i = start; i < this.tacticalLog.size(); i++) {
            String line = this.tacticalLog.get(i);
            int x = this.width - 12 - this.font.width(line);
            guiGraphics.drawString(this.font, line, x, 12 + (i - start) * 12, 0xFFD770, false);
        }
    }

    // ---------------------------------------------------------------- 图元

    private void fillTriangle(GuiGraphics guiGraphics, int x1, int y1, int x2, int y2, int x3, int y3, int color) {
        int minX = Math.min(x1, Math.min(x2, x3));
        int maxX = Math.max(x1, Math.max(x2, x3));
        int minY = Math.min(y1, Math.min(y2, y3));
        int maxY = Math.max(y1, Math.max(y2, y3));
        double area = (x2 - x1) * (double) (y3 - y1) - (x3 - x1) * (double) (y2 - y1);
        if (Math.abs(area) < 1.0E-6D) {
            return;
        }
        for (int y = minY; y <= maxY; y++) {
            for (int x = minX; x <= maxX; x++) {
                double w1 = ((x2 - x) * (double) (y3 - y) - (x3 - x) * (double) (y2 - y)) / area;
                double w2 = ((x3 - x) * (double) (y1 - y) - (x1 - x) * (double) (y3 - y)) / area;
                double w3 = 1.0D - w1 - w2;
                if (w1 >= -0.002D && w2 >= -0.002D && w3 >= -0.002D) {
                    guiGraphics.fill(x, y, x + 1, y + 1, color);
                }
            }
        }
    }

    private void fillRotatedRect(GuiGraphics guiGraphics, double cx, double cy,
                                 double halfLen, double halfBeam, double rad, int color) {
        double sin = Math.sin(rad);
        double cos = Math.cos(rad);
        double fx = sin * halfLen;
        double fy = -cos * halfLen;
        double rx = cos * halfBeam;
        double ry = sin * halfBeam;
        this.fillQuad(guiGraphics,
                cx + fx + rx, cy + fy + ry,
                cx + fx - rx, cy + fy - ry,
                cx - fx - rx, cy - fy - ry,
                cx - fx + rx, cy - fy + ry, color);
    }

    private void fillRotatedTriangle(GuiGraphics guiGraphics, double cx, double cy,
                                     double len, double halfBeam, double rad, int color) {
        double sin = Math.sin(rad);
        double cos = Math.cos(rad);
        this.fillTriangle(guiGraphics,
                (int) Math.round(cx + sin * len), (int) Math.round(cy - cos * len),
                (int) Math.round(cx - cos * halfBeam), (int) Math.round(cy - sin * halfBeam),
                (int) Math.round(cx + cos * halfBeam), (int) Math.round(cy + sin * halfBeam), color);
    }

    private void fillRotatedDiamond(GuiGraphics guiGraphics, double cx, double cy, double len, double rad, int color) {
        double sin = Math.sin(rad);
        double cos = Math.cos(rad);
        this.fillQuad(guiGraphics,
                cx + sin * len, cy - cos * len,
                cx + cos * len * 0.5D, cy + sin * len * 0.5D,
                cx - sin * len, cy + cos * len,
                cx - cos * len * 0.5D, cy - sin * len * 0.5D, color);
    }

    private void drawRotatedOutline(GuiGraphics guiGraphics, double cx, double cy,
                                    double halfLen, double halfBeam, double rad, int color) {
        double sin = Math.sin(rad);
        double cos = Math.cos(rad);
        double fx = sin * halfLen;
        double fy = -cos * halfLen;
        double rx = cos * halfBeam;
        double ry = sin * halfBeam;
        double[][] pts = {
                {cx + fx + rx, cy + fy + ry},
                {cx + fx - rx, cy + fy - ry},
                {cx - fx - rx, cy - fy - ry},
                {cx - fx + rx, cy - fy + ry}
        };
        for (int i = 0; i < 4; i++) {
            this.drawLine(guiGraphics,
                    (int) Math.round(pts[i][0]), (int) Math.round(pts[i][1]),
                    (int) Math.round(pts[(i + 1) % 4][0]), (int) Math.round(pts[(i + 1) % 4][1]), color);
        }
    }

    private void fillQuad(GuiGraphics guiGraphics, double x1, double y1, double x2, double y2,
                          double x3, double y3, double x4, double y4, int color) {
        this.fillTriangle(guiGraphics, (int) Math.round(x1), (int) Math.round(y1),
                (int) Math.round(x2), (int) Math.round(y2), (int) Math.round(x3), (int) Math.round(y3), color);
        this.fillTriangle(guiGraphics, (int) Math.round(x1), (int) Math.round(y1),
                (int) Math.round(x3), (int) Math.round(y3), (int) Math.round(x4), (int) Math.round(y4), color);
    }

    private void drawLine(GuiGraphics guiGraphics, int x1, int y1, int x2, int y2, int color) {
        int dx = Math.abs(x2 - x1);
        int dy = Math.abs(y2 - y1);
        int sx = x1 < x2 ? 1 : -1;
        int sy = y1 < y2 ? 1 : -1;
        int err = dx - dy;
        int guard = 0;
        while (guard++ < 4096) {
            guiGraphics.fill(x1, y1, x1 + 1, y1 + 1, color);
            if (x1 == x2 && y1 == y2) {
                break;
            }
            int e2 = err * 2;
            if (e2 > -dy) {
                err -= dy;
                x1 += sx;
            }
            if (e2 < dx) {
                err += dx;
                y1 += sy;
            }
        }
    }

    private void drawDashedLine(GuiGraphics guiGraphics, int x1, int y1, int x2, int y2,
                                int color, int dash, int gap) {
        double length = Math.hypot(x2 - x1, y2 - y1);
        if (length < 1.0D) {
            return;
        }
        double ux = (x2 - x1) / length;
        double uy = (y2 - y1) / length;
        double pos = 0.0D;
        while (pos < length) {
            double end = Math.min(length, pos + dash);
            this.drawLine(guiGraphics,
                    (int) Math.round(x1 + ux * pos), (int) Math.round(y1 + uy * pos),
                    (int) Math.round(x1 + ux * end), (int) Math.round(y1 + uy * end), color);
            pos = end + gap;
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
