package com.tacticalwargame.map;

import java.util.ArrayList;
import java.util.List;

/**
 * 与外部配置工具导出的 JSON 一一对应的地图数据。
 *
 * <pre>
 * {
 *   "id": "map_001",
 *   "name": "铁底湾海战",
 *   "worldSize": 50000,
 *   "maxCapacity": 50,
 *   "spawnAX": 5000, "spawnAY": 25000,
 *   "spawnBX": 45000, "spawnBY": 25000,
 *   "islands": [ { "id": "island_1", "points": [ {"x":20000,"y":20000}, ... ] } ]
 * }
 * </pre>
 */
public class MapConfig {

    private String id = "";
    private String name = "";
    private int worldSize = 50000;
    private int maxCapacity = 50;
    private double spawnAX;
    private double spawnAY;
    private double spawnBX;
    private double spawnBY;

    /** 出生范围半径（米）。0 表示固定点出生，>0 时在该圆内随机取点。 */
    private double spawnARadius;
    private double spawnBRadius;

    /** 夜战地图：影响探测（目视/雷达）与客户端配色。缺省 false = 昼战。 */
    private boolean nightBattle;

    private List<IslandData> islands = new ArrayList<>();
    /** 允许出击的舰种 classId；空表示不限制。 */
    private java.util.List<String> allowedClasses = new java.util.ArrayList<>();
    /** 是否允许空母支援（预留）。 */
    private boolean carrierSupport = false;

    /** 胜利条件；旧地图缺省按纯歼灭战处理。 */
    private VictoryConfig victory = new VictoryConfig();
    /** 地图自带 AI 舰船（运输/护航）。 */
    private java.util.List<AiShipDef> aiShips = new java.util.ArrayList<>();

    /**
     * 标记这份配置是否已经平移到“战场坐标系”（以地图中心为原点，范围 ±worldSize/2）。
     * transient：不参与 JSON 序列化。
     */
    private transient boolean battleSpace;

    public MapConfig() {
    }

