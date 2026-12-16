# 代码整理验证

## 2026-12-16 共用代码入口

Android 主源码路径从 `app/src/main/java/cc/samlab/ticket/` 起算。

| 修改场景 | 入口和职责 |
| --- | --- |
| HTTP 客户端初始化 | `network/HttpRequests.kt` 的 `newHttpClientBuilder()` 每次返回独立的构建器。各调用方继续配置自己的超时、重定向和客户端生命周期。 |
| 开行日历、历史时刻表 | `ui/trainquery/TrainOperatingDaysRepository.kt` 和 `ui/railfan/historical/HistoricalTrainRepository.kt` 负责请求构造、解析和缓存。两者通过 `awaitText()` 读取成功响应，在协程取消时取消请求。 |
| 车票生成和历史编辑 | `ui/history/TicketEditorSections.kt` 定义行程、票面和其他信息三组字段。`HistoryEditorContent.kt` 和 `ui/generator/ExpressiveGeneratorScreen.kt` 分别负责布局和页面动作，预览在 `ui/generator/GeneratorPreview.kt`。 |
| 查询页历史记录样式 | `web/src/components/discovery.css` 由 `StationBoardDiscovery.vue` 和 `TrainQueryDiscovery.vue` 分别以 scoped 样式引入。推荐卡片布局和各页动画仍在各自组件中。 |
| 实机测试执行网页脚本 | `app/src/androidTest/java/cc/samlab/ticket/WebScript.kt` 中的 `evaluateWebScript` 等待主 WebView 回调，超时为 10 秒。使用其他 WebView、超时时间或错误处理的测试保留独立实现。 |

### 回归检查

- 在项目根目录运行以下命令。构建及测试输出保存在 `logs/`。

  ```powershell
  ./gradlew.bat "-Pcrticket.testBuildType=ci" :app:testCiUnitTest :app:assembleCi :app:assembleCiAndroidTest > logs/refactor-android.log 2>&1
  ./gradlew.bat "-Pcrticket.testBuildType=ci" :app:lintCi > logs/refactor-android-lint.log 2>&1
  ```

  本轮 CI 单元测试 230 项通过，含 7 项语言资源检查。
  `HttpRequestsTest` 使用本地响应检查文本读取、HTTP 错误和请求取消，不依赖线上服务。
- 在 `web/` 运行 `node --test "src/**/*.test.js" "../tools/*.test.mjs"`。
  本轮整理前后均为 378 项通过、1 项跳过、2 项失败，其中万象车站推荐数量为 10，原断言预期 11。
- Pixel 8 Pro 和 Pixel Tablet 使用 CI 包验证历史时刻表解析、生成页时间选择、历史编辑输入校验、返回和键盘显示时的字段可达性。
  对应测试为 `HistoricalTimetableTest`、`GeneratorDeviceTest#departureTimePickerSupportsBothModes`、
  `HistoryDeviceTest#nativeEditorValidatesAndBackReturnsToHistory` 和 `HistoryKeyboardTest`。
  键盘测试通过 `WelcomeTestState` 临时准备启动状态，结束后恢复，使用独立样例且不保存车票。

## 2026-10-11 整理记录

保持整理前的功能、界面、权限流程和数据格式。

### 共用逻辑与模块

- `web/src/android/nativeCalls.js` 共用桥接回调、超时、取消和资源清理。
  HTTP、文件保存、余票通知、列车追踪、到访提醒保留原有各自的超时策略。
- `web/src/android/nativeNotifications.js` 共用通知桥接调用，保留原导出兼容入口。
- `web/src/utils/requests.js` 共用取消错误和共享查询的等待逻辑。
- `NotificationAccess.kt` 共用三类通知的权限及渠道检查。
- `ArrivalLocations.kt` 共用位置时间、精度检查，保留原有判定条件。
- `MainActivity.kt` 分离 `AndroidBridge`、`DocumentFiles`、`LocalAssetClient`、
  `WebViewLayout`，保留生命周期、外观和通知跳转协调。

手写 Kotlin、JavaScript、Vue 源码及 Android 实机测试中的代码行不超过 120 字符。
坐标表等静态数据文件不参与代码格式化。
路路通更新缓存逻辑、到访范围、定位频率、通知文案、页面模板及样式均未修改。
保留整理前工作区已有的 Material 权限弹窗改动和依赖配置。

### 验证结果

| 检查 | 结果 |
| --- | --- |
| JavaScript 回归 | 83 项通过 |
| Android 单元测试 | 27 项通过 |
| Android 编译和 lint | 构建通过，lint 0 错误 |
| 浏览器界面回归 | 首页、主题、列车追踪、大屏、到访提醒均通过 |
| Pixel 8 Pro 实机回归 | 6 项通过，Android API 37 |
| 用户数据与设置 | 实机测试前后车票、用户信息、主题及 Android 设置一致 |
| 权限及模拟定位设置 | 测试前后保持一致 |

实机覆盖桥接方法注册、按需加载通知回调、车站／余票监测／车次通知跳转、
网页资源来源限制、响应头、权限弹窗取消和确认、站点清单和通知内容。
实机测试不申请权限、不发布测试通知、不写入用户车票或设置。

实机源码：`app/src/androidTest/java/cc/samlab/ticket/RefactorReadOnlyTest.kt`。
完整日志：`logs/archive/build/verification/pixel8pro-refactor-tests.log`，`OK (6 tests)`。
JavaScript 日志：`logs/archive/build/verification/refactor-js-tests.log`。
Android 构建日志：`logs/archive/build/verification/refactor-native-final.log`。

不执行会改动设备设置或通知状态的定位模拟、主题切换及列车追踪探针。
对应业务流程在独立浏览器测试数据中回归。
