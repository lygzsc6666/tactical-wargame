package com.tacticalwargame.combat;

/** AUTO 模式的目标分配策略。 */
public enum FireStrategy {

    LEAST_HP("least_hp", "优先集火低血量"),
    HIGH_THREAT("high_threat", "优先打击高威胁"),
    NEAREST("nearest", "优先近战");

    private final String id;
    private final String displayName;

    FireStrategy(String id, String displayName) {
        this.id = id;
        this.displayName = displayName;
    }

    public String getId() {
        return this.id;
    }

    public String getDisplayName() {
        return this.displayName;
    }

    public static FireStrategy byId(String id) {
        for (FireStrategy strategy : values()) {
            if (strategy.id.equalsIgnoreCase(id)) {
                return strategy;
            }
        }
        return NEAREST;
    }
}