    public String getId() {
        return this.id == null ? "" : this.id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getName() {
        return this.name == null ? "" : this.name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public int getWorldSize() {
        return this.worldSize;
    }

    public void setWorldSize(int worldSize) {
        this.worldSize = worldSize;
    }

    public java.util.List<String> getAllowedClasses() {
        return this.allowedClasses == null ? new java.util.ArrayList<>() : this.allowedClasses;
    }

    public boolean isCarrierSupport() {
        return this.carrierSupport;
    }

    public VictoryConfig getVictory() {
        if (this.victory == null) {
            this.victory = new VictoryConfig();
        }
        return this.victory;
    }

    public java.util.List<AiShipDef> getAiShips() {
        if (this.aiShips == null) {
            this.aiShips = new java.util.ArrayList<>();
        }
        return this.aiShips;
    }

    public int getMaxCapacity() {
        return this.maxCapacity;
    }

    public void setMaxCapacity(int maxCapacity) {
        this.maxCapacity = maxCapacity;
    }

    public double getSpawnAX() {
        return this.spawnAX;
    }

    public double getSpawnAY() {
        return this.spawnAY;
    }

    public double getSpawnBX() {
        return this.spawnBX;
    }

    public double getSpawnBY() {
        return this.spawnBY;
    }

    public boolean isNightBattle() {
        return this.nightBattle;
    }

    public void setNightBattle(boolean nightBattle) {
        this.nightBattle = nightBattle;
    }

    public void setSpawnA(double x, double y) {
        this.spawnAX = x;
        this.spawnAY = y;
    }

    public void setSpawnB(double x, double y) {
        this.spawnBX = x;
        this.spawnBY = y;
    }

    public double getSpawnARadius() {
        return this.spawnARadius;
    }

    public void setSpawnARadius(double spawnARadius) {
        this.spawnARadius = Math.max(0.0D, spawnARadius);
    }

    public double getSpawnBRadius() {
        return this.spawnBRadius;
    }

    public void setSpawnBRadius(double spawnBRadius) {
        this.spawnBRadius = Math.max(0.0D, spawnBRadius);
    }

    // ---------------------------------------------------------------- 坐标系

    public boolean isBattleSpace() {
        return this.battleSpace;
    }

    /** 战场坐标系下的左边界；原始 JSON 坐标系下为 0。 */
    public double minX() {
        return this.battleSpace ? -this.worldSize / 2.0D : 0.0D;
    }

    public double maxX() {
        return this.battleSpace ? this.worldSize / 2.0D : (double) this.worldSize;
    }

    public double minY() {
        return this.battleSpace ? -this.worldSize / 2.0D : 0.0D;
    }

    public double maxY() {
        return this.battleSpace ? (double) this.worldSize / 2.0D : (double) this.worldSize;
    }

    /**
     * 返回一份平移到战场坐标系（原点在地图中心）的副本，岛屿与出生点一起平移。
     * 战场演算、摄像机、渲染全部使用这份副本；JSON 契约仍然是 0..worldSize。
     */
    public MapConfig battleView() {
        double half = this.worldSize / 2.0D;
        MapConfig copy = new MapConfig();
        copy.id = this.getId();
        copy.name = this.getName();
        copy.worldSize = this.worldSize;
        copy.maxCapacity = this.maxCapacity;
        copy.spawnAX = this.spawnAX - half;
        copy.spawnAY = this.spawnAY - half;
        copy.spawnBX = this.spawnBX - half;
        copy.spawnBY = this.spawnBY - half;
        copy.spawnARadius = this.spawnARadius;
        copy.spawnBRadius = this.spawnBRadius;
        copy.nightBattle = this.nightBattle;
        copy.islands = new ArrayList<>();
        for (IslandData island : getIslands()) {
            List<java.awt.geom.Point2D.Double> shifted = new ArrayList<>();
            for (java.awt.geom.Point2D.Double p : island.getPoints()) {
                shifted.add(new java.awt.geom.Point2D.Double(p.x - half, p.y - half));
            }
            copy.islands.add(new IslandData(island.getId(), shifted));
        }
        copy.battleSpace = true;
        return copy;
    }

    /**
     * 在出生范围内取一个随机且不在岛上的点（战场坐标系）。
     *
     * <p>流程：随机采样 64 次 → 失败则取“圆内距所有岛屿最远”的候选点 → 仍然全是陆地就抛异常，
     * 由 {@code MapRegistry} 在加载阶段捕获并把这张地图挡在可选列表之外。</p>
     *
     * @throws IllegalStateException 出生范围完全落在陆地上
     */
    public java.awt.geom.Point2D.Double randomSpawn(boolean sideA, java.util.Random random) {
        double cx = sideA ? this.spawnAX : this.spawnBX;
        double cy = sideA ? this.spawnAY : this.spawnBY;
        double radius = sideA ? this.spawnARadius : this.spawnBRadius;
        String sideName = sideA ? "蓝方" : "红方";

        if (radius <= 0.0D) {
            if (MapGeometry.isPointInAnyIsland(this, cx, cy)) {
                throw new IllegalStateException(noWaterMessage(sideName, 0.0D));
            }
            return new java.awt.geom.Point2D.Double(cx, cy);
        }

        for (int attempt = 0; attempt < 64; attempt++) {
            double angle = random.nextDouble() * Math.PI * 2.0D;
            double dist = Math.sqrt(random.nextDouble()) * radius;
            double x = cx + Math.cos(angle) * dist;
            double y = cy + Math.sin(angle) * dist;
            if (isInsideWorld(x, y) && !MapGeometry.isPointInAnyIsland(this, x, y)) {
                return new java.awt.geom.Point2D.Double(x, y);
            }
        }

        // 兜底：在圆内采样，挑离所有岛屿最远的点
        java.awt.geom.Point2D.Double best = farthestWaterPointInCircle(cx, cy, radius);
        if (best == null) {
            throw new IllegalStateException(noWaterMessage(sideName, radius));
        }
        return best;
    }

    private String noWaterMessage(String sideName, double radius) {
        return "地图 [" + getId() + "] 的出生点半径 " + sideName + " [" + Math.round(radius)
                + "] 内无可用水域，请检查地图配置。";
    }

    /**
     * 在圆内找一个离所有岛屿最远的合法点；整圆都是陆地时返回 null。
     */
    private java.awt.geom.Point2D.Double farthestWaterPointInCircle(double cx, double cy, double radius) {
        java.awt.geom.Point2D.Double best = null;
        double bestScore = -1.0D;
        int angularSteps = 48;
        int radialSteps = 6;

        for (int a = 0; a < angularSteps; a++) {
            double angle = Math.PI * 2.0D * a / angularSteps;
            for (int r = 0; r <= radialSteps; r++) {
                // 从外圈往内收，外圈更容易远离岛屿
                double dist = radius * (1.0D - r * 0.15D);
                double x = cx + Math.cos(angle) * dist;
                double y = cy + Math.sin(angle) * dist;
                if (!isInsideWorld(x, y) || MapGeometry.isPointInAnyIsland(this, x, y)) {
                    continue;
                }
                double score = minDistanceToIslandEdges(x, y);
                if (score > bestScore) {
                    bestScore = score;
                    best = new java.awt.geom.Point2D.Double(x, y);
                }
            }
        }
        return best;
    }

    /** 点到所有岛屿边（含顶点）的最短距离；没有岛屿时返回 Double.MAX_VALUE。 */
    private double minDistanceToIslandEdges(double x, double y) {
        double min = Double.MAX_VALUE;
        for (IslandData island : getIslands()) {
            java.util.List<java.awt.geom.Point2D.Double> points = island.getPoints();
            if (points.size() < 3) {
                continue;
            }
            for (int i = 0; i < points.size(); i++) {
                java.awt.geom.Point2D.Double a = points.get(i);
                java.awt.geom.Point2D.Double b = points.get((i + 1) % points.size());
                min = Math.min(min, distanceToSegment(x, y, a.x, a.y, b.x, b.y));
            }
        }
        return min;
    }

    private static double distanceToSegment(double px, double py, double ax, double ay, double bx, double by) {
        double dx = bx - ax;
        double dy = by - ay;
        double lenSq = dx * dx + dy * dy;
        double t = lenSq <= 1.0E-12D ? 0.0D : ((px - ax) * dx + (py - ay) * dy) / lenSq;
        t = Math.max(0.0D, Math.min(1.0D, t));
        double qx = ax + dx * t;
        double qy = ay + dy * t;
        double ox = px - qx;
        double oy = py - qy;
        return Math.sqrt(ox * ox + oy * oy);
    }

    public List<IslandData> getIslands() {
        if (this.islands == null) {
            this.islands = new ArrayList<>();
        }
        return this.islands;
    }

    public void setIslands(List<IslandData> islands) {
        this.islands = islands == null ? new ArrayList<>() : islands;
    }

    /** 坐标是否落在海域范围内（自动适配原始坐标 / 战场坐标）。 */
    public boolean isInsideWorld(double x, double y) {
        return x >= minX() && y >= minY() && x <= maxX() && y <= maxY();
    }

    /**
     * 基础校验，返回问题列表；为空表示配置可用。
     */
    public List<String> validate() {
        List<String> problems = new ArrayList<>();
        if (getId().isEmpty()) {
            problems.add("id 为空");
        }
        if (getName().isEmpty()) {
            problems.add("name 为空");
        }
        if (this.worldSize <= 0) {
            problems.add("worldSize 必须 > 0");
        }
        if (this.maxCapacity <= 0) {
            problems.add("maxCapacity 必须 > 0");
        }
        if (!isInsideWorld(this.spawnAX, this.spawnAY)) {
            problems.add("蓝方出生点超出海域范围");
        }
        if (!isInsideWorld(this.spawnBX, this.spawnBY)) {
            problems.add("红方出生点超出海域范围");
        }
        if (this.spawnARadius < 0.0D || this.spawnBRadius < 0.0D) {
            problems.add("出生范围半径不能为负");
        }
        if (this.spawnARadius > 0.0D
                && (this.spawnAX - this.spawnARadius < minX() || this.spawnAX + this.spawnARadius > maxX()
                || this.spawnAY - this.spawnARadius < minY() || this.spawnAY + this.spawnARadius > maxY())) {
            problems.add("蓝方出生范围超出海域");
        }
        if (this.spawnBRadius > 0.0D
                && (this.spawnBX - this.spawnBRadius < minX() || this.spawnBX + this.spawnBRadius > maxX()
                || this.spawnBY - this.spawnBRadius < minY() || this.spawnBY + this.spawnBRadius > maxY())) {
            problems.add("红方出生范围超出海域");
        }
        if (MapGeometry.isPointInAnyIsland(this, this.spawnAX, this.spawnAY)) {
            problems.add("蓝方出生点落在岛屿内部");
        }
        if (MapGeometry.isPointInAnyIsland(this, this.spawnBX, this.spawnBY)) {
            problems.add("红方出生点落在岛屿内部");
        }
        for (IslandData island : getIslands()) {
            if (!island.isValid()) {
                problems.add("岛屿 " + island.getId() + " 顶点少于 3 个");
            }
        }
        return problems;
    }

    @Override
    public String toString() {
        return "MapConfig{" + this.id + ", " + this.name + ", size=" + this.worldSize
                + ", islands=" + getIslands().size() + "}";
    }
}
