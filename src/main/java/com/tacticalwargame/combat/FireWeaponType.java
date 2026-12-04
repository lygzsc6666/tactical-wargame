package com.tacticalwargame.combat;

/** 武器类型。 */
public enum FireWeaponType {

    MAIN_GUN("main_gun", "主炮"),
    TORPEDO("torpedo", "鱼雷");

    private final String id;
    private final String displayName;

    FireWeaponType(String id, String displayName) {
        this.id = id;
        this.displayName = displayName;
    }

    public String getId() {
        return this.id;
    }

    public String getDisplayName() {
        return this.displayName;
    }

    public static FireWeaponType byId(String id) {
        for (FireWeaponType type : values()) {
            if (type.id.equals(id)) {
                return type;
            }
        }
        return MAIN_GUN;
    }
}
