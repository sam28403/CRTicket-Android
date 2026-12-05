# Android 18 Beta 1 适配

本地、CI 和正式发布构建统一使用 `platforms;android-38.0-beta1`。AGP 9.5.3 通过 `compileSdk` 的 `beta` 配置选中 SDK，`targetSdk` 使用整数 API 38，最低支持 API 26。Android 18 正式 SDK 可用后，在 `app/build.gradle.kts` 和 GitHub Actions 共用的 SDK 安装步骤中同步切换。

```powershell
.\gradlew.bat :app:assembleCi :app:assembleCiAndroidTest '-Pcrticket.testBuildType=ci'
adb install -r app/build/outputs/apk/ci/app-ci.apk
```

AGP 默认会给使用预览 SDK 编译的应用 APK 添加 `android:testOnly`。项目使用 `android.injected.testOnly=false` 覆盖这个默认值，使用户可通过普通安装方式安装应用 APK。独立的 `androidTest` APK 仍由 ADB 以测试包方式安装。

本地构建和 GitHub Actions 使用 Build Tools `37.0.0`。Google 在 Beta 1 发布说明中记录了 `38.0.0-rc1` 的构建问题。AGP 9.5.3 的验证范围到 API 37.2，因此构建仍会报告预览 SDK 警告。

图片分享已使用 `FileProvider` 与 `FLAG_GRANT_READ_URI_PERMISSION`，符合 Android 18 对分享 URI 权限的要求。列车追踪和到站提醒使用前台服务，后台服务内存限制需要通过长时间运行单独验证。

## 实机验证

2026-12-05，Pixel 8 Pro（Android 18 Beta 1）和 Pixel Tablet（Android Canary，API 37.2）均通过 `adb install -r` 安装了使用 Android 18 Beta 1 SDK 编译的 CI 包，系统报告 `minSdk=26` 和 `targetSdk=38`。每台设备各通过 13 项回归，覆盖列车追踪通知、语言资源和分享图片读取。Pixel Tablet 另通过系统分享菜单测试。

CI、离线 CI、普通正式版和离线正式版 APK 均构建通过，APK 清单均为 `targetSdk=38`，允许普通安装。普通正式版 AAB 也已构建通过。正式 APK 的生产签名和发布由 GitHub Actions 完成。

目标 API 38 的构建通过了 215 项 Debug 单元测试及 `lintCi`。单元测试包括 7 项 `LocalizationCatalogTest`，Lint 未报告翻译错误。验证日志存放于 `logs/`。

- [Android 18 SDK 设置](https://developer.android.com/about/versions/18/setup-sdk)
- [Android 18 Beta 1 发布说明](https://developer.android.com/about/versions/18/release-notes)
