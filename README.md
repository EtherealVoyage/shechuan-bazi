<div align="center">

<img src="docs/images/app-icon.svg" width="104" height="104" alt="涉川八字图标" />

# 涉川八字

**纯离线、零权限、克制专业的 Android 八字排盘工具**

公历 1600–2200 · 全球 24,351 地离线真太阳时 · 706 项离线验证 · 3.48 MiB 全架构

[![Android](https://img.shields.io/badge/Android-12%2B%20(API%2031%2B)-244F5E?style=flat-square&logo=android&logoColor=white)](https://github.com/EtherealVoyage/shechuan-bazi/releases)
[![Offline](https://img.shields.io/badge/网络-100%25%20离线-1B7A43?style=flat-square)](#隐私与零权限)
[![Permissions](https://img.shields.io/badge/权限-零敏感权限-3B6074?style=flat-square)](#隐私与零权限)
[![Size](https://img.shields.io/badge/体积-3.48%20MiB-825224?style=flat-square)](#下载与安装)
[![Tests](https://img.shields.io/badge/验证-706%20项离线测试-1B5DA6?style=flat-square)](#架构与验证)
[![License](https://img.shields.io/badge/License-Apache--2.0-5F7F9E?style=flat-square)](LICENSE)
[![Release](https://img.shields.io/badge/Release-v1.0.0-8C4A32?style=flat-square)](https://github.com/EtherealVoyage/shechuan-bazi/releases/latest)

[下载安装](#下载与安装) · [为什么不同](#为什么不同) · [核心体验](#核心体验) · [架构与验证](#架构与验证) · [历法口径](#历法口径与设计边界) · [从源码构建](#从源码构建)

</div>

---

<div align="center">

| 浅色主盘 · 宋瓷宣白 | 深色主盘 · 玄青夜釉 | 含岁运六柱 · 实时联动 |
| :---: | :---: | :---: |
| <img src="docs/images/chart-light.png" width="240" alt="浅色主盘面" /> | <img src="docs/images/chart-dark.png" width="240" alt="深色主盘面" /> | <img src="docs/images/chart-six-pillars.png" width="240" alt="含岁运六柱" /> |

<sub>真机实拍（公开示例 `2000-06-15 10:30` · 武汉市，无个人档案）</sub>

</div>

涉川八字是一款面向长期看盘与命例整理的原生 Android 工具。应用以 Kotlin、Jetpack Compose 与 Material Design 3 从零构建，核心历法与排盘逻辑独立在纯 JVM 模块 `:core` 中，不申请 `INTERNET` 或任何存储权限，所有计算与档案都留在设备本地。

## 为什么不同

许多排盘问题并不出在干支口诀本身，而出在被忽略的时间、坐标、时区与边界条件上：

| 容易出错的维度 | 常见轻量工具 / 粗糙实现 | 涉川八字的做法 |
| :--- | :--- | :--- |
| **时间粒度** | 丢弃秒数，甚至仅取整点小时 | 精确到秒，交节当刻切柱，亚秒统一向下取整 |
| **经度与真太阳时** | 不做修正，或使用固定月日简表 | 24,351 条行政驻地（GCJ-02 反算 WGS-84）+ NOAA 均时差公式 |
| **中国大陆历史夏令时** | 直接忽略，或照抄误植日期 | 核对 1986–1991 政府公文与规则提示，手动开关不越权扣减 |
| **海外时区与跳时缺口** | 默认东八区，或静默猜测不存在时刻 | 标准 IANA 历史 DST；春季跳时缺口直接拦截报错并支持手动覆盖 |
| **公农历跨度与子时** | 多限 1900–2100，写死单一派别 | 公历 `1600–2200` + `23:00` / `00:00` 早晚子时两派切换 |
| **离线地理检索** | 依赖联网接口，或查不到撤并旧地名 | 757 KB 离线索引，含 1981–2025 年 1,155 条历史旧称拼音索引 |
| **质量验证** | 无自动化测试，或仅凭少数用例目测 | **706 项离线自动化测试**（天文台对照、均时差复算、WCAG 对比度断言） |
| **隐私与体积** | 申请联网/读写权限，或打包臃肿 | 无 `INTERNET` 与存储权限、关闭云备份，全架构正式包 **3.48 MiB** |

### 四个经得起核验的细节

- **1988 年夏令时公文考据**
  不少排盘说明把 1988 年夏令时起始日误记为 4 月 10 日。本项目依据京政办发〔1988〕17 号取 **4 月 17 日**，并且只做提示、不擅自替用户扣减小时；完整六年核对见 [`docs/verification-cases.md`](docs/verification-cases.md)。
- **海外春季跳时缺口拦截**
  例如纽约 `2024-03-10 02:30` 因春季拨快跳过而在当地钟表上不存在。「自动（IANA）」模式下直接拦截报错，引导用户核对时间或手动指定冬/夏令时，不静默猜时刻。
- **757 KB 同口径全球与旧称地理库**
  中国省/市/区县行政驻地由 GCJ-02 迭代反算为 WGS-84，与 GeoNames 海外城市统一大地基准；收录 1,155 条 1981 年以来更名撤并旧称拼音，且检索排序不压过现行区县，详见 [`docs/places-data.md`](docs/places-data.md)。
- **把解盘权完整还给看盘人**
  明确不做神煞、自动断语、身强弱打分、五行百分比与“已合化”结论，只呈现无争议的历法与字面干支关系，让盘面始终安静、耐看。

## 核心体验

- **宋瓷浅深视觉与高对比度五行配色**
  浅色采用深青瓷釉顶栏配宣白页底与纯白卡片，深色采用玄青夜釉三层明暗层次；两套矿物五行色均通过 WCAG 2.1 ≥ 4.5:1 对比度自动化断言，并适配 Android 13+ 单色主题图标。
- **专业一体化盘面**
  - 3 行紧凑命主头栏（姓名/乾坤造/地区/生肖虚岁、公历与真太阳时、传统农历与前后节距离，换算明细收进 `ⓘ` 浮层）。
  - 主盘支持 **四柱 / 含岁运六柱（流年·大运·年·月·日·时）** 切换，同列对齐主星、干支大字、藏干、星运长生、自坐、每柱自身旬空与纳音。
  - 大运与流年横向滑框支持干+支双十神窄格、点选联动与一键回「今」，打开自动定位当前年份所在大运；起运栏附传统交运规律。
  - 十二节气流月横向滑框（默认展开，支持收起/展开，自动高亮当前节气流月）。
  - 宫位区含胎元、胎息、命宫、身宫及各自纳音；关系区拆分为「原局」与「岁运」两组，涵盖天干五合/四冲、地支六合/三合/三会/半三合（完整三合自动去重子集半合）、六冲/六害/三刑/自刑/六破以及岁运并临/伏吟/天克地冲。
- **本地原子档案库与双格式备份**
  仅持久化原始出生输入与标签/备注元数据，采用原子文件写入防止损坏覆盖。支持单层多标签筛选与全文检索，通过系统文件选择器（SAF，零存储权限）导入导出 **Excel 通用带 BOM UTF-8 CSV** 与 **无损 JSON**，遇同 ID 冲突可选「仅导入新增（默认）」或「覆盖同 ID」。

<div align="center">

| 真太阳时换算明细 | 离线地区与旧称搜索 | 设置与历法说明 |
| :---: | :---: | :---: |
| <img src="docs/images/chart-detail.png" width="240" alt="真太阳时换算明细" /> | <img src="docs/images/input-search.png" width="240" alt="离线地区与旧称搜索" /> | <img src="docs/images/settings.png" width="240" alt="设置与历法说明" /> |

</div>

## 架构与验证

```mermaid
flowchart LR
    UI["Compose 界面与宋瓷主题 (:app)"] --> VM["ViewModel / 原子档案与 SAF (:app)"]
    PLACES["离线地理索引 757 KB (24,351 条)"] --> VM
    VM --> CORE["纯 Kotlin/JVM 排盘引擎 (:core)"]
    CORE --> ADAPTER["TymeCalendarAdapter (单点隔离)"]
    ADAPTER --> TYME["tyme4j 1.5.4 (MIT)"]
```

- **`:core` 纯 JVM 模块**：零 Android 依赖，集中承担 `1600–2200` 校验、NOAA 均时差、中国大陆与海外 IANA 时区换算、四柱、起运、大运流年流月及字面干支关系计算。
- **离线验证体系（合计 706 项测试）**：
  - `:core:test` **643 项**（642 通过 / 1 按需生成手工对照表时启用跳过）：覆盖香港天文台（HKO）多年代节气核对、1949-10-01 甲子日柱锚点、NOAA 均时差 8 组独立复算、1986–1991 夏令时六年边界、海外 IANA 跳时缺口拦截、`1600–2200` 起止边界及岁运/流月跨年防御。
  - `:app:testDebugUnitTest` **63 项全通过**：覆盖 757 KB 地区资产体积/零重复 ID/旧称拼音排序、原子存储坏文件拒覆盖、CSV/JSON 真实日期与列数校验、浅深五行色 WCAG 2.1 ≥ 4.5:1 对比度自动化断言。

延伸阅读：
- [历法与时间边界验证基准样本](docs/verification-cases.md)（1986–1991 夏令时表、纽约跳时缺口、NOAA 8 组复算、HKO 12 节对照与五行对比度色值）
- [757 KB 离线地理库与历史旧称数据说明](docs/places-data.md)（GCJ-02→WGS-84 对齐、12 地边疆驻地抽检、直筒子市与港澳台时区隔离、旧称拼音排序）

## 下载与安装

前往 [GitHub Releases](https://github.com/EtherealVoyage/shechuan-bazi/releases) 下载最新正式签名通用安装包：

- **文件**：`shechuan-bazi-1.0.0-universal.apk`
- **体积与架构**：**3.48 MiB（3,647,196 字节）**，经 R8 混淆与资源裁剪，内置 `arm64-v8a`、`armeabi-v7a`、`x86`、`x86_64` 全架构与 Baseline Profile，兼容所有 **Android 12（API 31）及以上**设备。
- **包名**：`io.github.etherealvoyage.bazi`

### 校验信息

以下为 `v1.0.0` 正式签名通用包的实测校验指纹：

- **APK SHA-256**：`96cf682d4fe2200240ac71c117e6cff1c520a554847c688a07992bc00b9c10cc`
- **签名证书 SHA-256**：`4b5f47c53660a509ff78e1e5620b6cd7957fcc00be2176483a0be71f13a0c3d8`（`CN=Warren, O=Shechuan Bazi, C=CN`）

可通过以下命令核对下载到的 APK：

```bash
# macOS / Linux
shasum -a 256 shechuan-bazi-1.0.0-universal.apk

# Windows PowerShell
Get-FileHash .\shechuan-bazi-1.0.0-universal.apk -Algorithm SHA256
```

### 关于系统安装提示

因为这是个人开源发布的独立安装包，未上架国内应用商店，部分系统（HyperOS、HarmonyOS、ColorOS 等）可能会弹出“未知来源”或“未备案”风险提示。你可以核对上方 SHA-256 与签名指纹，确认安装后系统权限列表中**没有任何联网与存储权限**；如果仍不放心，也可以按照下方说明从源码自行编译安装。

## 隐私与零权限

- **无 `INTERNET` 权限**：无法联网，不发送任何遥测、埋点、崩溃日志或广告请求。
- **无存储权限**：导入导出全部走 Android 系统标准文件选择器（SAF），仅在你主动点选文件时获得单次读写授权。
- **关闭系统自动备份（`allowBackup="false"`）**：避免出生档案在未经同意的情况下被上传至云备份；数据迁移由你自己通过 CSV/JSON 导出控制。
- **严格校验与防损坏**：导入文件限制 10 MB 以内并校验真实公农历日期、列数与唯一 ID；本地档案文件版本不兼容或损坏时拒绝覆盖原文件。

## 历法口径与设计边界

- **节气与真太阳时**：中国大陆模式采用真太阳时与 `tyme4j` 节气值比较（与主流排盘软件常见兼容口径一致），并同时保留标准时间供核对与出生农历年计算；海外 IANA 时区按绝对 UTC 时刻对应东八区天文节气比对；直接真太阳时模式按输入时间直接判断且不扣夏令时。
- **早晚子时**：设置页支持「23:00 换日（晚子时属次日）」与「00:00 换日（早晚子时同日）」两派切换，切换后自动重算当前盘面。
- **起运与年龄**：固定采用传统按秒折算比例（3 天 = 1 年）；大运起止年份为立春所属年标签，首运虚岁按农历年差计算，流年按公历年列示并标注该年春节后虚岁。
- **明确不做**：流日、流时、神煞、旺相休囚死、人元司令分野、自动断语、合婚、身强弱/喜用神/五行百分比与“已合化”结论。本项目只做严谨的排盘呈现，不替用户下断。

## 从源码构建

### 环境要求

- JDK 17 或以上（推荐 Android Studio 内置 JBR）
- Android SDK Platform 37.2、Build-Tools 36.0.0（与 `app/build.gradle.kts` 一致）
- Gradle Wrapper 已内置（Gradle 9.6.0，配置了官方分发 SHA-256 校验）

### 常用命令

```bash
# 运行全部核心与 App 单元测试（纯离线可复现）
./gradlew :core:test :app:testDebugUnitTest

# 构建 Debug APK 与执行 Lint
./gradlew :app:assembleDebug :app:lintDebug
```

### 正式签名 Release 打包

正式签名配置仅从环境变量读取，源码中不含任何密钥库或口令。四项变量全部留空时默认生成未签名包；部分设置或文件不存在时会直接报错退出：

```bash
export BAZI_RELEASE_STORE_FILE="/path/to/your-release.p12"
export BAZI_RELEASE_STORE_PASSWORD="..."
export BAZI_RELEASE_KEY_ALIAS="your-alias"
export BAZI_RELEASE_KEY_PASSWORD="..."

./gradlew :app:assembleRelease
```

## 项目结构

```text
.
├── core/                         # 纯 Kotlin/JVM 历法与排盘计算引擎（仅封装 tyme4j 1.5.4，零 Android 依赖）
├── app/                          # Jetpack Compose 单 Activity 应用、离线地区资产、原子档案库与宋瓷主题
├── docs/
│   ├── images/                   # 应用图标与真机演示截图
│   ├── places-data.md            # 757 KB 离线地理库与历史旧称数据说明
│   └── verification-cases.md     # 历法与时间边界验证基准样本
└── .github/                      # Issue 反馈与功能建议模板
```

## 开源许可与数据致谢

本项目基于 [Apache License 2.0](LICENSE) 开源，详见 [NOTICE](NOTICE)。

> Apache-2.0 不授予“涉川八字”名称与图标的商标使用权；衍生发布请使用独立名称与标识。

| 组件 / 数据源 | 许可协议 | 用途与说明 |
| :--- | :--- | :--- |
| [tyme4j](https://github.com/6tail/tyme4j) (`1.5.4`) | MIT | 公农历、干支、节气与历法计算基础库（仅在 `TymeCalendarAdapter` 中隔离封装） |
| AndroidX / Jetpack Compose / Activity / Lifecycle | Apache-2.0 | Android 界面、生命周期与现代基础组件 |
| Kotlin / Coroutines / Serialization | Apache-2.0 | 语言运行时、异步调度与本地 JSON 编解码 |
| [AreaCity-JsSpider-StatsGov](https://github.com/xiangyuecn/AreaCity-JsSpider-StatsGov) | MIT | 中国省/市/区县行政驻地坐标（已由 GCJ-02 反算转为 WGS-84）与拼音索引 |
| [yescallop/areacodes](https://github.com/yescallop/areacodes) | CC0 1.0 | 1981–2025 年县级以上区划更名与撤并旧称别名 |
| [GeoNames](https://www.geonames.org/) (`cities15000` / `countryInfo` / `admin1CodesASCII`) | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) | 全球主要城市坐标、中英文名与 IANA 时区（经筛选人口 ≥ 25,000 并保留各国首都，重组压缩为离线索引） |

---

如果这个工具对你的学习或看盘有帮助，欢迎点一个 Star，或通过 Issue 提出严谨的历法与体验建议。
