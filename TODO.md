# 待办

> 只记“还没做的”。做完打勾，过一个版本归档。

## 已完成（0.72.x ~ 0.73.0）

- [x] WarTech 战果奖励（研发点/银狮，`wartech_rewards.json` 可配置）
- [x] 残影：脱离探测后保留 8 秒
- [x] 开火暴露：视野外开火显示大致区域
- [x] 低可见度目标字段裁剪（无舰种/血量）
- [x] 舰名标签（舰种+舰名，避让、小缩放隐藏）
- [x] 航迹线（15 秒渐隐）
- [x] 海图配色提亮 + 小窗口紧凑 UI
- [x] 自由指定旗舰
- [x] 单纵跟舰链：300 米距离保持、依次转、自适应调速
- [x] 行进间列阵不再停车；编队完成允许开火
- [x] 修复旧编队叠加导致的队形错乱
- [x] 水动力离线原型工具 `tools/hydrodynamics.html`
- [x] 外弹道解算器 `Ballistics.java`（RK4、落角、仰角）
- [x] 弹道表接入开火/提前量，真实弹重/弹种数据，未命中分档，跨射判定
## 迷雾

- [ ] 残影时长/透明度做成可调（现在是 8 秒线性淡出）
- [ ] 开火暴露的圈半径可调（现在 1800 m）
- [ ] 雷达档：`RADAR` 常量有，`DetectionService` 从不返回 1
- [ ] 岛屿是否遮挡雷达，待定

## 水侦

- [ ] 海图绘制航线/盘旋圈（现在只有三角图标）
- [ ] 多架同时在场时编号区分
- [ ] 燃油低于 30 秒时图标变红或提示

## 防空 / 击落

- [ ] 防空炮属性与触发条件
- [ ] 飞机血量、被击落提示
- [ ] `ReconPlane.shootDown()` 接入

## 国家与数据

- [ ] `ships_usn.json`（美国独立数据）
- [ ] `ships_kms.json`（德国独立数据）
- [ ] 三国舰名/属性/武器差异化
- [ ] 美军战列视距 32000 / 夜 16000

## 武器与伤害

- [ ] AP / HE 弹种
- [ ] 近失弹水柱
- [ ] 鱼雷尾迹
- [ ] 副炮 / 防空炮 / 深水炸弹
- [ ] 起火 / 进水 / 减速
- [ ] 弹药库与殉爆（可选）

## 任务与 AI

- [ ] 任务 AI 会还击（现在只直线航行）
- [ ] 运输船到达终点判定
- [ ] 触发式增援
- [ ] 多阶段任务目标
- [ ] 空母支援（`carrierSupport` 字段已有，无逻辑）

## 界面与体验

- [ ] 战斗结算 Web 化（现在还是 Java 界面）
- [ ] 音效
- [ ] 配兵界面显示舰船详情（速度/视距/武器）
- [ ] 战斗结算显示 WarTech 奖励明细

## 联机与稳定性

- [ ] 第二局状态残留最终确认（已加清理，需多人实测）
- [ ] 多人不同步复查
- [ ] MCEF 白屏兜底（创建失败回退 Java 界面）
- [ ] 战斗结束是否立即 remove 实例/会话

## WarTech 联动

- [ ] `/tacticalwargame reloadrewards` 热重载
- [ ] 用 `ResearchData.isUnlocked` 解锁舰船/武器
- [ ] 用它的电脑方块作为战术海图入口
- [ ] 奖励数值配置确认（`wartech_rewards.json` 默认 0）

## 工具

- [ ] v2 编辑器：从 jar 默认一键载入
- [ ] 武器编辑器：距离→命中率估算
- [ ] 地图编辑器：水侦航线预设点
- [ ] 旧 `ship_editor.html` 标 legacy

## 发布

- [x] `0.64.x ~ 0.73.x` 已发 Release（0.72.13 机动与列阵（一）；0.73.35 弹道更新）
- [ ] D 盘备份：最新源码为 0.66.0，jar 已归档到 `D:\TacticalWargame_Backups\jar_archive`
- [ ] GitHub Release 附件命名统一
- [ ] README 补 0.64~0.72 的改动（WarTech 联动、残影、开火暴露、编队、水动力工具）

## 对标 Naval-Combat-1894-1918（只借功能，不做 3D）

