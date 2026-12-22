# Pace Elite

本地优先的马拉松 / 耐力训练教练 App（Android）。Kotlin + Jetpack Compose + Miuix 组件。

## 功能

- **训练课表**：按目标（5km / 10km / 半马 / 全马 / 康复）、目标日期、可训练日、长课日 / 质量课日生成周期计划
- **恢复评估**：以 HRV 与静息心率相对个人基准的变化为主判断绿灯 / 黄灯 / 红灯；疼痛、主观疲劳、伤情可降低运动类型或安排休息
- **Garmin Connect 中国区**：登录、同步活动 / 健康数据 / 训练状态 / 比赛预测，推送课表到手表
- **AI 教练**：接 DeepSeek 兼容的 OpenAI 式 `/chat/completions` 接口，生成 / 动态调整课表（可选）
- **恢复记录**：每日填写静息心率、HRV、疼痛、主观疲劳、睡眠质量、备注
- **健康 / 活动详情**：心率、配速、训练负荷、肌群热图、力量训练动作

## 3.14.0 变更

**Nothing OS 4.x 风格全量重构（全部界面统一重做）**

- **设计令牌**（`PaceNothing.kt`）：深色为基准 OLED 纯黑 `#000000`、卡片 `#111111`、抬升 `#1A1A1A`、描边 `#222222 / #333333`、次要文字 `#999999`、主文字 `#E8E8E8`；浅色为纸白 `#F5F5F5` + `#FFFFFF` 卡片；唯一强调色 Nothing Red `#D71921`（每屏最多一个红色信号：激活态 / 警示 / 破坏性操作）。
- **字体**（OFL 开源，随包内置，许可见 `licenses/`）：Space Grotesk 做正文 / UI，Space Mono 做全大写标签与数据（加宽字距），Doto 点阵字体只用于 ≥36sp 的展示数字（恢复分仪表）；中文回退系统字体。
- **图标**：统一 24×24 单线图标，1.5 描边、圆头、无填充；返回按钮为 40dp 圆形 + 细箭头。
- **组件**：1px 描边平面卡片（无阴影 / 无渐变 / 无模糊）；白墨胶囊主按钮 + 描边次按钮；反色分段控件；方形分段的进度条（2dp 缝）；点阵刻度仪表；描边 chip / 状态点。
- **底部导航**：全宽纸面 + 顶部 1px 细线；`HOME / TRAIN / COACH / ME` 全大写 Space Mono；激活项 = 显示色 + 单个红色信号点；未激活为禁用灰。
- **动效**：统一 `cubic-bezier(.25,.1,.25,1)` ease-out，去掉弹簧 / 回弹。
- **移除**：实时玻璃、模糊、渐变、光晕、流光 Tab 等旧装饰；设置页移除「实时玻璃」开关。
- 预测性返回（直连系统 `OnBackAnimationCallback`）与全部业务逻辑保持 3.13.0；187 项 JVM 单元测试通过；已在 Android 17（API 37.2）模拟器核对浅色 / 深色主题与主要页面。

## 3.13.0 变更

- **预测性返回直连系统窗口**：新增 `PaceBack.kt`，直接向 `OnBackInvokedDispatcher` 注册 Android 14+ 的 `OnBackAnimationCallback`，页面、顶栏、底部导航和 Garmin 登录叠层共享同一手势进度（拖动跟手、取消回弹、松手完成）；不再依赖 androidx.navigationevent 中间层，Android 13 用 `BackHandler` 兜底。
- **Nothing OS 风格重做**：中性石墨 / 极浅纸块底（无彩色光晕）；扁平纸块卡片（无阴影无描边）；墨黑实心胶囊主按钮；2×2 Glyph 点阵点缀；关键数字、日期和英文标签统一等宽字体；外观默认跟随系统。
- **全新底部 Tab 栏（ColorOS 17 流光 + Nothing 墨黑胶囊）**：选中项极光光斑 + 玻璃选中块，沿胶囊边缘环绕的流光彗星，横向流光扫过，选中项的 5 点 Glyph 点阵呼吸。
- **App 图标 1:1 复刻**：黑底银白跑者，含自适应图标、单色主题图标（Android 13+ 主题图标）、圆形图标与启动页；App 内的品牌标同步替换。
- **App 内图标全部重绘**：24×24 线性图标（1.85 描边、圆角端点），新增主页 / 教练图标。
- 已在 Android 17（API 37.2）与 Android 16（API 36）arm64 模拟器实测浅色 / 深色主题、预测性返回拖动 / 取消 / 完成；187 项 JVM 单元测试全部通过。

## 3.12.0 变更

