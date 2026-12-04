package com.tacticalwargame.client;

/**
 * 客户端 UI 实验开关（V3.0 MCEF 灰度）。
 *
 * <p>默认 true，优先打开 MCEF 版配兵界面；没有 MCEF 类时自动回退到 {@code FleetSelectScreen}。
 * 由于 MCEF 版类只在 {@code -Pmcef} 构建里存在，打开逻辑用反射，缺失时自动回退。</p>
 */
public final class McefUiConfig {

    private static boolean useMcefUI =
            Boolean.parseBoolean(System.getProperty("tacticalwargame.useMcefUI", "true"));

    private McefUiConfig() {
    }

    public static boolean isUseMcefUI() {
        return useMcefUI;
    }

    public static void setUseMcefUI(boolean value) {
        useMcefUI = value;
    }
}