### P1 射击深度

- [ ] 仰角/落角：平射 vs 高抛，影响甲板/舷侧命中
- [ ] 水平穿深 / 垂直穿深分开计算
- [ ] 火控状态机：测距中 → 夹叉 → 有效射
- [ ] 单炮塔独立装填/射界（现在只按整类武器）
- [ ] 齐射散布图案（现在纯随机圆）

### P2 损伤深度

- [ ] 模块化：动力 / 炮塔 / 舵 / 弹药库
- [ ] 起火：持续掉血 + 暴露位置
- [ ] 进水：减速/倾覆
- [ ] 殉爆：弹药库被击穿

### P3 指挥深度

- [ ] 条令：齐射 / 独立射击 / 鱼雷突击
- [ ] 火力分配算法（参考它的 WeaponTargetAssignmentSolver）
- [ ] 航路避障（现在直走会撞岛）
- [ ] 自动布阵（AutoDeployment）

### P4 信息深度

- [ ] 舰史/战报详情（参考 ShipHistoryBuilder）
- [ ] 射程圈 / 接触标记
- [ ] 武器状态面板（单炮塔余弹、射界）
- [ ] 鱼雷射界评估（TorpedoFireEvaluation）

### 明确不做

- [ ] 3D 舰船/海面/电影镜头（与 MC 宿主冲突，另立项目再做）
## 参考项目

- 仓库：https://github.com/yiyuezhuo/Naval-Combat-1894-1918
- 试玩：https://yiyuezhuo.itch.io/naval-combat-1894-1918
- 协议：MIT（可读、可学、可移植算法，保留版权声明）
- 技术栈：Unity / C#
- 本地只读副本：`_build/refs/naval-combat`
- 前作：https://github.com/yiyuezhuo/Late-Qing-Naval-Combat-Demo

### 值得移植到 Java 的模块（按性价比）

- [ ] `WeaponTargetAssignmentSolver`：火力分配，纯算法，易移植
- [ ] `TorpedoFireEvaluation` / `TorpedoFirePolicy`：鱼雷射界与发射决策
- [ ] `AutoDeployment`：自动布阵
- [ ] `LowLevelCoursePlanner` + `ObstacleAvoidChecker`：航路避障
- [ ] `VisualContacts`：接触/情报模型，可对照我们的迷雾
- [ ] `DamageEffects` / `UnitModule`：模块化损伤
- [ ] `ExternalBallistics` / `TerminalBallistics`：弹道与穿深
- [ ] `FacehardCalculator`：装甲穿透（计算量大，先做简化版）
- [ ] `Doctrine`：条令系统

### 移植注意

- C# → Java 要重写，不能直接复用代码
- Unity 的 Vector2/时间步要换成我们的 2D 坐标与 20Hz tick
- MIT 只要求保留版权声明；算法思想不受限
## 水动力原型（tools/hydrodynamics.html，未接入游戏）

- [ ] “按舰级估算”按钮：输入舰级+排水量（可选马力）→ 估算 L/B/T/湿表面积/最大速度
- [ ] 艏形阻力乘数：直首 / 飞剪艏 / 球鼻艏 / 大西洋艏（按 Fn 分档）
- [ ] 尾形阻力乘数：方尾 / 巡洋舰尾 / 椭圆尾
- [ ] 以岛风 3048t / 75000hp / 40.9kn 校准基准兴波系数
- [ ] 数据来源标记：real / estimated / fictional
- [ ] 校准满意后再决定是否接入 ShipStats（功率→最大速度）
- [ ] 接入前保留街机模式开关
## 穿甲与弹道深度（以后要做）

- [ ] 简化 Facehard：舷侧/甲板双穿深
      现状：`CombatMath.penetrationDamage` 只有四档阶梯，只看口径和目标装甲值
      目标：区分垂直穿深与水平穿深；甲板穿深按落角余弦衰减；大角度命中判定跳弹
      验收：同等口径下，远距离落角大时能打穿甲板、打不穿舷侧；跳弹有单独提示
      涉及：CombatMath、BattleInstance.resolveImpact、weapons.json（弹重/初速）

- [ ] 外弹道升级：落角与存速
      现状：闭式阻力时间公式，只有飞行时间，没有落角/落速
      目标：2D + 高度积分（RK4，dt≈0.02s），输出落角、落速、飞行时间
      验收：同一门炮在不同距离的落角随距离增加，远距离能触发甲板穿透
      涉及：新增 Ballistics 类、ShellProjectile、CombatMath