- **全路径适配 Android 预测性返回手势**：普通页面、顶栏、底部导航和内容/页面背景共享同一转场进度，拖动时实时跟手、取消时自然回弹；健康指标详情改为真正的栈内页面；Garmin 全屏登录改为同窗口玻璃叠层，支持手势缩放、右移与淡出。
- **简约高级风 UI 重整**：从高饱和多色光晕收敛为暖灰 / 石墨中性底 + 深钴蓝单色强调；移除首页装饰性跑道曲线，降低阴影与玻璃染色，改为高不透明度材质、细描边和轻阴影。
- 统一卡片、按钮、分段控件、输入框聚焦态、周视图和标题栏；子页标题栏去掉重复图标，健康详情去掉重复返回入口，健康空数据图表改为紧凑空态。
- 已在 Android 16 arm64 模拟器（Pixel 8，1080×2400，420 dpi）实测浅色 / 深色主题、页面预测性返回拖动与取消、Garmin 登录叠层返回；187 项 JVM 单元测试全部通过。

## 3.11.1 变更

- 修复 `paceAction` / `paceSurface` 修饰符链丢失问题：按钮的 `fillMaxWidth` / `weight`、卡片的 `modifier` 与按压缩放现在正常生效。
- 在 Android 16 arm64 模拟器（Pixel 8，1080×2400，420 dpi）上实测浅色 / 深色主题、首次引导、首页、训练、教练、我的与设置页，并完成截图检查。

## 3.11.0 变更

- **界面视觉升级（ColorOS / Aqua Glass 风格，Compose 自绘，不依赖 OPPO 私有控件库）**：
  蓝青水光渐变背景、通透玻璃卡片、大圆角与柔光阴影、胶囊按钮/状态标签、统一图标徽章与标题栏。
- 重做首次引导页：品牌头图卡、资料完整度进度条、分段式训练模式选择、缺失项提示卡；仍然不预置任何个人信息。
- 输入框新增聚焦态高亮与柔和底色；状态标签增加指示灯；周期选择、健康时间范围、外观切换统一为分段控件。
- 训练周视图、活动列表、心率环、底部玻璃导航与卡片层级统一调整，改善深浅色主题下的对比度与触控层次。
- 保留 3.10.0 的全部资料校验与 bug 修复；187 项 JVM 单元测试全部通过。
### 3.10.0 变更

- **不再预置任何个人信息**：首次启动进入引导页，姓名、目标、目标日期、训练模式、伤情、LTHR、静息心率、HRV、
  椭圆机基准阻力、计划开始日期、可训练日、长课日、质量课日全部由用户自己填写，填完整并通过校验后才能进入主界面。
- 个人资料保存统一走 `PaceStore.saveProfile()`，并带完整的合法性校验（`profileProblem`）。
- 日常记录表单为空时「保存记录」不可点（空表单不再产生记录）。
- 修复：已完成（done）的日期不再因为「未记录今天 HRV」被强行降级为恢复跑。
- 修复：睡眠时长 / 睡眠分数不再被旧的手动标记锁住，佳明有数据时跟随佳明更新。

## 下载安装包

- 最新 APK：[`dist/PaceElite-v3.14.0.apk`](dist/PaceElite-v3.14.0.apk)（45.8 MB，debug 签名）
- SHA-256：`3cb59000d89b68a4a8d18fc24d00cd1e42a85ec2992a101c7895d0256773b9b8`
- 也可以在 [Releases](../../releases) 里下载

## 构建

需要 JDK 17、Android SDK（platform `android-37.2`、build-tools `37.0.0`、platform-tools）、Gradle 9.9.4。

```sh
# 标准版 com.pace.elite
./gradlew :app:assembleDebug

# 预览版 com.pace.elite.preview（可与标准版同时安装）
./gradlew -PpaceParallel=true :app:assembleDebug

# 单元测试
./gradlew :app:testDebugUnitTest
```

`local.properties` 里写 `sdk.dir=<Android SDK 路径>`（已在 .gitignore 中）。
如果 Maven Central 返回 429，可在 `settings.gradle.kts` 的 `dependencyResolutionManagement.repositories`
最前面加一个镜像（例如 `maven { url = uri("https://maven.aliyun.com/repository/public") }`）。

## 隐私

- 所有训练 / 恢复 / 佳明数据都只保存在本机 SharedPreferences。
- DeepSeek API Key、佳明 OAuth token 仅存本机；`exportState()` 导出时会剔除 API Key。
- 无统计、无埋点、无自建服务器。

## 说明

训练建议仅供参考，不是医疗建议。如有伤口 / 疼痛加重请停止训练并咨询医生。
