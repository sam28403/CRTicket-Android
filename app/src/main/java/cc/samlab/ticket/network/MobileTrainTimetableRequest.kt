package cc.samlab.ticket.network

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import okhttp3.FormBody
import org.json.JSONObject

internal const val MOBILE_TRAIN_TIMETABLE_PATH = "/wxxcx/wechat/main/travelServiceQrcodeTrainInfo"

internal fun mobileTrainTimetableForm(payload: String): FormBody {
    require(payload.length <= 128)
    val parameters = JSONObject(payload)
    val train = parameters.getString("trainCode")
    val date = parameters.getString("startDay")
    require(Regex("[A-Z]?\\d{1,5}").matches(train) && Regex("\\d{8}").matches(date))
    require(LocalDate.parse(date, DateTimeFormatter.BASIC_ISO_DATE).year in 1..9999)
    return FormBody.Builder().add("trainCode", train).add("startDay", date).build()
}