- [ ] 内弹道：仰角解算
      现状：无，直接按目标距离计算
      目标：扫描+二分求仰角，区分平射/高抛
      验收：不同距离下炮口仰角合理，最大射程有上限
      涉及：Ballistics、WeaponProfile

- [ ] 完整 Facehard（可选，最后）
      现状：无
      目标：按弹种/着角/装甲类型（表面硬化/均质）计算穿透
      验收：同口径 AP 打硬化装甲与均质装甲结果不同
      涉及：新增 FacehardCalculator、ShipClass 装甲分区数据
## 半简化穿甲模型（设计已定，待实现）

- [ ] 装甲分区 + 落角/着速判定
      现状：`CombatMath.penetrationDamage` 只有一个 armor 值，四档阶梯伤害，无部位/角度
      目标：
        1) `ShipStats.armor` 拆成 belt / deck / turret / ct 四项（mm）
        2) `weapons.json` 每门炮加 shell: mass(kg)、muzzle(m/s)、type(AP/HE)
        3) 命中按角度判定部位：舷侧 / 甲板 / 炮塔
        4) 等效厚度：舷侧 belt/cos(横向角)，甲板 deck/cos(落角)
        5) 穿透 `pen = k × sqrt(mass × v² / caliber^1.5)`
           pen ≥ 等效厚度 → 穿透
           pen ≥ 0.7×等效厚度 → 半穿透
           否则 → 不穿
        6) AP 入射角 > 60° → 概率跳弹
      伤害：
        穿透 → 模块伤害 + 起火/进水概率
        半穿 → 50% 伤害，无附加
        不穿 → 少量 HE 结构伤害
        跳弹 → 无伤害，战报提示
      验收：
        - 同等口径下，远距离落角大时能穿甲板、穿不了舷侧
        - 高雄舷侧被金刚击穿，大和舷侧不被击穿
        - 战报出现「击穿 / 半穿 / 未穿 / 跳弹」
      涉及：ShipStats、ShipClassDef、weapons.json、CombatMath、BattleInstance.resolveImpact、战报 UI

- [ ] 穿甲参数校准
      现状：无 shell 质量/初速数据
      目标：先给现有 11 种武器填合理质量与初速；k 校准到上述验收
      验收：三个代表组合（金刚→高雄、金刚→大和、驱逐炮→驱逐）结果符合预期
      涉及：weapons.json、CombatMath

- [ ] 命中部位与提示
      现状：命中只有 hit/miss 与伤害数字
      目标：战报/飘字显示「命中舷侧，击穿」「命中甲板，跳弹」
      验收：不同角度命中时提示不同
      涉及：S2C_ShellImpactPacket、ClientPacketHandlers、tactical_map.html

### 明确不做（此阶段）

- 完整 Facehard（表面硬化/均质区分、弹种细分）
- 装甲盒倾斜角逐段计算
- 每发弹的剩余动能后效
## 状态栏升级（对标参考项目的右侧指挥面板）

- [ ] 全船状态栏 → 可展开的分组指挥面板（预留接口已开始）
      现状：左侧常驻列表，只有 名字/HP/速度/航向/主炮冷却/弹药，点击选中
      目标：
        1) 数据层预留分组字段：损伤（动力/锅炉/舵/弹药库）、武器（逐门：座数/射界/装填/弹药/目标）、鱼雷（管数/在装填）
        2) 前端按 section 渲染，支持折叠/展开，不写死在列表里
        3) 选中单船时，详情区可切换「概览 / 损伤 / 武器 / 鱼雷」标签
        4) 数据结构用 map，避免以后加模块改界面
      验收：
        - 现有列表功能不退化
        - 新增一个分组时只加数据 + 一个渲染函数即可显示
        - 面板宽度可配置（窄列表 / 宽详情两种模式）
      涉及：ShipSnapshot、TacticalMapWebScreen.pushWorld、tactical_map.html（roster + panel）
- [ ] 进水改为按储备浮力（吨/排水量）扣减，浮力条显示百分比但底层是实际储备浮力；抗沉性影响进水速度；防雷鼓包影响鱼雷进水。
