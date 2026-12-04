package com.tacticalwargame.core.math;

import java.util.ArrayList;
import java.util.List;

/**
 * 阵型数学（纯 Java，无任何 MC / 实体依赖）。
 *
 * <p>坐标约定：heading 0° = 正北 = -Y，90° = 正东 = +X；前进向量 (sin r, -cos r)。
 * 五套阵型公式都只依赖 {@link Math}。</p>
 */
public final class FormationMath {

    public static final double DEFAULT_SPACING = 500.0D;

    /** 阵型 id（与 FormationType 的 id 一致，core 层不反依赖 domain 枚举）。 */
    public static final String LINE_AHEAD = "line_ahead";
    public static final String DOUBLE_LINE = "double_line";
    public static final String RING = "ring";
    public static final String ECHELON = "echelon";
    public static final String LINE_ABREAST = "line_abreast";

    private FormationMath() {
    }

    /** 计算 count 个阵位的世界坐标（第 0 个是旗舰位）。 */
    public static List<SimplePoint> compute(String formationId, int count,
                                            double centerX, double centerY,
                                            double heading, double spacing) {
        List<SimplePoint> targets = new ArrayList<>(Math.max(0, count));
        if (formationId == null || count <= 0) {
            return targets;
        }
        double sp = spacing <= 0.0D ? DEFAULT_SPACING : spacing;
        double r = Math.toRadians(heading);

        for (int i = 0; i < count; i++) {
            double x;
            double y;
            switch (formationId) {
                case LINE_AHEAD -> {
                    x = centerX + i * sp * Math.sin(r);
                    y = centerY + i * sp * Math.cos(r);
                }
                case DOUBLE_LINE -> {
                    int col = i % 2;
                    int row = i / 2;
                    double offsetX = (col == 0 ? -1.0D : 1.0D) * (sp * 0.75D);
                    double offsetY = row * sp;
                    x = centerX + offsetX * Math.cos(r) + offsetY * Math.sin(r);
                    y = centerY - offsetX * Math.sin(r) + offsetY * Math.cos(r);
                }
                case RING -> {
                    double radius = Math.max(1500.0D, count * 300.0D);
                    double ring = Math.toRadians(heading + i * (360.0D / count));
                    x = centerX + radius * Math.sin(ring);
                    y = centerY + radius * Math.cos(ring);
                }
                case ECHELON -> {
                    double diagonal = Math.toRadians(heading + 45.0D);
                    x = centerX + i * sp * Math.sin(diagonal);
                    y = centerY - i * sp * Math.cos(diagonal);
                }
                case LINE_ABREAST -> {
                    x = centerX + i * sp * Math.cos(r);
                    y = centerY - i * sp * Math.sin(r);
                }
                default -> throw new IllegalStateException("未知阵型 " + formationId);
            }
            targets.add(new SimplePoint(x, y));
        }
        return targets;
    }

    /** 旗舰 + 相对偏移 → 世界坐标。offsetRight 向右为正，offsetBehind 向后为正。 */
    public static SimplePoint toWorld(SimplePose flagship, double offsetRight, double offsetBehind) {
        double rad = Math.toRadians(flagship.heading());
        double cos = Math.cos(rad);
        double sin = Math.sin(rad);
        return new SimplePoint(
                flagship.x() + offsetRight * cos - offsetBehind * sin,
                flagship.y() + offsetRight * sin + offsetBehind * cos);
    }

    /** 世界坐标 → 相对旗舰的本地偏移 (right, behind)。 */
    public static SimplePoint localOffset(SimplePose flagship, SimplePoint target) {
        double rad = Math.toRadians(flagship.heading());
        double cos = Math.cos(rad);
        double sin = Math.sin(rad);
        double dx = target.x() - flagship.x();
        double dy = target.y() - flagship.y();
        return new SimplePoint(dx * cos + dy * sin, -dx * sin + dy * cos);
    }

    /** 由位移向量反推航向（0 = 北 / -Y）。 */
    public static double headingFromVector(double dx, double dy) {
        return Math.toDegrees(Math.atan2(dx, -dy));
    }

    /** 平均航向：按单位向量平均，避免 359°/1° 直接平均出错。 */
    public static double averageHeading(List<SimplePose> poses) {
        if (poses == null || poses.isEmpty()) {
            return 0.0D;
        }
        double vx = 0.0D;
        double vy = 0.0D;
        for (SimplePose pose : poses) {
            vx += pose.forwardX();
            vy += pose.forwardY();
        }
        return headingFromVector(vx, vy);
    }

    /** 位置平均（阵型预览用）。 */
    public static SimplePoint centerOf(List<SimplePose> poses) {
        if (poses == null || poses.isEmpty()) {
            return new SimplePoint(0.0D, 0.0D);
        }
        double sx = 0.0D;
        double sy = 0.0D;
        for (SimplePose pose : poses) {
            sx += pose.x();
            sy += pose.y();
        }
        return new SimplePoint(sx / poses.size(), sy / poses.size());
    }
}
