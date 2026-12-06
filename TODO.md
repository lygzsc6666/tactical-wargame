# 战术兵棋 · TODO

> 当前版本：`v0.64.1`（2026-12-06）
> 用途：压缩上下文后继续工作的检查清单。完成一项就勾掉。

---

## 一、进行中 / 下一步优先

- [ ] **迷雾收尾**
  - [ ] 残影：目标脱离探测后保留最后位置 8 秒左右，淡出
  - [ ] 开火暴露：开火后 3 秒强制被探测
  - [ ] 低级别字段裁剪：UNKNOWN/DOT 的同步包不携带 hp / classId
  - [ ] 雷达档位：`RADAR` 常量已有，`DetectionService` 目前从不返回 1
- [ ] **水侦完善**
  - [ ] 海图绘制航线/盘旋圈，而不只是一个三角图标
  - [ ] 多架同时在场时区分编号
  - [ ] 燃油低于 30 秒时图标变红或提示
- [ ] **防空 / 击落**
  - [ ] `ReconPlane.shootDown()` 已有接口，缺触发条件
  - [ ] 舰船防空炮属性、飞机血量、被击落提示

## 二、国家与数据

- [ ] USN 独立舰船数据（`assets/tactical_wargame/defaults/ships_usn.json`）
- [ ] KMS 独立舰船数据（`ships_kms.json`）
- [ ] 三国舰名、属性、武器差异化（现在除日本外都是克隆）
- [ ] 美国战列舰视距 32000 / 夜 16000 需写进 USN 的 classes

## 三、武器与伤害

- [ ] 弹种：AP / HE，穿深与伤害区分
- [ ] 近失弹水柱反馈（当前未命中只有 miss）
- [ ] 鱼雷尾迹
- [ ] 副炮 / 防空炮 / 深水炸弹
- [ ] 损伤模型：起火、进水、减速、殉爆
- [ ] 弹药库位置与命中判定（可选）

## 四、任务与 AI

- [ ] 任务 AI 会还击（目前只直线航行）
- [ ] 运输船到达终点判定（现在只有全沉/时间到）
- [ ] 触发式增援（进入区域刷船）
- [ ] 多阶段任务目标
- [ ] 空母支援（`carrierSupport` 字段已有，无逻辑）

## 五、界面与体验

- [ ] 战斗结算 Web 化（现在还是 Java `BattleResultScreen`）
- [ ] 音效（开火 / 命中 / 沉没 / 飞机）
- [ ] 水侦航线可视化
- [ ] 战斗中显示任务进度（运输船剩余等，已部分有）
- [ ] 配兵界面显示舰船详情（速度、视距、武器）

## 六、联机与稳定性

- [ ] 第二局状态残留的最终确认（已加 `resetBattle` + 全局船 id + 实例清理，需实测）
- [ ] 多人不同步问题复查（曾出现双方岛屿/舰船不一致）
- [ ] MCEF 白屏兜底（创建失败自动回退 Java 界面）
- [ ] 战斗结束清理：`BattleManager` / `SessionManager` 是否要立即 remove

## 七、WarTech Research 联动

- [ ] 已实现：胜负奖励研发点/银狮，数值在 `config/tactical_wargame/wartech_rewards.json`
- [ ] 加 `/tacticalwargame reloadrewards` 热重载
- [ ] 研究解锁舰船/武器（用 `ResearchData.isUnlocked`）
- [ ] 用它的电脑方块作为战术海图入口
- [ ] 注意：WarTech 闭源（All Rights Reserved），只能反射调用公开静态方法

## 八、工具

- [ ] `ship_editor_v2.html`：型号航速已支持；可加“从 jar 默认载入”
- [ ] 武器编辑器：距离→命中率估算
- [ ] 地图编辑器：飞机航线预设点
- [ ] 旧 `ship_editor.html` 标注 legacy

## 九、发布相关

- [ ] 版本号与 README 同步（当前 README 已补 0.63.x 章节）
- [ ] GitHub Release 附件命名统一 `tactical_wargame-<ver>-mcef.jar`
- [ ] D 盘备份（最新 `tactical_wargame_v0.63.1_backup.zip`，0.64.x 尚未备份）
- [ ] 整理工作区根目录旧 jar（已归档到 `D:\TacticalWargame_Backups\jar_archive`）

---

## 设计约定（不要违反）

1. **散布**：`weapons.json` 的 `dispersion` 是零距离基础半径，所有散布计算从它出发；`实际 = 基础 × (1 + 距离/射程)`。
2. **武备归型号**：`weapons: [{id, mounts, salvo}]`；`ammo` 是单门备弹，全舰 = `ammo × mounts`；开火按实际发射数扣。
3. **国家基础数据写 jar**：`NationDefaults`；JSON 只覆盖 `models`（和可选 `classes`）。
4. **舰级不管齐射**：`salvoCount` 仅旧配置兜底，运行时不主导。
5. **船 id 全局递增**：避免跨局重复。
6. **客户端新局重置**：`window.resetBattle()` 在每次下发地形前调用。
7. **天气**：战斗期间每 20 tick 压制为晴天。
8. **闭源模组联动**：一律反射 + 软依赖，不编译依赖。

---

## 已知问题

- 水侦图标只是一个三角，没有航线和盘旋圈
- 战斗结算仍是 Java 界面
- 迷雾低级别仍携带血量/舰种字段
- 雷达档未实现（岛屿遮挡对所有探测生效）
- USN/KMS 只是日本数据的克隆（modelId 加前缀）
- 第二局问题需多人实测确认是否彻底修复

---

## 快速入口

```
构建：gradle build -Pmcef
安装：复制 build/libs/tactical_wargame-x.y.z.jar 到实例 mods，改名 -mcef
调试：/tacticalwargame debug
配置：config/tactical_wargame/{weapons,ships,maps,wartech_rewards.json}
工具：tools/{map-editor,weapons_editor,ship_editor,ship_editor_v2}.html
```
