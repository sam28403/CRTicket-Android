# 自动构建与发布

## 首次配置 GitHub

先在仓库 Settings → Environments 创建 `release` 环境，再推送版本标签。
添加 Required reviewers，选择自己的 GitHub 账号；关闭 Prevent self-review，
以便批准自己触发的发布。若界面支持，关闭管理员绕过审批。
Deployment branches and tags 选择 Selected branches and tags，仅添加标签规则 `v*`。
公开仓库可使用此审批功能。

必须手动启用 Required reviewers。发布任务会核对 `release` 环境的审批记录，
缺少批准记录时会停止。正式版和预发布版共用这个环境。

在该环境的 Secrets 中添加：

| 名称 | 内容 |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | 已有签名密钥库文件的 Base64 内容 |
| `ANDROID_KEYSTORE_PASSWORD` | 密钥库密码 |
| `ANDROID_KEY_ALIAS` | 密钥别名 |
| `ANDROID_KEY_PASSWORD` | 密钥密码 |

在该环境的 Variables 中添加 `ANDROID_SIGNING_CERT_SHA256`，
填写原有正式签名证书的 SHA-256 指纹，可含冒号。
发布脚本会验证独立 APK 和 APKS 内每一个 APK 的签名与此指纹一致。
密钥库文件、密码和 Base64 内容不得提交到仓库或写入构建日志。

Windows PowerShell 中将密钥的 Base64 内容复制到剪贴板，然后粘贴进 Secret：

```powershell
$keyPath = 'D:\安全目录\release.jks'
[Convert]::ToBase64String([IO.File]::ReadAllBytes($keyPath)) | Set-Clipboard
```

填写后清空剪贴板，并留意系统剪贴板历史和同步功能：

```powershell
Set-Clipboard -Value ''
```

用 JDK 的 keytool 查询证书指纹，按提示输入密码：

```powershell
keytool -list -v -keystore 'D:\安全目录\release.jks' -alias '你的别名'
```

确认指纹对应之前分发的正式版，而非调试密钥。密钥需自行离线备份。
仓库需允许 Actions 运行；发布任务通过 `GITHUB_TOKEN` 的 `contents: write`
权限发表 Release，无需额外配置个人访问令牌。

## CI 版本

CI 和发布构建使用 Android Command-line Tools 22.0（构建号 15859902）和 Build Tools `38.0.0-rc2`。
CI 下载产物和正式发布产物均使用 `platforms;android-38.0-beta2` 编译。
配置及安装方法见 [Android 18 Beta 2 适配](android-18-beta.md)。

每次分支推送、Pull Request 和手动运行 Android CI 都会执行网页测试、
Android 单元测试、Lint 并构建 CI APK，产物在 Actions 的 Artifacts 中保留 14 天。
只在本地提交而没有推送不会触发构建。

起售时刻表按LF标准换行计算车站目录指纹，跨Windows与Linux构建复用相同快照；
仅换行不同不会触发联网下载。车站目录内容变化时仍须刷新完整官方起售表，
刷新失败则保留旧文件并中止构建。此同步检查的回归测试纳入`test:android`。

2026-10-27修复运行`40452980487`中的跨平台指纹差异：该运行在网页资源打包后
因误触发12306下载而连接超时。修复后本地249项网页测试、172项Android单元测试、
`lintCi`与CI APK构建通过；构建任务与CI一致（本地附加`--offline`）。日志保存在
`logs/archive/build/logs/ci-40452980487-web-tests.log`与`logs/archive/build/logs/ci-40452980487-android-verification.log`。
此记录不代表原GitHub运行已重跑通过。

CI 应用 ID 为 `cc.samlab.ticket.ci`，使用调试签名，可与正式版同时安装。
托管 Runner 的调试密钥可能随运行变化，CI 包覆盖安装可能需要先卸载旧 CI 包。
CI 和 PR 不读取正式签名 Secrets。设备测试不包含在此流程内。
两条工作流均运行 debug 变体的共享单元测试，分别对 CI 和 release 变体执行 Lint。

## 发布版本

1. 在 `gradle.properties` 设置 `crticket.version`，并准备 `changelogs/X.Y.Z.md`。
2. 完成提交并推送，确保 CI 通过。
3. 在同一个提交创建并推送版本标签：

```powershell
$property = Select-String -Path gradle.properties -Pattern '^crticket\.version=(.+)$'
$version = $property.Matches[0].Groups[1].Value.Trim()
git tag "v$version"
git push origin "v$version"
```

标签须为 `vX.Y.Z`，并与该提交的 `crticket.version` 相同。
对应的 `changelogs/X.Y.Z.md` 必须存在且非空，Release 正文直接使用该文件的全部 Markdown 内容，
不使用 GitHub 自动生成的提交记录。推送标签前先确认版本日志内容已经定稿。
Android Release 先执行测试、Lint，构建未签名 APK、AAB 并保存混淆映射。
构建成功后，进入 Actions 中对应的运行，点击 **Review deployments**，勾选 `release`。

