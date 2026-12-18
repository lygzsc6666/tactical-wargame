# 战术兵棋推演 (tactical_wargame) · v0.74.138

Minecraft **1.20.1 / Forge 47.x** 的联机海战兵棋。

| 阶段 | 内容 |
|---|---|
| 一 · 大厅 | 对战台 → 模式选择 → 海战大厅 → 定向挑战 |
| 二 · 地图 | HTML 地图工具（手绘 + 图片识别 + 出生范围 + 昼夜 + 胜利条件 + AI 船）→ `MapRegistry` |
| 三 · 准备 | 选图一致性 → JSON 舰船目录 → 两段式就绪 |
| 四 · 演算 | 摄像机 / 军标 / 小地图 / 操舵 / 服务端 tick / 搁浅 / 昼夜探测 |
| 五 · 战术 | **五种舰队阵型** + **选目标开火与真实弹道** |
| 六 · 国家 | 配兵前选国（IJN / USN / KMS），锁定本局国籍 |
| 七 · 侦察 | 水上侦察机：巡逻 10 km 全信息 / 高空 30 km 仅红叉 |
| 八 · 任务 | 护送 / 拦截 / 限时，地图自带 AI 运输船与护航 |













## 安装（必读）

**必须同时安装 MCEF 依赖，否则只有旧版 Java 回退界面（功能不全）。**

