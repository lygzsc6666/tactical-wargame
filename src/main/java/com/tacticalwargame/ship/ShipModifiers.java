package com.tacticalwargame.ship;

/**
 * 国家修正倍率。
 *
 * <p><b>语义约定：所有倍率都乘在“自己的属性”上，越大越强，不存在除法，不存在“越大越隐蔽”的反向含义。</b>
 * 例如 nightVisionMul = 1.2 表示夜间目视距离 × 1.2（看得更远），而不是“更难被看见”。</p>
 */
public class ShipModifiers {

    private double torpedoRangeMul = 1.0D;
    private double radarRangeMul = 1.0D;
    private double nightVisionMul = 1.0D;
    private double mainGunRangeMul = 1.0D;

    public double getTorpedoRangeMul() {
        return this.torpedoRangeMul;
    }

    public void setTorpedoRangeMul(double torpedoRangeMul) {
        this.torpedoRangeMul = torpedoRangeMul;
    }

    public double getRadarRangeMul() {
        return this.radarRangeMul;
    }

    public void setRadarRangeMul(double radarRangeMul) {
        this.radarRangeMul = radarRangeMul;
    }

    /** 夜间目视倍率：越大，夜间目视发现距离越远。 */
    public double getNightVisionMul() {
        return this.nightVisionMul;
    }

    public void setNightVisionMul(double nightVisionMul) {
        this.nightVisionMul = nightVisionMul;
    }

    /** 主炮射程倍率：越大，主炮射程越远。 */
    public double getMainGunRangeMul() {
        return this.mainGunRangeMul;
    }

    public void setMainGunRangeMul(double mainGunRangeMul) {
        this.mainGunRangeMul = mainGunRangeMul;
    }
}
