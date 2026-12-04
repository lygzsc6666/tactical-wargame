# MCEF 环境搭建与踩坑记录（1.20.1 / Forge 47.x）

本文记录把 MCEF 接进 `tactical_wargame` 并跑通双向通信的完整过程，换机器或换实例时按此复现即可。

## 1. 版本矩阵

| 组件 | 版本 | 备注 |
|---|---|---|
| Minecraft | 1.20.1 | |
| Forge | 47.4.26 | 47.x 均可，实测 47.4.26 |
| MCEF | **2.1.6-1.20.1** | 必须 2.1.6，**不能用 2.1.4** |
| Java | 17 | |

### 为什么必须 2.1.6

2.1.4 的 `CefInitMixin` 里，`@Shadow` 方法名是官方名 `setScreen`，依赖 refmap 在运行时映射成 SRG `m_91152_`。在 Forge 47.4.26 的 runtime 下这次映射没有生效，导致启动直接崩：

```
Mixin apply failed mcef.mixins.json:CefInitMixin -> net.minecraft.client.Minecraft
@Shadow method setScreen ... was not located
```

2.1.6 已把该方法在字节码里直接写成 `m_91152_`，绕开 refmap，实测可正常启动。

> 验证方法：`javap -p -v` 解包 `com/cinemamod/mcef/mixins/CefInitMixin.class`，
> 2.1.4 显示 `public abstract void setScreen(...)`，2.1.6 显示 `public abstract void m_91152_(...)`。

## 2. 安装步骤

### 2.1 一次性引导（需要联网）

1. 把 `mcef-forge-2.1.6-1.20.1.jar` 放进实例的 `mods/`
2. 启动一次游戏，让 MCEF 下载 CEF 原生库到 `mods/mcef-libraries/`（约 250 MB，首次较慢）
3. 确认 `mods/mcef-libraries/windows_amd64/` 下存在 `libcef.dll`（约 203 MB）、`jcef.dll`、`jcef_helper.exe`

### 2.2 切换离线模式（推荐）

MCEF 每次启动都会重新拉一次 `windows_amd64.tar.gz.sha256`；网络抖动会导致：

```
Failed to download JCEF checksum
MCEF failed to initialize!
```

库已存在时，把 `config/mcef/mcef.properties` 改成：

```properties
use-cache=true
skip-download=true
download-mirror=https://mcef-download.cinemamod.com
user-agent=null
```

模板见 `config-examples/mcef.properties`。

### 2.3 安装模组

```powershell
# 在项目根目录执行
.\tools\install-to-instance.ps1 -Instance "D:\你的启动器\.minecraft\versions\1.20.1-Forge_47.4.26"
```

脚本会：

- 备份并替换 `mods/` 下的 `tactical_wargame-*-mcef.jar`
- 确保 `mcef-forge-2.1.6-1.20.1.jar` 存在
- 写入 `config/mcef/mcef.properties`（原文件备份为 `.bak`）

## 3. 构建

```bash
gradle build -Pmcef
```

- 默认 `gradle build` **不编译** `src/mcef/java`，也不引用 MCEF，离线 CI 安全
- `-Pmcef` 才会把 `src/mcef/java` 加入源码集，并引用 `libs/mcef/mcef-forge-2.1.6-1.20.1.jar`
- 产物：`build/libs/tactical_wargame-<ver>.jar`（含 `McefTestEntry` / `McefTestScreen`）

> 不要用 `compileOnly fg.deobf('com.cinemamod:mcef:...')` 的方式引远程仓库：
> ForgeGradle 6 解析该仓库会抛 `Could not initialize class net.minecraftforge.artifactural.api.artifact.Internal`。
> 本项目改用本地 jar。

## 4. 运行与验证

进游戏执行：

```
/mcef
```

预期：

1. 页面显示（深灰底 + 金色标题「战术兵棋推演 - MCEF 已连接」+ 黄色按钮）
2. 页面加载 1.5 秒后自动回传，页面日志出现 `→ Java: {"action":"AUTO_HELLO",...} (ack: OK)`
3. 聊天栏出现 `[MCEF] 收到前端发来的数据: Hello from Web!`
4. 按 `J` → 页面出现 `← Java: {"type":"TEST_PING","message":"来自 Java 的消息"}`
5. 点「发送测试指令」→ 页面出现 `→ Java: {"action":"TEST_CLICK",...} (ack: OK)`