1. 客户端：**Minecraft 1.20.1 + Forge 47.x**（实测 47.4.26），Java 17。
2. 从 [Release v0.74.138](https://github.com/lygzsc6666/tactical-wargame/releases/tag/v0.74.138) 下载两个文件并都放进实例的 `mods/`：
   - `tactical_wargame-0.74.138-mcef.jar`（本模组）
   - `mcef-forge-2.1.6-1.20.1.jar`（必需依赖）
3. 首次启动联网：MCEF 会自动下载 CEF/Chromium 原生库（约 250 MB）到 `mods/mcef-libraries/`；下载源 `https://mcef-download.cinemamod.com`。
4. Windows 10/11 与 Linux（glibc ≥ 2.31，x86_64/arm64）均支持；Linux 上同样需要两个 jar。
5. 如果 MCEF 初始化失败：在游戏里执行 `/mcefui` 可切回旧版 Java 界面（但没有带弹量选择、动态鱼雷面板、起火 UI 等新功能）。网络不对或 MCEF 初始化失败时，MCEF 浏览器界面无法正常使用。

MCEF jar 也随仓库提供在 `libs/mcef/mcef-forge-2.1.6-1.20.1.jar`，源码构建 `gradle build -Pmcef` 可直接使用。
## 最新版本：0.74.x「命中、穿甲与毁伤」封版（0.74.138）

> 下面 `0.63.x` 及更早的章节为历史记录；当前版本功能以本节为准。

### 命中 / 装甲 / 穿甲
- 沿炮口到落水点采样求入舰点，区分落点/入舰点、飞越、甲板命中、舷侧命中
- 每型舰有分段装甲带（`beltZones`）、主带、上层带、装甲盒、舰艏艉端带和独立**弹药库装甲区** `magazineArmorZones`
- 甲板多层装甲逐层消耗穿深；`deckIncline`、装甲类型斜角修正生效
- 穿深表按 0/30/60° 与距离插值；30~60° 连续插值、>60° 按余弦衰减，不再直接套 p60
- 跳弹按实际入射角判定；引信灵敏度/延时、起爆前行程、过穿/未起爆、舰内起爆点
- 装甲盒端面横向舱壁检测；炮塔/指挥塔命中框；`superstructures` 上层建筑多边形轮廓
- 舰体轮廓使用编辑器生成的 `hullPoints` 多边形，缺省回退参数化轮廓

### 毁伤 / 损管 / 模块
- 成员条（20% 沉没）、储备浮力（吨）、破口流量与隔舱容量、抗沉性等级、防雷鼓包
- 内构模块有沿舰长、横向、高度范围；动力舱决定航速系数，弹药库归零触发殉爆判定
- 殉爆概率按带弹量剩余比例：>50% 必爆，40% 为 25%，以下平方递减到 0
- 起火：爆炸炮弹/鱼雷命中先取 10%~40% 起火概率再判定；弹药库附近起火 60~180 秒可烧爆，损管可按成员效率灭火
- 损管力度 `dcPower` 按舰种配置，影响漏水衰减和模块修复

### 配兵 / 炮塔 / 操作
- 配兵界面每型已选舰可选带弹量 10%~100%
- 主炮塔逐座生效：被击毁炮塔的该座火炮不再参与齐射
- 开火、自动开火、阵型、操舵、水侦等原有操作保留

### 鱼雷系统
- 独立 `TorpedoProjectile`（非炮弹弹道）：射程档、航速随射程插值、定深、当量
- 鱼雷发射管有位置、管数、射界；按可用管数出雷；每座发射架独立 1 秒间隔、每舰随机起始延迟、同座平行/逐座转动角度
- 鱼雷 UI：独立“鱼雷”按钮，选目标/射程/定深/拖拽箭头/预估提前量扇面（逐舰提前点）
- 隐蔽度决定弱/强发现距离与尾流；发射包仅发给发射方，敌方进入弱发现距离才由服务端下发揭示包
- 命中：防雷鼓包、当量破口进水、成员伤害；爆炸范围按当量冲击内构（弹药库强制殉爆、动力舱降速）
- 尾迹为短青白尾线（参考 Naval-Combat-1894-1918）

### 工具
- `tools/armor_hit_viewer.html`：离线可视化查看任意现有炮弹打现有舰船的装甲选择、穿深、跳弹、引信、爆炸点、过火/炸穿、内构命中；可载入最新 ships/weapons/penetration JSON
- `tools/hull_editor_test.html`：导入舰船 JSON 生成/查看装甲线与模块
- 其他工具：`map-editor.html`、`weapons_editor.html`、`ship_editor_v2.html`、`hydrodynamics.html`

### 已知边界
- 美国舰船本体尚未制作（美制新炮有数据但未上舰）
- 爆炸/起火/损管/上层建筑轮廓等部分数值为估算，可直接改 JSON
- 火控“测距→夹叉→有效射”状态机未做
- 弹药库殉爆为单次概率掷骰；未爆的弹药库不会重复判定
## 0.63.x：水上侦察机 / 武备归型号 / 三国数据 / 平衡

### 1. 水上侦察机（ReconPlane）

- 型号字段 `floatplanes`：搭载数量，0 = 没有；编辑器里是「搭载水上侦察机」勾选
- 开战不自动起飞，必须手动：选船 → 点「水侦」或「高空水侦」→ 点海面设盘旋点
- 巡逻模式：盘旋点周围 **10 km** 内给 FULL（完整贴图/血量）
- 高空模式：**30 km** 内只给 UNKNOWN（红叉，不带血量和舰种）
- 续航 600 秒，速度 100 m/s，盘旋半径 2 km；图标旁显示剩余秒数
- 按 `floatplanes` 限制同时在空数量，超出提示「已全部起飞」
- `shootDown()` 接口已留，防空系统未做

### 2. 武备归型号

型号的 `weapons` 数组取代旧的 `defaultWeapons`（后者仍兼容）：

```json
"weapons": [
  { "id": "type93_torpedo", "mounts": 10, "salvo": 4 },
  { "id": "type94_gun", "mounts": 3, "salvo": 0 }
]
```

- `mounts`：座数/管数；`salvo`：每座一次打几发，0 = 用 weapons.json 的 salvoCount
- 一次开火总发数 = 所有同类武器 `mounts × salvo` 之和
- `ammo` 是**单门备弹**，全舰总备弹 = `ammo × mounts`，开火按实际发射数扣除
- 舰级的 `torpedoCount` / `salvoCount` 仅作旧配置兜底，不再主导装填

### 3. 国家数据

- 国家基础数据（id/名称/修正/舰级/视距）写在 jar 的 `NationDefaults`
- 日本默认数据来自 `assets/tactical_wargame/defaults/ships_ijn.json`
- USN/KMS 若存在 `ships_usn.json` / `ships_kms.json` 则优先读取，否则从日本克隆（modelId 加前缀）
- 配兵前强制选国家，选择后本局锁定；`REQUEST_DATA` 带 `nation` 字段
- 目视距离：驱逐 20 km、巡洋 25 km、战列 35 km（USN 32 km）、航母 30 km；夜战减半

### 4. 平衡调整

- 航速改为 12~40 m/s（驱逐 40 / 巡洋 35 / 战列 30 / 航母 28 / 运输 12）
- 鱼雷速度 60 m/s（Mk15 为 45），远程雷击约 1~3 分钟到达
- 装甲分级：驱逐 10 / 轻巡 25 / 重巡 40 / 战列 140~160 / 航母 45
- 建筑伤害阶梯不变：穿透 ≥ 装甲×10 满伤，≥×5 六成，≥×2 两成半，否则跳弹

### 5. 探测与视野

- `DetectionService`：0 隐藏 / 2 最远目视（红点）/ 3 可辨认（红叉）/ 4 绝对目视（完整）
- 岛屿遮挡对所有探测生效；雷达档位保留但未实现
- 服务端按级别抽帧：FULL 0.1s、UNKNOWN 2s、DOT 5s
- 客户端对低级别接触不做插值：刷新前保持原位，刷新时瞬间跳变

### 6. 自动开火与提前量

- F / 开火按钮变为开关：锁定目标后每 0.8 秒自动打一轮，目标消失或再按 F 停止
- 提前量用实际飞行时间（含空气阻力）迭代计算，不再按初速直除
- 手动/自动共用同一套散布；`dispersion` 为基础半径，随距离线性放大

### 7. 其他修复

- 第二局进入时 `resetBattle()` 清空上一局的船/飞机/炮弹/选择
- 客户端/服务端船 id 改为全局递增，避免旧实例广播同 id 造成回弹
- 战斗期间每 20 tick 压制天气，避免雨天粒子拖慢 MCEF
- 海图左上角显示帧数
## V3.0 第二步：配兵界面迁移（MCEF）

### 结构

```
src/main/resources/assets/tactical_wargame/web/
├── fleet.html   ← 结构
├── fleet.css    ← 军事终端风（黑底、荧光绿/琥珀、零圆角）
└── fleet.js     ← 容量计算、选择、cefQuery

src/mcef/java/.../FleetSelectWebScreen.java   ← 桥接 Screen
src/main/java/.../client/FleetSelectView.java ← Java/Web 共用回调
src/main/java/.../client/McefUiConfig.java    ← 灰度开关（默认 true）
```

### 数据流

| 方向 | 机制 | 内容 |
|---|---|---|
| Java → JS | `window.receiveData(json)` | `maxCapacity / ships[{modelId,name,className,pointCost,weapons}] / 自方与对手准备状态` |
| JS → Java | `window.cefQuery` | `READY{selectedShips}` / `RETURN_TO_JAVA` / `REQUEST_DATA` |

提交走原有网络包：`READY` → `C2S_FleetCompositionPacket` → 服务端 ack → 自动 `C2S_PlayerReadyPacket`。

### 灰度与回退

- 默认 `McefUiConfig.useMcefUI = true`；`/mcefui` 切换，`-Dtacticalwargame.useMcefUI=false` 可强制关闭
- 没有 MCEF 类时反射失败，自动回退旧 `FleetSelectScreen`
- `Return to Java UI` 只切界面，不改全局开关
- ESC 只退出当前界面，不改全局开关

### 踩坑：鼠标坐标要乘 GUI 缩放

浏览器按物理像素创建 + 页面 `zoom` 缩回，CEF 的鼠标坐标是视口 DIP（= 物理像素），所以：

```java
int px = (int) Math.round((mouseX - MARGIN) * guiScale);
```

不乘 `guiScale` 时点击会整体偏到左上，表现为「点了没反应」。

### 已知取舍

- `/mcefleet` 可直接打开配兵预览（无需对局会话），提交会因无会话被服务端拒绝，属预期
- 单人 `debug` 流程会创建假对手会话，可完整走通配兵 → 就绪
## V3.0 第一步：MCEF 环境与双向通信（可选构建）

### 1. 依赖（默认关闭）

MCEF 是**可选**依赖：默认 `gradle build` 不拉取仓库、不编译 `src/mcef/java`，保证离线可用。
只有传 `-Pmcef` 才启用：

```bash
gradle build -Pmcef
```

`build.gradle` 中对应块：

```gradle
if (project.hasProperty('mcef')) {
    dependencies {
        // 本地 jar：ForgeGradle 解析远程 MCEF 仓库会触发 artifactural 崩溃，故改为离线依赖
        compileOnly files('libs/mcef/mcef-forge-2.1.6-1.20.1.jar')
        runtimeOnly files('libs/mcef/mcef-forge-2.1.6-1.20.1.jar')
    }
    sourceSets.main.java.srcDir 'src/mcef/java'
}
```

jar 放在 `libs/mcef/`（仓库已带；换版本时替换文件名并同步 build.gradle）。
运行时还需要把 `mcef-forge` 放进 `mods/`（或由整合包提供）。

### API 校验（基于 2.1.4 实际 jar，非猜测）

| 用途 | 真实签名 |
|---|---|
| 创建浏览器 | `MCEF.createBrowser(String url, boolean transparent)` |
| 渲染纹理 | `browser.getRenderer().getTextureID()`（原始 GL id，非 ResourceLocation） |
| Java → JS | `browser.executeJavaScript(String code, String url, int line)`（不是 runJavaScript） |
| JS → Java | `CefMessageRouter.create(config, handler)` + `MCEF.getClient().getHandle().addMessageRouter(router)` |
| 回调接口 | `org.cef.handler.CefMessageRouterHandler#onQuery(...)`，还要实现 `CefNative` 的两个空方法 |
| 输入转发 | `sendMousePress/Release/Move/Wheel`、`sendKeyPress/Release/Typed` |
| 尺寸 | `browser.resize(w, h)` |

### 2. 资源

```
src/main/resources/assets/tactical_wargame/web/index.html
```

`McefTestScreen` 首次打开时会把该文件释放到 `config/tactical_wargame/web/mcef_test.html`，
这样可以直接改 HTML 调试，不必每次重新打包（重新打开界面即覆盖）。

### 3. 代码位置

| 内容 | 路径 |
|---|---|
| 测试界面 | `src/mcef/java/com/tacticalwargame/client/mcef/McefTestScreen.java` |
| 页面 | `src/main/resources/assets/tactical_wargame/web/index.html` |

### 4. 通信协议

| 方向 | 机制 | 报文 |
|---|---|---|
| Java → JS | `browser.runJavaScript("window.onJavaMessage(...)")` | `{"type":"TEST_PING","message":"来自 Java 的消息"}` |
| JS → Java | MCEF `IJSQueryHandler`（`window.cefQuery`） | `{"action":"TEST_CLICK","payload":"Hello from Web!"}` |

页面加载 1.5 秒后会自动回传一次 `AUTO_HELLO`，用于在鼠标输入尚未转发到 CEF 时证明上行通道可用。

### 5. 入口与输入转发（已完成）

**入口**：客户端命令 `/mcef`（不占用任何键位，因此不会和现有按键冲突）。

- `McefTestEntry` 监听 `RegisterClientCommandsEvent` 注册命令
- `TacticalWargame` 构造函数用反射调用 `McefTestEntry.init()`：默认构建没有这个类时静默跳过
- 打开界面：`Minecraft.getInstance().setScreen(new McefTestScreen())`

**坐标换算**：渲染区 `(24, 24)` 起，尺寸与 `browser.resize()` 完全一致，所以是 1:1，
CEF 需要的是浏览器局部坐标：

```java
sendMousePress(mouseX - 24, mouseY - 24, cefButton(button));
```

**按键映射**（MC → CEF）：左键 0→0、右键 1→2、中键 2→1。

**转发方法**：

| MC 回调 | MCEF 调用 |
|---|---|
| `mouseClicked` | `sendMousePress` + `setFocus(true)` |
| `mouseReleased` | `sendMouseRelease` |
| `mouseMoved` / `mouseDragged` | `sendMouseMove` |
| `mouseScrolled` | `sendMouseWheel(x, y, delta, 0)` |
| `keyPressed` | `sendKeyPress(keyCode, scanCode, modifiers)` |
| `keyReleased` | `sendKeyRelease` |
| `charTyped` | `sendKeyTyped(codePoint, modifiers)` |

ESC 关闭界面、J 触发 Java→JS 自检，这两个不转发。

**产物**：

```
tactical_wargame-0.22.0.jar        ← 默认构建，不含 MCEF 代码
tactical_wargame-0.22.0-mcef.jar   ← -Pmcef 构建，含 McefTestEntry / McefTestScreen
```

MCEF 版使用时需要把 **`mcef-forge-2.1.6-1.20.1.jar`** 放进 `mods/`（2.1.4 会因 mixin refmap 崩溃，不能用）。

### 6. 实机验证（2026-12-04，Forge 47.4.26）

| 验证项 | 结果 |
|---|---|
| CEF 加载 + 网页渲染 | ✅ |
| JS → Java（`cefQuery` + `ack: OK`） | ✅ |
| Java → JS（`executeJavaScript`） | ✅ |
| 鼠标点击转发 | ✅ |
| 坐标对齐 | ✅ |

三个关键修正（详见 [`docs/mcef-setup.md`](docs/mcef-setup.md)）：

1. **MCEF 必须 2.1.6**：2.1.4 的 `@Shadow setScreen` 依赖 refmap，在 Forge 47.4.26 下映射失败直接崩启动
2. **先注册路由再建浏览器**：`window.cefQuery` 在页面加载时注入，`addMessageRouter` 晚于 `createBrowser` 会导致页面里拿不到
3. **HiDPI 双管齐下**：浏览器按物理像素 `resize`（清晰），页面通过 `?scale=<guiScale>` 设置 `zoom`（字号正常）

离线运行：`config/mcef/mcef.properties` 设 `skip-download=true`，复用已下载的 `mods/mcef-libraries/`；
一键安装脚本 [`tools/install-to-instance.ps1`](tools/install-to-instance.ps1)。

## 本版（0.20 ~ 0.22）：武器数据接管 + 战斗闭环

### 1. 武器数据（weapons.json 接管一切）

```
config/tactical_wargame/weapons/*.json
```

每件武器一个对象（或数组）：

```json
{
  "id": "type93_torpedo",
  "name": "九三式酸素鱼雷",
  "type": "TORPEDO",
  "damage": 8000,
  "range": 20000,
  "dispersion": 20,
  "reloadTime": 30,
  "projectileSpeed": 20,
  "ammo": 9,
  "salvoCount": 1
}
```

- `reloadTime` 按秒写，加载时 ×20 转 tick
- 射程 / 散布 / 伤害 / 冷却 / 弹速 **全部运行时读取**，改 JSON 后重开服即生效，无需重新编译
- 舰船侧只留 `defaultWeapons: ["type94_gun", "type93_torpedo"]` 与船体属性 `salvoCount`
- 旧字段 `baseMainGunRange / mainGunDispersion / baseTorpedoRange` 已从 `ShipStats`、`UnitType`、`ShipCatalog`、编辑器与示例中彻底删除（全库 grep 为 0）

`LoadoutResolver` 把型号的 defaultWeapons 解析成 `WeaponProfile`，并叠加国家修正（`mainGunRangeMul` / `torpedoRangeMul`）；没有 defaultWeapons 的旧配置回落到默认主炮。

### 2. 战斗闭环

| 功能 | 实现 |
|---|---|
| 伤害飘字 | 客户端 `FloatingText` 队列，20 tick 生命期，1 秒内上浮 + 渐隐，红色 `-1500` |
| 沉没反馈 | 命中 `sunk=true` → 橙色爆炸 + 黑烟；舰船变深灰残骸保留 3 秒再移除 |
| 胜负判定 | 每 20 tick 检查；一方存活为 0 判负；1800 秒到点按剩余总血量百分比判 |
| 冻结 | 结束后 `tick/fire/orderFleet/applyFormation` 全部拒绝 |
| 战报 | `BattleReport(winnerSide, reason, killsA, killsB, damageA, damageB)` |
| 结算界面 | `BattleResultScreen`：纯黑底、3 倍字号「大捷/败北」、战报面板、「返回大厅」 |

网络包（协议 **6**）：

| 包 | 方向 | 说明 |
|---|---|---|
| `S2C_BattleEndPacket` | S→C | winnerSide / reason / 双方击沉与伤害 |
| `C2S_ReturnToLobbyPacket` | C→S | 结算界面返回大厅，服务端销毁 BattleInstance 与对局 |
| `S2C_SyncShipCatalogPacket.Entry` | S→C | 新增 `weaponLines`，配兵界面悬停显示「名称 (射程: 12km)」 |

### 3. 配置与启动

首次启动会自动生成：

```
config/tactical_wargame/maps/default_map.json
config/tactical_wargame/ships/default_ijn.json
config/tactical_wargame/weapons/default_weapons.json
```

启动顺序：**武器库 → 舰船目录 → 地图**（ships 的 defaultWeapons 依赖武器库）。

### 4. 当前验证状态

| 项 | 状态 |
|---|---|
| `gradle build`（含 reobf） | 通过，jar 264 KB |
| 218 项无头测试 | 全绿（运动 18 / 几何 25 / 战斗 25 / 目录 24 / 探测 11 / 鱼雷 8 / 夜战 8 / 阵型 34 / 开火 65） |
| **实机运行** | **尚未验证**（开发客户端首次启动需下载约 1 小时资源） |

实机测试步骤：

```
/tacticalwargame debug
→ 选图 → 配兵 → 准备就绪 → 战术海图
→ 框选 → 攻击（AUTO / MANUAL）→ 观察飘字、残骸、爆炸
→ 击沉全部敌舰 → 结算界面 → 返回大厅
```

若崩溃，优先检查 `logs/latest.log` 的 `Caused by`（物品注册 / 目录包编解码 / 结算界面 pose 缩放）。

### 5. MCEF 状态

**尚未开始。** `core.math` 与 `core.combat` 已零 MC 依赖，`WeaponProfile` / `ShipSnapshot` 可直接序列化给前端，这是为 MCEF 做的准备，但 UI 仍是原生 `GuiGraphics`。MCEF 迁移建议顺序：PoC → 配兵 → 选图 → 结算 → 战术海图。

## 本版（0.19.1）：武器数据层骨架

### 已完成

| 文件 | 作用 |
|---|---|
| `core/combat/WeaponProfile` | 纯 Java record：id/name/type/damage/range/dispersion/reloadTicks/projectileSpeed/ammo/salvoCount |
| `core/combat/CombatMath` | 纯 Java：散布半径、穿深阶梯、飞行 tick、提前量 |
| `combat/WeaponCatalog` | 武器注册表（无文件 IO，可在单测里直接注入） |
| `combat/WeaponConfig` | weapons.json DTO（秒 → tick 自动换算） |
| `combat/WeaponCatalogLoader` | 扫描 `config/tactical_wargame/weapons/*.json`，空目录自动写默认武器库 |
| `combat/LoadoutResolver` | 型号 defaultWeapons → WeaponProfile，叠加国家射程修正，带缓存 |

数据字段：

- `ShipModelDef.defaultWeapons: List<String>`（出厂武器，缺省时 LoadoutResolver 兜底）
- `ShipClassDef.salvoCount: int`（齐射数，属于船体）

示例：`examples/weapons_default.json`。

### 尚未接线（下一步）

开火结算目前仍读船体的旧字段（baseMainGunRange 等）。切换步骤：

1. `Ship` 增加 `List<WeaponProfile> weapons` 与每件武器的 ammo/cooldown，构造函数由 `BattleInstance.createShip` 传入 `LoadoutResolver.resolve(modelId)`。
2. `BattleInstance.fire` 把 `FireWeaponType` 换成武器 id，`validateCommon` 用 `weapon.range()` / `reloadTicks()` / `ammo`，齐射用 `ship.getSalvoCount()`。
3. 散布/穿深/飞行时间改调 `CombatMath.spreadRadius/penetrationDamage/flightTicks`。
4. `ShellProjectile` 记录 `weaponId`，落点结算用 `CombatMath.penetrationDamage(profile, armor, distance)`。
5. 完成后从 `ShipStats` 删除 baseMainGunRange / mainGunDispersion / baseTorpedoRange 及 effective 字段。

### 备份

`E:\TacticalWargame_Backups\tactical_wargame_v0.19.0_20261204_1308\`（另含 zip），此前的 v0.17.0 备份保留未动。
## 0.19.0：物理运动层剥离

### 1. core.math 新增

| 类型 | 职责 |
|---|---|
| `SimplePose` | 位置 + 航向 + 速度 |
| `MotionResult` | `newPose` + `isGrounded` |
| `TerrainChecker` | `canMoveTo(x,y)` + 可选 `lineIntersectsTerrain(...)` |
| `MotionMath.step(...)` | 转向限速 → 加减速 → 位移 → 地形裁决 |

```java
MotionResult step(SimplePose current, double targetHeading, double targetSpeed,
                  double maxTurnRate, double acceleration, double dt, TerrainChecker checker)
```

- 航向每 tick 最多转 `maxTurnRate * dt`
- 加速用 `acceleration * dt`，减速用 1.6 倍
- 位移前把「终点」和「起点→终点连线」交给 checker；失败则原地停船并返回 `isGrounded=true`

### 2. 适配层

`ShipPhysics` 只保留「阵型期望航向/速度」的战术计算，位移积分全部交给 `MotionMath`：

```java
MotionResult result = MotionMath.step(poseOf(ship), desiredHeading, desiredSpeed,
        turnRate, ship.getStats().getAcceleration(), dt, terrainFor(map));
...
if (result.isGrounded()) {
    ship.clearFormationTarget();
    ship.ground(currentTick, GROUND_DURATION_TICKS);
}
```

`terrainFor(map)` 返回匿名 `TerrainChecker`，内部调用 `map.isInsideWorld` + `MapGeometry.isPointInAnyIsland` + `MapGeometry.doesLineHitAnyIsland`——MC/地图数据只在这一层出现。

### 3. 回退

`ShipPhysics.java.bak`（另加此前的 `FormationUtil.java.bak`、`GeometryUtil.java.bak`）。

### 4. 测试

新增 `MotionMathTest`（18 条，纯 Java）：
- 墙体 checker 永远 false → 位置不变、速度 0、搁浅
- 开阔 checker 永远 true → 首 tick 航向 0.7°、速度 0.2，10 tick 后 7°/2.0，长时间收敛到 90°/100
- 转向限速、刹车 1.6 倍、连线穿地形拦截、静止只转向、dt<=0 原样返回、checker=null 不拦截
## 0.18.0：核心数学层剥离（Core / Adapter / UI 三层）

### 1. 目录结构

```
core.math/          ← 纯 Java，零游戏依赖
  SimplePoint       record(double x, double y)
  SimplePose        record(double x, double y, double heading, double speed)
  FormationMath     五套阵型公式 + toWorld/localOffset + 航向工具
  GeometryMath      多边形 / 线段 / 长条形命中
map/GeometryUtil    ← 数学门面（只接受 SimplePoint / SimplePose）
map/MapGeometry     ← 适配层：MapConfig 岛屿、Ship 实体 → POJO
ship/FormationUtil  ← 阵型门面（枚举 → id，偏移 ↔ 世界坐标）
battle/BattleInstance、ship/ShipPhysics、client/...  ← 调用方，负责实体 ↔ POJO 转换
```

### 2. 验收

- `core.math` 对 `net.minecraft` / `com.mojang` / 实体 / MapConfig 的引用：**0**（严格 grep）
- `FormationUtil` / `GeometryUtil` 对实体、MapConfig、Mth 的引用：**0**
- 三角函数全部 `java.lang.Math`
- 原有单测全部通过，阵型数学套件从 30 条扩到 34 条（新增 `toWorld` / `localOffset` / `assign`）

### 3. 适配层职责

- `MapGeometry.toPoints(IslandData)`：岛屿顶点 → `List<SimplePoint>`
- `MapGeometry.isPointHitShip(x, y, Ship)`：实体 → `SimplePose` 后调用纯函数
- `BattleInstance` 结阵时构造 `List<SimplePose>`，拿到 `SimplePoint` 阵位后写回 `Ship`

### 4. 回退

原文件保留为 `FormationUtil.java.bak`、`GeometryUtil.java.bak`（不进编译、不进 jar）。
## 0.17.0：动态锚点与编队跟随

阵型从「结阵瞬间的世界坐标」改成「相对旗舰的锁定偏移」，整支舰队可以保持阵型机动。

### 1. 本地偏移

```java
public record Offset(double right, double behind) { }
```

`FormationUtil.assignOffsets` 把每个阵位换算成相对旗舰的（右, 后）偏移；旗舰固定 (0,0)。

### 2. 每 tick 重算世界目标

```java
targetX = fx + offsetRight * cos(fh) - offsetBehind * sin(fh);
targetY = fy + offsetRight * sin(fh) + offsetBehind * cos(fh);
```

`BattleInstance.updateFormationTargets()` 在物理步进前执行，把 `Ship.updateFormationTarget(x, y, fh)` 写成这一 tick 的目标；旗舰转向时整支编队跟着转。

### 3. 旗舰带队

- 旗舰（偏移 0,0）不由阵位逻辑驱动，按 `order(formationHeading, fleetSpeed)` 正常航行
- 成员按动态目标跟随：偏离 >35° 时低速转向，保持 ≤50m 落后者适度加速追赶（不超过自身极速）
- 阵位贴合 2m 内直接跟随，不再像旧版那样「到位清空阵位」

### 4. 脱队

- `orderFleet` 只清空被框选船只的 `inFormation` 并从订单移除，未框选的继续跟随
- 旗舰被击沉 → 全队解散并播报
- 「编队完成」判定：所有成员距阵位 ≤50m（动态满足后只播报一次）
## 0.16.0：旗舰阵型 / 转向同步 / 速度木桶

### 1. 旗舰

- `Shift + 左键` 点选框中己方舰船 → 设为旗舰（黄色星标）
- 未指定时，点「结阵」会取距离鼠标最近的框中舰船
- `C2S_FormationPacket` 新增 `flagshipId`

### 2. 阵型基准

服务端不再用「框选舰队中心」，而是：

```java
double heading = flagship.getHeading();
Map<Ship, FormationUtil.Target> assignment =
        FormationUtil.assign(type, flagship, selected, spacing);
```

`FormationUtil.assign` 用「最近阵位」贪心配对，避免多船交叉换位。

### 3. 转向同步

- 每艘船在结阵时同时收到 `formationHeading`（= 旗舰航向），并 `order(heading, fleetSpeed)`
- 行进阶段只允许相对舰队航向 ±35° 修正；偏离超过 35° 时低速转向（25 m/s）画小半径
- 到位后强制 `order(formationHeading, 0)`，停船待命，不会回到结阵前的旧指令

### 4. 速度木桶

```java
double fleetSpeed = Double.MAX_VALUE;
for (Ship ship : selected) fleetSpeed = Math.min(fleetSpeed, ship.getStats().getMaxSpeed());
fleetSpeed = Math.max(fleetSpeed, 20.0D);
```

编队期间 `desiredSpeed` 一律 `min(fleetSpeed, ...)`，驱逐舰不会甩开战列舰。

### 5. 转向失败会怎样

- 撞岛：该舰清空阵位、进入 40 tick 搁浅，编队其他船继续
- 被击沉：从编队订单移除
- 掉队/超时：订单不阻塞，剩余船只到位后照样播报「编队完成」（若全部掉队则直接解散）
## 0.14.0：舰船渲染重构（贴图 + LOD）

### 1. 贴图与兜底

- 按 modelId 动态读 `assets/tactical_wargame/textures/gui/ships/ship_<modelId>.png`
- 自带 8 张 64×64 白色剪影（驱逐 / 轻巡 / 重巡 / 高速战列 / 战列 / 轻母 / 航母 / 补给），按阵营用 `setColor` 染色
- 缺图时按 `classId` 画不同军标：驱逐细长多边形、战列厚矩形+舰艏、航母长条+甲板中线、巡洋六边形
- 贴图查找全包在 try/catch 里，缺图/加载失败返回 null，绝不 NPE

### 2. 非等比缩放

```java
pose.translate((float) sx, (float) sy, 0.0F);
pose.mulPose(Axis.ZP.rotationDegrees((float) headingDeg));
pose.scale((float) (screenWidth / 64.0), (float) (screenLength / 64.0), 1.0F);
guiGraphics.blit(texture, -32, -32, 0, 0, 64, 64, 64, 64);
```

`screenLength = hullLength × zoom`，`screenWidth = beamWidth × zoom`（舰宽 = 舰长/8），受击判定仍是隐藏线段 `GeometryUtil.isPointHitShip`。

### 3. LOD

| 视角 | 表现 |
|---|---|
| `zoom > 0.01` | 贴图/军标、血条、舰名、阵位虚线、航迹、炮弹、水柱 |
| `zoom ≤ 0.01` | 只画 3×3 纯色方块（己方亮蓝 `0xFF4FC3FF` / 敌方亮红 `0xFFFF5252`），隐藏全部文字/特效 |

水柱半径改为世界米（50 m 基准）× zoom，宏观视角只剩 1px 光点；炮弹在宏观视角不绘制。

### 4. UI

- 「已选 X 艘」上移到 `height - 74`，不再和「结阵 / 攻击」同线
- 选中括号、血条、舰名全部固定屏幕像素，不随 zoom 缩小
## 0.13.0：配兵界面重构

- `renderBackground` 全屏 `0xFF1A1A1A`，左右两块 `0xFF2A2A2A` 面板 + `0xFF4A4A4A` 边框，完全遮住世界
- 左侧按钮文本改为 `型号名 (N 点)`，类别名单独靠右灰色显示，不再重复
- 底部「准备就绪 / 返回大厅」居中排列，Y = `height - 40`，与面板之间留 16px 间距
- 左右列表都按 `visibleRows = (panelBottom - listTop) / 24` 分页，超出部分用滚轮滚动，并用 `enableScissor` 裁剪，绝不画出面板
- 右侧顶部 1.25 倍字号显示「当前舰队容量：used / max」，下方竖排已选舰船（序号 + 名称 + 点数），右键移除
- 右侧滚动条按需显示
## 0.12.0：ESC 退出确认 / 单人 Debug 靶场

### 1. ESC 二次确认

`TacticalMapScreen.keyPressed` 拦截 `GLFW_KEY_ESCAPE`（双保险再判 `keyCode == 256`），不再直接 `setScreen(null)`：

```java
if (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == 256) {
    if (this.exitConfirmOpen) { this.exitConfirmOpen = false; return true; }
    this.exitConfirmOpen = true;
    this.menu = MENU_NONE;
    this.previewTargets.clear();
    this.autoTargets.clear();
    return true;
}
```

弹窗：半透明黑底 + 340×150 面板，标题「警告」，正文「当前正处于战术交战中，退出将视为放弃本局。确认退出吗？」
- 「继续战斗」→ 关闭弹窗
- 「放弃并退出」→ 发 `C2S_LeaveBattlePacket`（服务端清理战斗与对局）并关闭界面

弹窗期间 `tick()`（WASD）、`mouseScrolled`、`mouseClicked/Dragged/Released`、其它按键全部提前返回，底层海图不可操作。

### 2. 单人 Debug 靶场

`/tacticalwargame debug`（OP 2）：

- 清掉旧战斗/对局，用随机假 UUID 建一个 `debug = true` 的会话
- 给玩家发 `S2C_StartGamePrepPacket`，直接打开选图界面
- 选图时服务端自动替「对手」选同一张图；准备就绪时自动生成 6 艘靶船并置为已就绪
- 开局用 `BattleInstance.createDebug`：玩家舰队在 A 出生点，6 艘靶船环绕玩家 6000 米均匀分布
- 靶场关闭迷雾（`debugMode`），靶船全部可见

`Ship.dummy` 的物理处理：

```java
if (ship.isDummy()) {
    ship.setSpeed(0.0D);
    return;      // 不转向、不移动，但仍参与命中/伤害结算
}
```

靶船保留碰撞体与受击结算，可以正常测试穿深、命中与击沉。
## 0.11.0：火控系统（FCS）

### 1. MANUAL 火控 HUD

鼠标准星旁实时显示两行数据，并从舰队中心拉一条极细的半透明虚线到落点：

- `距离：1234 m`（舰队中心 → 落点）
- `飞行时间：1.5s`（距离 / 800 m·s⁻¹，保留 1 位小数）
- 悬停敌舰时额外显示 `建议提前量：180 m`（目标当前航速 × 飞行时间）

### 2. AUTO 集火策略

AUTO 界面新增三个策略按钮（默认「优先近战」），随 `C2S_FireWeaponPacket.strategy` 下发：

| 策略 | 排序依据 | 分配方式 |
|---|---|---|
| 优先集火低血量 `least_hp` | 剩余血量百分比升序 | 先打完残血目标，剩余舰船顺延 |
| 优先打击高威胁 `high_threat` | 舰种点成本降序（航母 20 > 战列 10 > 巡洋 6 > 驱逐 2） | 同上 |
| 优先近战 `nearest` | 到己方编队中心的距离升序 | 同上 |

- 「打完」用 `estimateShotsNeeded` 估算：目标血量 ÷ 单轮齐射预期伤害（穿深阶梯 × 齐射数）
- 战报按目标聚合：`[开火] 我方 3 艘舰船集火敌方 扶桑（优先近战）。`
- 分配后仍逐船校验射程/可见性，失败原因精确到舰名
## 0.10.0：鼠标重构 / 双开火模式 / 真实弹道

### 1. 鼠标与摄像机

| 操作 | 行为 |
|---|---|
| 左键点/拖 | 框选己方舰船 |
| 右键在空白海面拖 | 平移镜头（`camX -= dragX / zoom`） |
| 右键在**已框选的己方舰船图标上**拖 | 画航向箭头并下达航向 |
| 右键单击 | 取消当前菜单 |

判定用 `shipAt()` 命中测试 + `selectedShipIds.contains(id)`，从舰船以外的任何位置起手都是平移。

### 2. 双开火模式

- 点「攻击」→ 选择「自动射击 / 手动射击」
- **AUTO**：点击敌舰可多选（射程内琥珀描边），「确认开火 (N)」把目标列表发服务端
- **MANUAL**：鼠标准星跟随，左键点海面即开火，落点由玩家自己算
- `C2S_FireWeaponPacket { attackers[], targets[], mode, weapon, aimX, aimY }`

### 3. 服务端弹道

| 步骤 | AUTO | MANUAL |
|---|---|---|
| 瞄准中心 | 用目标航向/航速预测 `t` 后位置，迭代 2 次 | 客户端 `aimX, aimY` |
| 散布半径 | `mainGunDispersion/2 × (1 + d/range) × 2` | 固定 **15 m** |
| 齐射 | 驱逐 2 / 巡洋 3 / 战列 4 发 | 同左 |
| 弹药 | 每次齐射扣 1 点 | 同左 |

- 落点用瑞利分布：`r = R * sqrt(-2 ln(1-u))`，中心密集、边缘稀疏
- 提前量纯函数 `predictImpactPoint(...)` 可单测：6000 m / 120 m/s 目标预测点 7055 m（解析解 7059 m，两次迭代误差 0.05%）
- 命中判定改为**长条形**：`GeometryUtil.isPointHitShip` 把舰船当作沿航向、长 `hullLength` 的线段，落点到线段距离 ≤ 15 m（半宽）算命中

### 4. 保留

- 日志按方分发（阵型/开火只发给己方）
- 落点水柱/命中闪光（`S2C_ShellImpactPacket`）
## 0.9.0：小地图重构 / 全自适应 UI / 战术保密 / 舰体重绘

### 1. 小地图（200×200 固定 + Scissor）

```java
guiGraphics.enableScissor(x1, y1, x2, y2);
guiGraphics.fill(x1, y1, x2, y2, 0xAA000000);   // 半透明黑底
// 岛屿 / 舰位 / 取景框……
guiGraphics.disableScissor();                   // finally 里保证执行
```

- 位置固定 `(20, height-220) - (220, height-20)`，窗口过矮时等比缩小（最低 90）
- 映射统一 `(worldX - map.minX()) / (maxX-minX)`，与战场坐标系一致
- 主视图白框先换算世界范围、夹到地图边界、再夹到小地图像素范围，绝不外溢
- 不再有覆盖半屏的黑色方块

### 2. 全自适应布局

- 所有坐标来自 `updateLayout()`，`resize()` 只重算布局
- 顶部信息固定在 `(20, 14/28/42)`
- 底部「结阵 / 攻击」按 `this.width` 居中，Y = `height - 40`
- 阵型九宫格按钮宽度随窗口收缩（56~84px）
- `camX/camY` 是世界坐标，窗口变化时保持不变 —— 取景框变了，镜头中心不动

### 3. 战术保密（日志按方分发）

`BattleInstance.BattleLog(recipient, text)`：`recipient == null` 才是双方可见。

| 事件 | 己方看到 | 敌方看到 |
|---|---|---|
| 结阵 | `[阵型] 我方 N 艘舰船开始编队：单纵阵。` | 无 |
| 就位 / 完成 | `[阵型] … 已就位。` / `[阵型] 编队完成。` | 无 |
| 开火 | `[开火] 我方 N 艘舰船向敌方 X 开火（主炮）。` | 无 |
| 命中 | `[炮击] 命中敌舰 X，伤害 N。` | `[战损] 我方 X 被击中，损失 N。` |
| 跨射 | `[炮击] 跨射，未命中。` | 弹着点 600m 内有己方舰船时 `[警报] 我方 X 遭到敌方炮击…` |
| 击沉 | `[战果] 击沉敌方 X。` | `[战损] 我方 X 被击沉。` + 双方 `[战况] 一艘战舰沉没。` |

另外：`ShipSnapshot` 里敌方舰船的 `formationTarget` 一律置空，客户端拿不到敌方阵位。

### 4. 舰体重绘

- 六边形收尖舰体（艏尖 / 前肩 / 艉角 / 艉中点），不再是方块+三角
- 甲板中线、随航速变化的航迹
- 最小 16px，远看也是一条船
- 舰种符号只在 `lenPx ≥ 34` 时绘制，避免糊成白团
- 选中改为四角括号，血条缩短到 18×2 并贴到舰艏上方
## 0.8.0：UI 实色化 + 地图热加载

### 1. 所有界面改为实色背景

| 界面 | 底色 | 面板 |
|---|---|---|
| `ModeSelectScreen` | `0xFF1A1A1A` | — |
| `VersusSelectScreen` | `0xFF1A1A1A` | 挑战弹窗保留半透明遮罩 |
| `MapSelectScreen` | `0xFF1A1A1A` | 左侧列表 + 右侧详情 `0xFF2A2A2A` + `0xFF3D3D3D` 边框 |
| `FleetSelectScreen` | `0xFF1A1A1A` | 已选舰队面板 `0xFF2A2A2A` + 边框 |
| `TacticalMapScreen` | 海水色铺满 | — |

实现方式：覆写 `renderBackground(GuiGraphics)`，在 `super.render(...)` 之前把整屏填掉，因此背后的 MC 世界完全不可见。

### 2. 地图热加载

- `MapRegistry.reload()`：清空内存 → 重扫 `config/tactical_wargame/maps/*.json` → 校验 → 重建列表
- `MapReloadService.reloadMapConfigs(server)`：重载后把 `S2C_SyncMapsPacket` 广播给所有在线玩家（客户端只在 `MapSelectScreen` 时应用）
- 命令：`/tacticalwargame reloadmap`（OP 权限 2），执行后回显「地图配置已重载，共加载 X 张地图。」
- 按钮：选图界面右下角「刷新地图列表」→ `C2S_RequestMapsPacket` → 服务端重载并回发
- 目录为空时自动生成 `default_map.json`（默认海域 50km / 出生半径 2000），不再出现「未找到地图配置」
- 首次打开选图界面同样会走一次重载，所以放进 JSON 后**不重启也能看到**
## 0.7.0：阵型与开火

### 1. 舰队阵型

`FormationUtil` 以舰队中心与平均航向为基准，五种阵型：

| 阵型 | 规则 | 说明 |
|---|---|---|
| 单纵阵 LINE_AHEAD | ≥1 | 旗舰在前，沿反向排成单列 |
| 复纵阵 DOUBLE_LINE | ≥4 | 两列并行，列距 `spacing*1.5` |
| 轮形阵 RING | ≥4 | 半径 `max(1500, 数量*300)` 的圆 |
| 梯形阵 ECHELON | ≥2 | 沿右后 45° 斜线展开 |
| 单横阵 LINE_ABREAST | ≥1 | 垂直于航向横排，齐射阵型 |

- 客户端：框选 → 「结阵」→ 五个点阵图形按钮（不足数量自动置灰）→ 点阵预览（半透明虚线 + 编号）→ 「确认结阵」
- 服务端：校验归属与数量 → 写入每艘船的 `formationTargetX/Y/Heading` → 每 tick 平滑机动
- 到位判定：`≤50m` 强制降速（×0.8）微调；`≤10m` 硬贴合、速度归零、清空目标并播报「已就位」
- 新航向（`C2S_SteerFleetPacket`）**先解散阵型**，再执行航向；编队途中撞岛也会放弃阵位
- 战术日志：`[阵型] 我方 N 艘舰船开始编队：单纵阵。` → `[阵型] 编队完成。`

### 2. 开火系统

- 数据：`baseMainGunRange`、`mainGunDispersion`、`mainGunRangeMul`
- 客户端框选后点「攻击」→ 目标选择模式：射程内敌舰琥珀色描边，点击开火；右键取消
- `C2S_FireWeaponPacket { attackers[], targetId, weapon, aimX, aimY }`——**只有框中的船参与**
- 服务端逐艘校验：存活 / 归属 / 可见 / 射程 / 冷却 / 弹药，失败的逐条回原因，不阻断其他船
- 弹道：`散布半径 = mainGunDispersion × (1 + 距离/射程)`（鱼雷 ×0.35），主炮 800 m/s、鱼雷 45 m/s
- 命中：落点进入目标碰撞圆（驱逐舰 50m、战列舰 130m，按点成本分档）
- 穿深阶梯：穿深 ≥ 装甲×1.5 重创 240；≥ 装甲 中创 120；≥ 装甲×0.6 轻伤 45；否则跳弹 0；鱼雷 ×1.4
- 未命中播报「跨射」，命中扣血，血量归零击沉

### 3. 网络（协议版本 4，共 29 个包）

| ID | 包 | 说明 |
|---|---|---|
| 23 | `C2S_FormationPacket` | 框选舰船 + 阵型 + 锚点 + 航向 |
| 24 | `C2S_FireWeaponPacket` | attackers / target / 武器 / 瞄准点 |
| 25 | `S2C_FireResultPacket` | 成功列表 + 失败原因 |
| 26 | `S2C_ShellFiredPacket` | **只发一次**：起点、落点、flightTicks |
| 27 | `S2C_ShellImpactPacket` | 落点结算 / 水柱 / 击沉 |
| 28 | `S2C_BattleLogPacket` | 阵型、命中、跨射等日志 |

炮弹同步严格按修正 3：客户端用 `level.getGameTime() + partialTicks` 插值，绝不逐 tick 同步坐标。

### 4. 航向约定（修正 1）

全项目统一：**0° = 正北 = -Y，90° = 正东 = +X**，前进向量 `(sin r, -cos r)`，`r = Math.toRadians(heading)`。
`ShipPhysics`、`FormationUtil`、客户端朝向、操舵换向、出生点互相面对全部使用同一套换向函数。

### 5. 工具与示例

- `tools/ship_editor.html`：新增 `mainGunRangeMul`、`baseMainGunRange`、`mainGunDispersion`
- `examples/ships_ijn.json`：主炮射程倍率 1.05，驱逐舰 12000m / 散布 80
- `examples/ships_usn.json`：主炮射程倍率 1.00

## 测试（229 项，全绿）

| 套件 | 结果 |
|---|---|
| 几何 / JSON | 25 / 25 |
| 战斗演算 + 出生点 | 25 / 25 |
| 舰船目录 | 25 / 25 |
| 探测模型 | 11 / 11 |
| 鱼雷射程 | 5 / 5 |
| 夜战地图 | 8 / 8 |
| **阵型数学** | 30 / 30 |
| **阵型执行 + 开火** | 30 / 30 |
| 地图编辑器 | 24 / 24 |
| 地图图片识别 | 19 / 19 |
| 舰船编辑器 | 27 / 27 |

阵型测试覆盖：五种阵型坐标（含 heading 0/90 两个方向）、数量规则、359°/1° 平均航向、到位贴合、到位清零、编队完成日志、新航向解散、给别人的船结阵被拒。
开火测试覆盖：射程/冷却/弹药/编队中禁止开火、多船部分失败、飞行 tick 换算、命中圆、四档穿深、鱼雷命中扣血。

## 已知边界

- 只有主炮与鱼雷两种武器，暂无双联装/齐射数量差异
- 客户端没有属性表，射程高亮用点成本粗估，真正裁决在服务端
- 命中判定用圆形碰撞体，未做舰体朝向投影
- 沉没的船直接从同步里移除（暂无残骸）
