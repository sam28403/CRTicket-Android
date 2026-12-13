# 开源致谢

关于页面的“开源致谢”位于“报告错误”右侧，打开 `/about/credits` 三级页面。
页面使用自适应卡片网格展示项目名称和链接，点击整张卡片调用现有外部浏览器入口。
手机和大屏均保留关于页面的导航归属及返回栈。

链接清单维护在 `ProjectCredits.kt`，依据 Gradle、网页依赖、实际数据接口及素材许可整理。
网站与数据来源不代表开源软件，也不代表项目获得其官方背书。
按钮和页面标题的译文维护在各语言的 `strings.xml` 中。`web/public/licenses` 保存 moerail 和 Konfetti 的许可文本，车速表资源目录下的 `speedometer-lib/LICENSE` 随 Leaflet 一起打包。

## 其他依赖与资料来源

以下项目在代码或数据中使用，尚未在应用内单列卡片。

- 更新说明使用 Markwon 渲染 Markdown，到站检测使用 Google Play services Location。依赖版本见 [Gradle 版本目录](../gradle/libs.versions.toml)。
- [地图源](map-sources.md)包含 OpenTopoMap，地形图的图层署名还包括 SRTM。
- [国际联运](international-timetable.md)的参考时刻来自中文维基百科各车次条目。
- [普速票价](ordinary-fare.md)使用黄河铁路网的分项表核对算法。线路查询和小测验的线路数据均来自路路通。
- 网页打包资源包含 Roboto 等字体。[字体处理脚本](../tools/optimize-fonts.py)列出源文件及输出文件。

## 应用内已列出的部分来源

车辆查询使用 [Open CRH Tracker（Li Hugang）](https://crh.lihugang.top/) 和 [rail.re](https://rail.re/)。两者也为[小测验的当日配车题](quiz.md#当日配车)提供数据。
中老铁路老挝段的在线时刻表来源 [Laos Bus Tickets](https://laosbustickets.com/train-tickets-laos/#timetable) 已列入致谢。
历史车次查询使用 [RailLog](https://raillog.top/) 提供的历史时刻表 API。

小测验的全对礼花使用 `nl.dionsegijn:konfetti-compose:2.2.0`，与 Android Easter Eggs
项目采用同一动画库。应用使用独立的粒子配置。Konfetti 的 ISC 许可随网页资产打包。
