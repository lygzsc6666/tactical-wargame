package com.tacticalwargame.ship;

import com.tacticalwargame.core.math.FormationMath;
import com.tacticalwargame.core.math.SimplePoint;
import com.tacticalwargame.core.math.SimplePose;

import java.util.ArrayList;
import java.util.List;

/**
 * 阵型门面（纯 Java）。
 *
 * <p>真正的公式在 {@link FormationMath}（core.math，零 MC 依赖）；
 * 本类只做「阵型枚举 → id」的翻译与「相对偏移 ↔ 世界坐标」的换算，
 * 不持有、也不接收任何 Ship 实体。</p>
 */
public final class FormationUtil {

    public static final double DEFAULT_SPACING = FormationMath.DEFAULT_SPACING;

    private FormationUtil() {
    }

    /** 以 (centerX, centerY, heading) 为基准，计算 count 个阵位的世界坐标。 */
    public static List<SimplePoint> compute(FormationType type, int count,
                                            double centerX, double centerY,
                                            double heading, double spacing) {
        return FormationMath.compute(formationId(type), count, centerX, centerY, heading, spacing);
    }

    /**
     * 以 poses.get(flagshipIndex) 为旗舰，为每艘船分配阵位。
     *
     * @return 与 poses 同序的世界坐标列表
     */
    public static List<SimplePoint> assign(FormationType type, List<SimplePose> poses,
                                           int flagshipIndex, double spacing) {
        List<SimplePoint> out = new ArrayList<>();
        if (poses == null || poses.isEmpty()) {
            return out;
        }
        int flagIndex = (flagshipIndex < 0 || flagshipIndex >= poses.size()) ? 0 : flagshipIndex;
        SimplePose flagship = poses.get(flagIndex);
        List<SimplePoint> slots = compute(type, poses.size(), flagship.x(), flagship.y(),
                flagship.heading(), spacing);

        List<Integer> remaining = new ArrayList<>();
        for (int i = 0; i < poses.size(); i++) {
            if (i != flagIndex) {
                remaining.add(i);
            }
        }
        // 结果按原顺序填充：旗舰拿 0 号位，其余贪心配对最近阵位
        SimplePoint[] result = new SimplePoint[poses.size()];
        List<SimplePoint> free = new ArrayList<>(slots);
        if (!free.isEmpty()) {
            result[flagIndex] = free.remove(0);
        }
        while (!free.isEmpty() && !remaining.isEmpty()) {
            int bestIndex = -1;
            int bestSlot = -1;
            double bestDist = Double.MAX_VALUE;
            for (int index : remaining) {
                SimplePose pose = poses.get(index);
                for (int s = 0; s < free.size(); s++) {
                    SimplePoint slot = free.get(s);
                    double d = Math.hypot(pose.x() - slot.x(), pose.y() - slot.y());
                    if (d < bestDist) {
                        bestDist = d;
                        bestIndex = index;
                        bestSlot = s;
                    }
                }
            }
            if (bestIndex < 0) {
                break;
            }
            result[bestIndex] = free.remove(bestSlot);
            remaining.remove(Integer.valueOf(bestIndex));
        }
        for (SimplePoint point : result) {
            out.add(point);
        }
        return out;
    }

    /** 旗舰 + 相对偏移 → 世界坐标。 */
    public static SimplePoint toWorld(SimplePose flagship, double offsetRight, double offsetBehind) {
        return FormationMath.toWorld(flagship, offsetRight, offsetBehind);
    }

    /** 世界坐标 → 相对旗舰的本地偏移（x=右, y=后）。 */
    public static SimplePoint localOffset(SimplePose flagship, SimplePoint target) {
        return FormationMath.localOffset(flagship, target);
    }

    public static SimplePoint centerOf(List<SimplePose> poses) {
        return FormationMath.centerOf(poses);
    }

    public static double averageHeading(List<SimplePose> poses) {
        return FormationMath.averageHeading(poses);
    }

    public static double headingFromVector(double dx, double dy) {
        return FormationMath.headingFromVector(dx, dy);
    }

    private static String formationId(FormationType type) {
        return type == null ? FormationMath.LINE_AHEAD : type.getId();
    }
}
