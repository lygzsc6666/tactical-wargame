# 项目笔记

> 约定、已知问题、常用路径。待办见 `TODO.md`。

## 设计约定（不要违反）

1. **散布**：`weapons.json` 的 `dispersion` 是零距离基础半径，所有散布计算从它出发；`实际 = 基础 × (1 + 距离/射程)`。手动/自动共用同一套。
2. **武备归型号**：`weapons: [{id, mounts, salvo}]`；`ammo` 是单门备弹，全舰 = `ammo × mounts`；开火按实际发射数扣。
3. **国家基础数据写 jar**：`NationDefaults`；JSON 只覆盖 `models`（可选 `classes`）。
4. **舰级不管齐射**：`salvoCount` 仅旧配置兜底。
5. **船 id 全局递增**：避免跨局重复。
6. **新局重置**：客户端 `window.resetBattle()` 在每次下发地形前调用。
7. **天气**：战斗期间每 20 tick 压制为晴天。
8. **闭源联动**：一律反射 + 软依赖，不编译依赖。

## 已知问题

- 水侦图标只有三角，没有航线/盘旋圈
- 战斗结算仍是 Java 界面
- 雷达档未实现（岛屿遮挡对所有探测生效）
- USN/KMS 只是日本数据克隆（modelId 加前缀）
- 第二局问题需多人实测确认
- 开火暴露圈半径固定 1800 m

## 快速入口

```
构建：gradle build -Pmcef
安装：build/libs/tactical_wargame-x.y.z.jar → mods，改名 -mcef
调试：/tacticalwargame debug
配置：config/tactical_wargame/{weapons,ships,maps,wartech_rewards.json}
工具：tools/{map-editor,weapons_editor,ship_editor,ship_editor_v2}.html
```

## WarTech API（反射调用）

```java
ResearchData.addPoints(Player, int)
ResearchData.addSilver(Player, int)
ResearchData.points(Player) / silver(Player)
ResearchData.isUnlocked(Player, String)
```

闭源（All Rights Reserved），只能通过反射调公开静态方法。

## 版本记录

- `0.72.x`「机动与列阵（一）」：单纵跟舰链、依次转、行进间列阵、自适应调速、旗舰指定、编队就绪开火；水动力离线原型工具。已封版。
- `0.74.x`「命中、穿甲与毁伤」：命中判定、穿甲表、装甲分区、模块毁伤、成员/浮力/漏水、起火与损管、弹药库殉爆概率、带弹量配兵、炮塔逐座生效、鱼雷定深/发射管/隐蔽度/内构爆炸、掩蔽与可见性、上层建筑轮廓。**0.74.138 已封版。**
- `0.73.x`「弹道更新」：外弹道解算器（RK4、落角/落速）、弹道表接入开火与提前量、真实弹重/弹种数据、未命中分档与跨射判定。穿甲留到 0.74。