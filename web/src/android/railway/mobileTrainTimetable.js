// 12306 小程序时刻表接口见 https://gist.github.com/ZhuRuoLing/1f56f4dfbdf76a6e412f28f527161ddc
const endpoint = 'https://mobile.12306.cn/wxxcx/wechat/main/travelServiceQrcodeTrainInfo'

function scheduleClock(value) {
  return typeof value === 'string' && /^\d{4}$/.test(value)
    ? `${value.slice(0, 2)}:${value.slice(2)}`
    : value
}

export async function fetchMobileTrainTimetable(train, date, fetchImpl) {
  const compact = date.replaceAll('-', '')
  const response = await fetchImpl(endpoint, {
    method: 'POST',
    body: { trainCode: train, startDay: compact },
    signal: AbortSignal.timeout(8000),
  })
  if (!response.ok) return null
  const { status, data } = await response.json()
  const detail = data?.trainDetail
  const stops = detail?.stopTime
  if (status !== true || data?.startTrainDate?.replaceAll('-', '') !== compact ||
      !Array.isArray(stops) || stops.length < 2) return null
  return {
    code: detail.stationTrainCodeAll || data.startTrainCode,
    serviceType: detail.serviceType ?? stops[0]?.serviceType ?? stops[0]?.service_type,
    rows: stops.map(stop => ({
      station_no: stop.stationNo,
      station_train_code: stop.stationTrainCode,
      station_name: stop.stationName,
      arrive_time: scheduleClock(stop.arriveTime),
      start_time: scheduleClock(stop.startTime),
    })),
  }
}