- 发布正式版时将备注留空，或填写 `release`，再点击 **Approve and deploy**。
- 发布预发布版时在 **Leave a comment** 填写 `prerelease` 或 `pre-release`，再点击 **Approve and deploy**。
  GitHub 会标记为 **Pre-release**，现有正式版继续作为 **Latest**。

备注使用单个关键词，忽略大小写和首尾空白。工作流发现无法识别的备注或同一运行的批准记录指定了不同类型时会停止。
重跑同一运行时沿用原发布类型。预发布版继续使用 `vX.Y.Z` 标签和同一份更新日志。

获批后才读取签名密钥，签名 APK，并用固定版本 bundletool 从 AAB 生成 APKS。
签名校验通过后自动创建 Release 草稿、上传附件，最后转为公开发布。

附件为 `CRTicket-vX.Y.Z.apk`、`CRTicket-vX.Y.Z.apks` 和 `SHA256SUMS.txt`。
APK 可以直接安装，APKS 是按设备配置拆分的 APK 集合，可通过 bundletool 或兼容安装器安装。
未签名 AAB 和混淆映射保留在 Actions 的 `unsigned-release` artifact 中 14 天，
如需长期排查混淆堆栈，请及时另行保存 mapping.txt。

如上传失败而留下草稿，先检查并删除该草稿，再重跑失败任务。
已公开的版本不要重复发表或移动标签，应递增版本号。

签名校验兼容旧版 `Signer #1` 和 Build Tools 37 的 `V2 Signer`、`V3 Signer`
证书输出格式。读取不到证书时停止；每个签名证书都必须匹配配置的 SHA-256 指纹。
证书指纹与 APK 文件的 SHA-256、证书公钥 SHA-256 是不同值，不可混用。
指纹不匹配时日志会显示预期值和实际证书值，二者均为公开证书信息，不包含私钥。

工作流和脚本取自发布标签对应的提交。修复主分支后，重跑旧标签任务仍使用旧脚本。
若该版本尚未公开发布，需要确认后将标签改到修复提交并重新触发；
已公开发布的版本应使用新版本号和新标签。

Android versionName 继续采用项目原有的版本号、Git 提交与上游日期组合。
versionCode 根据完整 Git 历史计数，因此 checkout 使用 `fetch-depth: 0`。
正式发布沿同一主分支推进，避免重写历史导致 versionCode 倒退。
构建默认从仓库内 `web/package.json` 的 `version` 获取上游日期，
仍可通过 Gradle 的 `-Pcrticket.upstreamMainView=...` 显式覆盖来源。

签名步骤结束后会删除 Runner 临时目录中的密钥和密码文件。
保护主分支、版本标签和工作流文件的修改权限，仅批准自己信任的发布提交。

## 工具和 IDE 配置

网页构建要求 Node.js 24.11.0 或更新版本，CI 使用 Node.js 26。安装网页依赖时使用 `npm ci --allow-remote=root --prefix web`，允许根项目声明的 SheetJS 下载地址。
`node-version` 控制项目构建版本，Action 自身的运行时由所引用的 Action 版本决定。

`.idea` 仅跟踪 `codeStyles` 和 `inspectionProfiles`，其他 IDE 状态和本机 JDK 配置被忽略。
已经跟踪的本地配置需从 Git 索引移除，单独添加忽略规则不会停止跟踪。
本机文件保留，由 Android Studio 继续管理；共享启动配置位于 `.run`，继续纳入版本管理。

## 内置离线时刻表包

普通包继续保留，CI 额外构建 `ciOffline`，Release 额外构建 `releaseOffline`。
两者分别沿用 CI、Release 的包名、版本号及签名，可以与同渠道普通包相互覆盖安装。
CI 离线包仍使用调试签名、禁用正式更新，与正式版可以同时安装。
Android Studio 的 `CRTicket CI Offline - Install (test signed)` 配置执行
`:app:installCiOffline`，安装 CI 离线测试包。

CI 的独立 artifact 名称为 `CRTicket-ci-offline-<提交 SHA>`。
Release 新增附件 `CRTicket-vX.Y.Z-offline.apk`，纳入正式签名验证与 `SHA256SUMS.txt`；
现有 APK、APKS 保留，APKS 不含内置时刻表。

构建 `ciOffline` 或 `releaseOffline` 时，从 `data/` 中选择版本号最大的`YYYYMMDD.db`，校验数据库版本与文件名一致且包含车次，然后生成打包清单。

新增数据请按数据库版本命名并放入 `data/`，保留已有文件。也可运行 `node tools/offline-snapshot.mjs update` 从路路通下载最新数据；同版本文件内容不一致时命令会报错，避免覆盖历史数据。打包不依赖网络。SHA-256 用于核对打包内容。

首次无缓存时，离线包立即加载内置数据并在后台检查更新；已有有效缓存优先使用缓存，
不会被内置数据覆盖。清除缓存后仍可使用内置数据。普通包无内置文件时继续联网下载。
内置时刻表日期沿用查询页现有数据版本展示；数据可能随调图失效，不代表实时运行状态。
仅时刻表相关离线查询受益，其他网络功能仍需联网。
