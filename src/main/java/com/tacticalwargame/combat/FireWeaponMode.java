package com.tacticalwargame.combat;

/** 开火模式：自动（服务端算提前量 + 惩罚散布）/ 手动（玩家自己算提前量 + 高精度）。 */
public enum FireWeaponMode {

    AUTO("auto"),
    MANUAL("manual");

    private final String id;

    FireWeaponMode(String id) {
        this.id = id;
    }

    public String getId() {
        return this.id;
    }

    public static FireWeaponMode byId(String id) {
        return "manual".equalsIgnoreCase(id) ? MANUAL : AUTO;
    }
}
