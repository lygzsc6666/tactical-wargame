param(
    [Parameter(Mandatory = $true)]
    [string]$Instance,

    [string]$ModJar = "",
    [string]$McefJar = ""
)

# 把 tactical_wargame 的 MCEF 版安装到指定 Minecraft 实例，并写好 MCEF 离线配置。
#
# 用法：
#   .\tools\install-to-instance.ps1 -Instance "D:\PCL\.minecraft\versions\1.20.1-Forge_47.4.26"

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$stamp = Get-Date -Format 'yyyyMMdd_HHmmss'

if (-not (Test-Path -LiteralPath $Instance)) {
    throw "实例目录不存在：$Instance"
}
$mods = Join-Path $Instance 'mods'
New-Item -ItemType Directory -Path $mods -Force | Out-Null

# ---- 1. 定位模组 jar ----
if ([string]::IsNullOrWhiteSpace($ModJar)) {
    $candidate = Get-ChildItem -LiteralPath $root -Filter 'tactical_wargame-*-mcef.jar' |
        Sort-Object LastWriteTime -Descending | Select-Object -First 1
    if (-not $candidate) {
        throw "项目根目录找不到 tactical_wargame-*-mcef.jar，请先执行：gradle build -Pmcef"
    }
    $ModJar = $candidate.FullName
}

# ---- 2. 定位 MCEF jar ----
if ([string]::IsNullOrWhiteSpace($McefJar)) {
    $candidate = Get-ChildItem -LiteralPath (Join-Path $root 'libs\mcef') -Filter 'mcef-forge-*.jar' |
        Sort-Object Name -Descending | Select-Object -First 1
    if ($candidate) {
        $McefJar = $candidate.FullName
    } elseif (-not (Test-Path -LiteralPath (Join-Path $mods 'mcef-forge-*.jar'))) {
        throw "找不到 mcef-forge jar，请放到 libs/mcef/ 或手动放进 $mods"
    }
}

# ---- 3. 备份并清理旧版本 ----
Get-ChildItem -LiteralPath $mods -Filter 'tactical_wargame*.jar' | ForEach-Object {
    $backup = "$($_.FullName).bak-$stamp"
    Move-Item -LiteralPath $_.FullName -Destination $backup -Force
    "备份：$($_.Name) -> $(Split-Path $backup -Leaf)"
}

# ---- 4. 安装 ----
Copy-Item -LiteralPath $ModJar -Destination $mods -Force
"安装：$(Split-Path $ModJar -Leaf)"
if ($McefJar) {
    Copy-Item -LiteralPath $McefJar -Destination $mods -Force
    "安装：$(Split-Path $McefJar -Leaf)"
}

# ---- 5. 写 MCEF 离线配置 ----
$mcefConfigDir = Join-Path $Instance 'config\mcef'
New-Item -ItemType Directory -Path $mcefConfigDir -Force | Out-Null
$props = Join-Path $mcefConfigDir 'mcef.properties'
if (Test-Path -LiteralPath $props) {
    Copy-Item -LiteralPath $props -Destination "$props.bak-$stamp" -Force
}
$template = Join-Path $root 'config-examples\mcef.properties'
if (-not (Test-Path -LiteralPath $template)) {
    throw "缺少模板：$template"
}
$utf8 = New-Object System.Text.UTF8Encoding($false)
[System.IO.File]::WriteAllText($props, [System.IO.File]::ReadAllText($template, $utf8), $utf8)
"配置：$props（skip-download=true）"

""
"完成。启动游戏后执行 /mcef 验证："
"  1) 页面显示  2) 1.5s 后自动回传  3) 按 J 反向消息  4) 点按钮回传"
