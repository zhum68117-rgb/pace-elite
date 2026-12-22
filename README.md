# Pace Elite

本地优先的马拉松 / 耐力训练教练 App（Android）。Kotlin + Jetpack Compose + Miuix 组件。

## 功能

- **训练课表**：按目标（5km / 10km / 半马 / 全马 / 康复）、目标日期、可训练日、长课日 / 质量课日生成周期计划
- **恢复评估**：以 HRV 与静息心率相对个人基准的变化为主判断绿灯 / 黄灯 / 红灯；疼痛、主观疲劳、伤情可降低运动类型或安排休息
- **Garmin Connect 中国区**：登录、同步活动 / 健康数据 / 训练状态 / 比赛预测，推送课表到手表
- **AI 教练**：接 DeepSeek 兼容的 OpenAI 式 `/chat/completions` 接口，生成 / 动态调整课表（可选）
- **恢复记录**：每日填写静息心率、HRV、疼痛、主观疲劳、睡眠质量、备注
- **健康 / 活动详情**：心率、配速、训练负荷、肌群热图、力量训练动作

## 3.10.0 变更

- **不再预置任何个人信息**：首次启动进入引导页，姓名、目标、目标日期、训练模式、伤情、LTHR、静息心率、HRV、
  椭圆机基准阻力、计划开始日期、可训练日、长课日、质量课日全部由用户自己填写，填完整并通过校验后才能进入主界面。
- 个人资料保存统一走 `PaceStore.saveProfile()`，并带完整的合法性校验（`profileProblem`）。
- 日常记录表单为空时「保存记录」不可点（空表单不再产生记录）。
- 修复：已完成（done）的日期不再因为「未记录今天 HRV」被强行降级为恢复跑。
- 修复：睡眠时长 / 睡眠分数不再被旧的手动标记锁住，佳明有数据时跟随佳明更新。
- 测试：187 项 JVM 单元测试全部通过。


## 下载安装包

- 最新 APK：[`dist/PaceElite-v3.10.0.apk`](dist/PaceElite-v3.10.0.apk)（45.5 MB，debug 签名）
- SHA-256：`352e66e374fb4af41be618b04d3d036875b59a0f1ddbd57b4aa8661e9840c35e`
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
