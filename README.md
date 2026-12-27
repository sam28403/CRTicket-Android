# CRTicket Android

[![Web / PC Release](https://img.shields.io/github/v/release/sam28403/CRTicket?style=flat-square&label=Web%20%2F%20PC)](https://github.com/sam28403/CRTicket/releases/latest)
[![Android Release](https://img.shields.io/github/v/release/sam28403/CRTicket-Android?style=flat-square&label=Android)](https://github.com/sam28403/CRTicket-Android/releases/latest)

[![Web Deploy](https://img.shields.io/github/actions/workflow/status/sam28403/CRTicket/deploy-to-pages-repo.yml?branch=main&style=flat-square&label=Web%20Deploy)](https://github.com/sam28403/CRTicket/actions/workflows/deploy-to-pages-repo.yml)
[![PC CI](https://img.shields.io/github/actions/workflow/status/sam28403/CRTicket/desktop.yml?branch=main&style=flat-square&label=PC%20CI)](https://github.com/sam28403/CRTicket/actions/workflows/desktop.yml)
[![Android CI](https://img.shields.io/github/actions/workflow/status/sam28403/CRTicket-Android/ci.yml?branch=master&style=flat-square&label=Android%20CI)](https://github.com/sam28403/CRTicket-Android/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/actions/workflow/status/sam28403/CRTicket-Android/release.yml?style=flat-square&label=Release)](https://github.com/sam28403/CRTicket-Android/actions/workflows/release.yml)

CRTicket 是独立运行的 Android 车票工具，提供车票制作、历史记录、铁路查询、
余票监控、列车追踪和到站检测。网络请求、数据解析与本机数据管理均在设备内完成，
无需部署电脑后端或配置端口映射。

## 功能

- 制作车票，管理[本机车票历史记录](docs/ticket-history.md)，导出 PNG、PDF 和 Excel。
- 查询在线车次与余票，使用路路通离线时刻表查看车次、车站大屏和路线地图。
- 查询[中老铁路老挝段时刻](docs/lcr-timetable.md)，查看开行日历，并在适用车次切换时区。
- 查看[国际联运参考时刻](docs/international-timetable.md)，切换境内和国际线路，按所选时区导出时刻表。
- 查询[车站起售时间](docs/sale-time-query.md)，可提前 1～30 分钟接收提醒。北京时间每天 20:00 起可预约次日提醒。
- 监控余票变化并接收系统通知，点按席别切换余票数量和 12306 返回的票价。 [余票卡片票价](docs/background-monitor-verification.md#余票卡片票价)
- 按时刻表追踪列车行程，并在支持的系统上显示 Live Updates。
- 在授权后检测到访车站，发送到站通知。
- 在设置中使用[清理存储](docs/storage-cleanup.md)，按类别清理缓存和下载的离线数据库，保留个人资料和记录。
- 开启车迷工具后，可离线查询[铁路线路](docs/railway-line-query.md)的站序和累计里程，查看[历史车次](docs/help.md#历史车次查询)和[车辆担当记录](docs/vehicle-query.md)。
- 开启车迷工具后计算普速参考票价，查看含包厢硬卧上、下铺及快速滑动条的完整里程价格表。 [普速票价计算](docs/ordinary-fare.md)
- 在首页浏览[铁路旅游](docs/railway-travel.md)，离线阅读已缓存的正文和图片。
- 在车迷工具底部使用[每日小测验](docs/quiz.md)，联网校验当天数据后作答，全部作答后查看总结。
- 使用原生 Material 界面，支持手机、平板、系统动态配色、深浅色及多语言。

车票和个人设置保存在本机。卸载应用或清除应用数据前，请先导出备份。

## 全局通知

根目录的 `Announcement.md` 有内容时，可通过首页右上角的铃铛查看全局通知。文件缺失、为空或只有空白字符时，应用隐藏入口、撤销旧通知并停止后台检查。收起后，下次启动仍会显示。勾选“不再提醒”可隐藏红点并停止自动展示，重新打开通知即可取消勾选。应用启动时及后台联网时（约每 6 小时，实际时间由系统调度）检查 Android 仓库 master 分支的通知内容。正文变化后恢复提醒，并在通知权限和对应渠道开启时发送系统通知。点击系统通知可直接打开通知正文。离线时使用最近一次成功读取的内容。

## 帮助与分享

首页的“帮助”位于“设置”和“关于”之间，按功能展示常见问题、解决方法和使用规则。
页面结构和内容维护方式见 [帮助中心](docs/help.md)。
功能专题、开发说明和设备验证记录见 [项目文档](docs/README.md)。

在“关于”页右上角点按“分享”，应用会复制包含演示版、PC 版和 Android 版链接的介绍文案，并打开系统分享菜单。

## 新手引导

首次使用时，跳过备份导入后，点击首页“新手引导”卡片即可开始，点击卡片右上角的“×”可关闭邀请。引导中的功能入口可以直接打开对应页面。中途返回后，点击首页卡片或“帮助 → 新手引导”可从上次的步骤继续。跳过、完成或关闭卡片会清除进度。最后一步可以直接开关“车迷工具”，也可点击“更多设置”进入设置页。

## 备份与恢复

首次启动时，阅读并同意使用条款后进入权限授予页。可逐项授权，也可跳过并继续到备份导入页。选择“导入备份”后，可通过系统文件选择器选择手机版或网页版的 JSON 备份，再选择要恢复的内容；取消选择文件会留在提示页。选择“跳过”直接进入首页。

也可在“设置 → 数据与备份”中导出或导入 JSON 备份，文件由 Android 系统文件选择器处理。

备份默认使用密码加密，用户主动关闭加密后才导出明文。加密备份可以通过文件和密码在其他设备恢复，
不绑定设备或应用版本；新版继续支持旧版明文和既有加密格式。忘记密码无法恢复。
具体使用方式、格式兼容约定与验证方法见 [备份安全与格式](docs/backup-format.md)。

完整备份包含个人资料、外观、语言、到站检测开关、重要通知偏好、已保存的余票监控配置、
车迷工具开关、车次／车站／车辆查询历史、到访车站记录（首次到访时间及历史记录标记），
车速表记录（车号、统计、完整 GPS 坐标与暂停分段）、车票生成草稿，
以及历史记录中的车票。没有车票时也可以备份设置。

导入时会恢复备份中的设置，并将车票合并到现有记录中，跳过重复项、保留创建时间。
到访记录按车站合并，保留较早的到访时间及其历史记录标记，重复导入不会增加重复车站。
轨迹按记录 ID 合并，重复导入不会新增同一记录，也不会覆盖本机已有的同 ID 轨迹。
正在测速的记录扣除暂停时间后满一分钟且至少有一个定位点，才会导出当前快照，导入后作为历史记录，不恢复定位任务。
不足一分钟的测速记录不纳入备份。旧版完整备份缺少新增字段时，保留本机对应数据与草稿。
旧版车票备份仍可导入，且只恢复车票；完整备份导入失败时会回滚本机写入。
明文和加密备份的导入与导出均无固定文件大小上限。

系统权限、通知渠道配置、离线数据缓存、临时页面输入、待导出回执和正在运行的任务不随备份迁移。
通过设置向导恢复时，缺少必要权限的到站检测、起售闹钟和余票监控设置会跳过，保留本机原值。
从设置页手动导入时，缺少必要权限的到站检测和起售闹钟保持关闭，补齐权限后需手动开启。
已恢复的余票监控配置需要手动启动。导入结果按成功、失败和跳过分组显示。

## 项目结构

| 目录 | 用途 |
| --- | --- |
| `app/src/main/java` | Android 原生界面、网络、通知及后台服务 |
| `app/src/main/res` | Android 资源与翻译 |
| `app/src/test`、`app/src/androidTest` | 单元测试和设备测试 |
| `web/src`、`web/public` | 网页业务源码、图片、字体和许可 |
| `data` | 按日期保存的时刻表快照、中老铁路开行规则和历史数据 |
| `gradle` | 构建、版本及网页资源打包配置 |
| `.run` | 可共享的 Android Studio 运行配置 |
| `tools` | 资源打包、检查和性能测量工具 |
| `docs` | 专题说明与历史验证记录 |
| `logs` | 构建、测试、安装和排查日志 |
| `build`、`app/build` | 被 Git 忽略的报告和构建产物 |

普通构建和 CI 构建的网页资源分别位于 `app/build/generated/web-public/web` 和
`app/build/generated/web-ci/web`。到站清单位于
`app/src/main/assets/arrival-stations.json`，均由脚本生成，不纳入 Git。
本机 SDK 路径、IDE 设备选择、依赖目录、签名密钥、运行时下载的数据库和运行日志也不纳入 Git。

## 开发与构建

GitHub Actions 的 CI 构建、签名密钥设置和发布审批见 [自动构建与正式发布](docs/releases.md)。

使用 Android Studio 打开项目并完成 Gradle 同步。工具链要求以
`gradle/libs.versions.toml`、`gradle/wrapper/gradle-wrapper.properties` 和
`gradle/gradle-daemon-jvm.properties` 为准；Node.js 要求见 `web/package.json`。

首次构建前安装网页依赖：

```powershell
cd web
npm ci --allow-remote=root
cd ..
```

Android 构建会自动打包网页资源。生成调试版 APK：

```powershell
.\gradlew.bat :app:assembleDebug
```

benchmark 使用 release 优化配置和本机测试签名，保持非 debuggable。
其构建会自动打包网页资源：

```powershell
.\gradlew.bat :app:assembleBenchmark
```

APK 输出位置：

- 调试版：`app/build/outputs/apk/debug/app-debug.apk`
- benchmark：`app/build/outputs/apk/benchmark/app-benchmark.apk`

### Android Studio 安装 benchmark

在运行配置下拉框选择 **CRTicket Benchmark - Install (test signed)**，连接并授权
USB 或无线调试设备，然后点击 **Run**。配置执行 `:app:installBenchmark`，自动构建网页、
生成测试签名 benchmark APK，并安装到已连接的设备；手机和平板均支持。

这是 Gradle 安装配置，不依赖 IDE 当前选中的 build variant；连接多台设备时会安装到
所有已连接且授权的设备。安装后从设备桌面启动应用。
配置文件为 `.run/Benchmark_Install.run.xml`。

### Android Studio 安装 CI 版本

在运行配置下拉框选择 **CRTicket CI - Install (test signed)**，连接并授权调试设备，
点击 **Run**。配置执行 `:app:installCi`，自动构建网页和使用本机 debug 测试签名的
CI APK，并安装到所有已连接且授权的设备。安装后从桌面打开 **CRTicket CI**。

CI 版本包名为 `cc.samlab.ticket.ci`，可与正式版并存，应用内自动更新关闭。
配置不依赖 IDE 当前选中的 build variant，文件为 `.run/CI_Install.run.xml`；
APK 输出为 `app/build/outputs/apk/ci/app-ci.apk`。

### 版本规则

在 `gradle.properties` 中修改 `crticket.version` 管理语义版本。
将开发版的更新写入对应的 `changelogs/x.x.x.md`。升级版本时核对上一版本以来的全部更新，
已发布的日志保持不变。
更新欢迎页会读取对应版本的 Markdown 文件，详见 [更新日志维护](changelogs/README.md)。
构建会附加 Git 提交短哈希及上游版本日期，内部版本号随提交数递增。
关于页显示完整版本名称和括号内的版本数值；每次版本数值变化后，首次启动展示更新完成欢迎页。
版本计算需要完整 Git 历史；可通过以下任务查看构建版本：

```powershell
.\gradlew.bat :app:printAndroidVersion
```

构建默认从 `web/package.json` 的 `version` 读取上游日期。需要从指定的上游页面读取时，
可通过 `-Pcrticket.upstreamMainView=<文件路径>` 覆盖来源。

## 检查

```powershell
cd web
npm run test:android
npm run test:maps
npm run test:discovery
cd ..
.\gradlew.bat :app:testDebugUnitTest :app:lintDebug
.\gradlew.bat :app:assembleDebugAndroidTest
```

设备测试位于 `app/src/androidTest`，需要连接并授权 Android 设备。
`tools/smoke-*.cjs` 提供网页冒烟检查；运行依赖与各项验证范围见相应工具和 `docs`。
构建或检查日志统一保存到 `logs/`，禁止在根目录生成日志；历史归档见 [日志管理](docs/logs.md)。

## 权限与数据来源

到站检测需要 Google Play 服务、系统定位、后台位置及通知权限。
系统调度、定位精度和设备省电策略可能影响提醒时机。
列车追踪按时刻表推算位置。启用[在线正晚点追踪](docs/train-tracking-delay-refresh.md)后，会按最新预测调整到发时间。通知中的位置不代表列车的实时定位。
在线查询依赖 12306、路路通等上游服务；离线数据仅供参考，实时信息请以铁路公告为准。

车辆查询默认使用 Li Hugang，可按车次或完整车组号查询，并在结果底部逐页加载更早的担当记录。
感谢 Open CRH Tracker 提供无需 API Key 的查询接口，应用内「关于 → 开源致谢」也收录了该项目。
可切换到 rail.re 搜索车号末尾数字和车型片段。 [Open CRH Tracker](https://crh.lihugang.top/)、[rail.re](https://rail.re/)
车次卡片使用路路通对应日期的时刻表摘要，缺失字段显示为不可用。
车型车头图与首页轮播素材来自[中国动车组车型目录](https://www.china-emu.cn/Trains/ALL/)，
按车型对应关系加载。相关实现及数据边界见 [车辆查询说明](docs/vehicle-query.md)。
车辆实拍照片来自[下关站](http://www.xiaguanzhan.com/)，感谢原站及各位摄影作者；
点击照片可查看作者、拍摄信息及原始出处。实拍照片版权归拍摄者，交流转载须注明出处和作者，
禁止商业使用及短视频发布，不适用本项目的照片授权。
按车号区分头型和版本的规则及本次核对记录见 [图片核对清单](docs/vehicle-artwork-audit.md)。

## 许可

照片沿用原项目 CC BY 4.0 授权，作者为 @Sam28403，见 `web/LICENSE`。
第三方项目与数据来源见[开源致谢](docs/open-source-credits.md)。`web/public/licenses` 收录 moerail 和 Konfetti 的许可文本，未涵盖全部字体和素材。
