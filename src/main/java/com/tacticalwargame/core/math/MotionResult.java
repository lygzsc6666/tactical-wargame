package com.tacticalwargame.core.math;

/**
 * 一次物理步进的结果（纯数据）。
 *
 * @param newPose    新的位置 / 航向 / 速度
 * @param isGrounded 是否因为地形阻挡而搁浅（此时 newPose 停在原地、速度 0）
 */
public record MotionResult(SimplePose newPose, boolean isGrounded) {
}
