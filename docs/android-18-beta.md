# Android 18 Beta 2 适配

本地、CI 和正式发布构建统一使用 `platforms;android-38.0-beta2`。AGP 9.6.0-rc01 通过 `compileSdk` 的 `beta` 配置选中 SDK，`targetSdk` 使用整数 API 38，最低支持 API 26。Android 18 正式 SDK 可用后，在 `app/build.gradle.kts` 和 GitHub Actions 共用的 SDK 安装步骤中同步切换。

```powershell
.\gradlew.bat :app:assembleCi :app:assembleCiAndroidTest '-Pcrticket.testBuildType=ci'
adb install -r app/build/outputs/apk/ci/app-ci.apk
```

AGP 默认会给使用预览 SDK 编译的应用 APK 添加 `android:testOnly`。项目使用 `android.injected.testOnly=false` 覆盖这个默认值，使用户可通过普通安装方式安装应用 APK。独立的 `androidTest` APK 仍由 ADB 以测试包方式安装。

本地构建和 GitHub Actions 使用 Build Tools `38.0.0-rc2`。正式发布的 APK 签名和证书校验使用同版本的 `apksigner`。AGP 9.6.0-rc01 的验证范围到 API 37.2，因此构建仍会报告预览 SDK 警告。

图片分享已使用 `FileProvider` 与 `FLAG_GRANT_READ_URI_PERMISSION`，符合 Android 18 对分享 URI 权限的要求。列车追踪和到站提醒使用前台服务，后台服务内存限制需要通过长时间运行单独验证。

## 核对编译平台

Beta 2 平台的 `build.prop` 中，SDK 为 37，代号为 `DEV`，预览版本号为 3802。因此 `aapt2 dump badging` 显示的编译平台是 37 和 `DEV`。可通过 Gradle 的 `androidComponents.sdkComponents.bootClasspath` 核实实际加载的是 `platforms/android-38.0-beta2/android.jar`。应用清单的目标 API 为 38。

## Beta 2 验证

2026-12-22，使用 Gradle 9.9.4 和 AGP 9.6.0-rc01 构建普通及离线 CI APK，两个 APK 均通过 Build Tools 38.0.0-rc2 的签名验证。Pixel 8 Pro 和 Pixel Tablet 均以 `adb install -r` 安装普通 CI 包，系统报告 `minSdk=26`、`targetSdk=38`。每台设备通过 7 项列车追踪通知测试和 5 项语言资源测试。

普通和离线正式版 APK、普通正式版 AAB 均构建通过。四个应用 APK 的目标 API 均为 38，均未标记 `testOnly`。Debug 单元测试通过 227 项，其中包括 7 项 `LocalizationCatalogTest`。`lintCi` 报告 0 个错误、197 个警告和 10 条提示。

## Beta 1 历史验证

2026-12-05，Pixel 8 Pro（Android 18 Beta 1）和 Pixel Tablet（Android Canary，API 37.2）均通过 `adb install -r` 安装了使用 Android 18 Beta 1 SDK 编译的 CI 包，系统报告 `minSdk=26` 和 `targetSdk=38`。每台设备各通过 13 项回归，覆盖列车追踪通知、语言资源和分享图片读取。Pixel Tablet 另通过系统分享菜单测试。

CI、离线 CI、普通正式版和离线正式版 APK 均构建通过，APK 清单均为 `targetSdk=38`，允许普通安装。普通正式版 AAB 也已构建通过。正式 APK 的生产签名和发布由 GitHub Actions 完成。

目标 API 38 的构建通过了 215 项 Debug 单元测试及 `lintCi`。单元测试包括 7 项 `LocalizationCatalogTest`，Lint 未报告翻译错误。验证日志存放于 `logs/`。

- [Android 18 SDK 设置](https://developer.android.com/about/versions/18/setup-sdk)
- [Android 18 发布说明](https://developer.android.com/about/versions/18/release-notes)
