package cc.samlab.ticket.network

import cc.samlab.ticket.BuildConfig
import cc.samlab.ticket.R
import cc.samlab.ticket.i18n.appString
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

object UpstreamPolicy {
    private val timetablePath =
        Regex("""/sam28403/CRTicket-Android/master/data/[0-9]{8}\.db""")

    fun validate(value: String): HttpUrl {
        val url = value.toHttpUrlOrNull()
            ?: throw IllegalArgumentException(appString(R.string.network_error_invalid_url))
        require(url.username.isEmpty() && url.password.isEmpty() && url.fragment == null) {
            appString(R.string.network_error_url_format)
        }
        val allowed = when (url.host) {
            "mobile.12306.cn" -> BuildConfig.CI_BUILD && url.scheme == "https" && url.port == 443 &&
                url.encodedPath == MOBILE_TRAIN_TIMETABLE_PATH && url.query == null
            "laosbustickets.com" -> url.scheme == "https" && url.port == 443 &&
                url.encodedPath == "/data/laos-train-timetable.json" && url.query == null
            "search.12306.cn" -> url.scheme == "https" && url.port == 443 &&
                url.encodedPath == "/search/v1/train/search"
            "kyfw.12306.cn" -> url.scheme == "https" && url.port == 443 && (
                url.encodedPath in setOf(
                    "/otn/queryTrainInfo/query",
                    "/otn/czxx/queryByTrainNo",
                    "/otn/czxx/init",
                    "/otn/czxx/query",
                    "/otn/resources/js/framework/station_name.js",
                    "/otn/leftTicket/init"
                ) || Regex("^/otn/leftTicket/query[A-Za-z]*$").matches(url.encodedPath)
            )
            "api.github.com" -> url.isHttps && url.port == 443 &&
                url.encodedPath == "/repos/sam28403/CRTicket-Android/contents/data" &&
                url.encodedQuery == "ref=master"
            "raw.githubusercontent.com" -> url.isHttps && url.port == 443 &&
                url.query == null && timetablePath.matches(url.encodedPath)
            "down.lltskb.com" -> url.scheme == "http" && url.port == 80 &&
                url.encodedPath in setOf("/android.ver", "/an.db")
            "223.107.87.50" -> url.scheme == "http" && url.port == 8011 &&
                url.encodedPath == "/an.db"
            else -> false
        }
        require(allowed) { appString(R.string.network_error_host_not_allowed) }
        return url
    }
}
