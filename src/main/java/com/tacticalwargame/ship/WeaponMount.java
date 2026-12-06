package com.tacticalwargame.ship;

/** 型号上的一个武器挂载：武器 id + 座数 + 可选齐射覆盖。 */
public class WeaponMount {

    private String id = "";
    private int mounts = 1;
    private int salvo = 0;   // 0 = 使用 weapons.json 的 salvoCount

    public WeaponMount() {
    }

    public WeaponMount(String id, int mounts, int salvo) {
        this.id = id;
        this.mounts = mounts;
        this.salvo = salvo;
    }

    public String getId() {
        return this.id == null ? "" : this.id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public int getMounts() {
        return Math.max(1, this.mounts);
    }

    public void setMounts(int mounts) {
        this.mounts = mounts;
    }

    public int getSalvo() {
        return this.salvo;
    }

    public void setSalvo(int salvo) {
        this.salvo = salvo;
    }
}