五条全过，说明渲染、Java→JS、JS→Java、鼠标转发都通了。

## 5. 关键技术点

### 5.1 消息路由必须先于浏览器创建

`window.cefQuery` 是 CEF 在页面加载时注入的，`addMessageRouter` 必须在 `createBrowser` **之前**：

```java
this.installRouter();                                  // CefMessageRouter.create(config, handler)
this.browser = MCEF.createBrowser(url, false);         // 之后页面才拿得到 cefQuery
```

### 5.2 HiDPI：物理分辨率 + 页面 zoom

- 浏览器按**物理像素**创建（`GUI 尺寸 × guiScale`），否则纹理会模糊
- 页面通过 `?scale=<guiScale>` 设置 `document.documentElement.style.zoom`，把 CSS 布局缩回 GUI 尺寸
- 鼠标坐标用 GUI 坐标（`mouseX - MARGIN`），因为 zoom 后 CEF 事件坐标系就是 GUI 像素

```java
browser.resize((int) ((width - 48) * guiScale), (int) ((height - 82) * guiScale));
// URL: file:///.../mcef_test.html?scale=2
```

### 5.3 页面加载方式

`index.html` 首次打开时从 jar 复制到 `config/tactical_wargame/web/mcef_test.html`，再以 `file://` 加载。
好处：可以直接改本地 HTML 调试，无需重新打包（重新打开界面即覆盖）。

### 5.4 输入转发 API

| MC 回调 | MCEF 调用 |
|---|---|
| `mouseClicked` | `sendMousePress` + `setFocus(true)` |
| `mouseReleased` | `sendMouseRelease` |
| `mouseMoved` / `mouseDragged` | `sendMouseMove` |
| `mouseScrolled` | `sendMouseWheel(x, y, delta, 0)` |
| `keyPressed` | `sendKeyPress(keyCode, scanCode, modifiers)` |
| `keyReleased` | `sendKeyRelease` |
| `charTyped` | `sendKeyTyped(codePoint, modifiers)` |

MC 鼠标键 0/1/2（左/右/中）需要转成 CEF 的 0/2/1。

## 6. 常见问题

| 现象 | 原因 | 处理 |
|---|---|---|
| 启动崩 `@Shadow setScreen` | MCEF 2.1.4 | 换 2.1.6 |
| 界面显示「MCEF 尚未初始化」 | 校验文件下载失败 | 开 `skip-download=true` 或联网重启 |
| 页面红字 `window.cefQuery 不存在` | 路由注册晚于浏览器创建 | 先 `installRouter()` 再 `createBrowser` |
| 文字又大又糊 | 浏览器按 GUI 尺寸渲染后被放大 | 按物理像素 resize |
| 文字又小又清晰 | 物理分辨率下 CSS 字号偏小 | 页面 `zoom = guiScale` |
| 点击位置偏移 | 鼠标坐标未按 zoom 换算 | 传 GUI 坐标（不减半、不乘 scale） |

## 7. 鼠标坐标换算（v0.27.0 实测结论）

浏览器按物理像素创建（`GUI 尺寸 × guiScale`），页面用 `zoom = guiScale` 缩回布局。
CEF 的 `sendMousePress/Release/Move` 使用**视口 DIP 坐标（= 物理像素）**，因此：

```java
int px = (int) Math.round((mouseX - MARGIN) * guiScale);
int py = (int) Math.round((mouseY - MARGIN) * guiScale);
```

若只传 `mouseX - MARGIN`，点击会整体偏到左上角，表现为「点了完全没反应」。
`McefTestScreen` 的测试页按钮较大，早期掩盖了这个问题。

## 8. 配兵界面迁移记录

- 页面：`assets/tactical_wargame/web/fleet.{html,css,js}`
- Screen：`FleetSelectWebScreen`（实现 `CefMessageRouterHandler` + `FleetSelectView`）
- 灰度：`McefUiConfig.useMcefUI` 默认 true，`/mcefui` 切换，缺类自动回退
- 目录请求：Screen `init()` 里发 `C2S_RequestShipCatalogPacket`；页面加载后还会主动发 `REQUEST_DATA` 兜底