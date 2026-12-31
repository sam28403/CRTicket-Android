import { isValidTrainNumber } from '../../utils/trainNumberRules.js'
import { invalidOnlineTrain } from '../../utils/trainQueryValidation.js'
import { matchingTrainRecord } from '../../utils/trainQueryRecord.js'
import stationData from '../../station_name.js'
import { isTrainQueryDateInRange, trainQueryRange } from '../../utils/trainQueryDate.js'
import { normalizeStationName } from '../../utils/stationName.js'
import { fallbackDatabase } from './timetables/supplements.js'
import { lltTrainDetail } from './lltDetail.js'
import { loadLltDatabase } from './lltLoader.js'
import { clockMinutes } from './clock.js'
import { queryLcrTimetable } from './lcrTimetable.js'
import { combineTrainResults, lcrTrainDetail } from './timetables/lcrOffline.js'
import { findInternationalDomesticRecord, internationalTrainDetail } from './internationalTrain.js'
import { runsOnDate } from './lltList.js'
import { unrestrictedDateSelection } from '../dateSelection.js'
import { fetchMobileTrainTimetable } from './mobileTrainTimetable.js'

const origin = 'https://kyfw.12306.cn'
const stationCodes = new Map(stationData.split('@').filter(Boolean).map(row => {
  const fields = row.split('|')
  return [normalizeStationName(fields[1]), fields[2]]
}))

export function validateTrainQuery({ train, date }, now = Date.now()) {
  if (!isValidTrainNumber(train)) {
    return invalidOnlineTrain
  }
  if (typeof date !== 'string' || !/^\d{4}-\d{2}-\d{2}$/.test(date)) return '请选择始发日期'
  const parsed = new Date(`${date}T00:00:00Z`)
  if (date.startsWith('0000-') || !Number.isFinite(parsed.getTime()) || parsed.toISOString().slice(0, 10) !== date) {
    return '始发日期无效'
  }
  if (!unrestrictedDateSelection() && !isTrainQueryDateInRange(date, now)) {
    return '请选择今天前 2 天至后 14 天内的始发日期'
  }
  return ''
}

export function matchesTrain(code, train) {
  const parts = String(code || '').toUpperCase().split('/')
  const prefix = parts[0].match(/^[A-Z]+/)?.[0] || ''
  return parts.some(part => part === train || (/^\d+$/.test(part) && `${prefix}${part}` === train))
}

export function normalizeStops(rows, train) {
  if (!Array.isArray(rows) || rows.some(row => !row || typeof row.station_name !== 'string')) {
    throw new Error('车次数据格式发生变化，请稍后重试')
  }
  const clock = value => /^([01]\d|2[0-3]):[0-5]\d$/.test(value) ? value : null
  let day = 0
  let previousTime = null
  return rows.map((row, index) => {
    const arrival = index === 0 ? null : clock(row.arrive_time)
    const departure = index === rows.length - 1 ? null : clock(row.start_time)
    const stay = arrival && departure ? (clockMinutes(departure) - clockMinutes(arrival) + 1440) % 1440 : null
    if (arrival && previousTime != null && clockMinutes(arrival) < previousTime) day++
    // 官网提供累计跨日数；备用接口无该字段时按沿途时刻回绕推导。
    if (index > 0 && /^\d+$/.test(String(row.arrive_day_diff ?? ''))) day = Number(row.arrive_day_diff)
    const arrivalDay = day
    if (arrival && departure && clockMinutes(departure) < clockMinutes(arrival)) day++
    if (departure || arrival) previousTime = clockMinutes(departure || arrival)
    return {
      no: row.station_no || String(index + 1), train: row.station_train_code || train,
      station: row.station_name, arrival, departure, stay,
      arrivalDay, departureDay: day, mileage: null,
    }
  })
}

function onlineAirConditioning(train, serviceType) {
  return /^[VY]/.test(train) && (serviceType === '0' || serviceType === 0)
    ? { noAirConditioning: true }
    : {}
}

// 主查询参数来自 queryTrainInfo_js.js；备用查询按照用户提供的 lltskb_query.py。
async function query12306(train, date, fetchImpl) {
  const signal = AbortSignal.timeout(25000)
  const headers = {
    Referer: `${origin}/otn/queryTrainInfo/init`,
    'User-Agent': 'Mozilla/5.0',
    Accept: 'application/json',
  }
  async function get(url) {
    const response = await fetchImpl(url, { headers, signal, redirect: 'error' })
    if (!response.ok) throw new Error(`查询服务返回 HTTP ${response.status}`)
    const body = await response.json()
    if (body.status === false || (body.httpstatus && body.httpstatus !== 200)) throw new Error('12306 暂未提供查询数据，请稍后重试')
    return body
  }
  const search = await get(`https://search.12306.cn/search/v1/train/search?${new URLSearchParams({
    keyword: train,
    date: date.replaceAll('-', ''),
  })}`)
  if (!Array.isArray(search.data)) throw new Error('12306 车次搜索返回格式异常')
  const candidates = search.data.filter(item => matchesTrain(item.station_train_code, train))
  if (!candidates.length) return { stops: [], source: '12306', warnings: [] }
  // 不使用模糊搜索的第一项，以免把 G1 查询成 G10。
  if (candidates.length > 1) throw new Error('该日期存在多个同名车次，暂时无法确定对应时刻表')
  const item = candidates[0]
  let rows = []
  let primaryError
  try {
    const primary = await get(`${origin}/otn/queryTrainInfo/query?${new URLSearchParams({
      'leftTicketDTO.train_no': item.train_no, 'leftTicketDTO.train_date': date, rand_code: '',
    })}`)
    if (primary.data?.message) throw new Error('12306 主查询暂不可用')
    if (!Array.isArray(primary.data?.data)) throw new Error('12306 主查询返回格式异常')
    rows = primary.data.data
  } catch (error) { primaryError = error }
  let source = '12306'
  if (!rows.length) {
    const codes = new Map(stationCodes)
    const fromStation = normalizeStationName(item.from_station)
    const toStation = normalizeStationName(item.to_station)
    if (!codes.has(fromStation) || !codes.has(toStation)) {
      const response = await fetchImpl(`${origin}/otn/resources/js/framework/station_name.js`, {
        headers,
        signal,
        redirect: 'error',
      })
      if (!response.ok) throw new Error('无法获取车站电报码')
      for (const entry of (await response.text()).split('@').slice(1)) {
        const fields = entry.split('|')
        if (/^[A-Z]{3}$/.test(fields[2])) codes.set(normalizeStationName(fields[1]), fields[2])
      }
    }
    if (!codes.has(fromStation) || !codes.has(toStation)) throw new Error('未找到始发站或终到站电报码')
    const fallback = await get(`${origin}/otn/czxx/queryByTrainNo?${new URLSearchParams({
      train_no: item.train_no, from_station_telecode: codes.get(fromStation),
      to_station_telecode: codes.get(toStation), depart_date: date,
    })}`)
    if (!Array.isArray(fallback.data?.data)) throw new Error('12306 备用查询返回格式异常')
    rows = fallback.data.data
    if (!rows.length && primaryError) throw primaryError
    source = '12306（Gist 备用方法）'
  }
  return {
    train: item.station_train_code, date, from: item.from_station, to: item.to_station,
    source, stops: normalizeStops(rows, item.station_train_code),
    ...onlineAirConditioning(item.station_train_code, rows[0]?.service_type),
    warnings: [],
  }
}

export async function queryLcrTrainInfo(train, date, loadLcr) {
  const online = await queryLcrTimetable(train, date, loadLcr).catch(() => [])
  if (online.length) return combineTrainResults(online)
  const { alternatives = [], ...primary } = lcrTrainDetail(train, date)
  return combineTrainResults([primary, ...alternatives].map(item => ({ ...item, offlineFallback: true })))
}

export async function queryTrainInfo(train, date, fetchImpl = fetch, loadDatabase = loadLltDatabase, loadLcr) {
  const international = internationalTrainDetail(train, date)
  const lcrRequest = loadLcr && queryLcrTrainInfo(train, date, loadLcr)
  let online
  let onlineError
  if (unrestrictedDateSelection() && date < trainQueryRange().min) {
    try {
      const timetable = await fetchMobileTrainTimetable(train, date, fetchImpl)
      if (timetable && (matchesTrain(timetable.code, train) ||
          timetable.rows.some(row => matchesTrain(row.station_train_code, train)))) {
        const stops = normalizeStops(timetable.rows, timetable.code || train)
        online = { train: timetable.code || train, date, from: stops[0].station, to: stops.at(-1).station,
          source: '12306', stops, warnings: [],
          ...onlineAirConditioning(timetable.code || train, timetable.serviceType),
        }
      }
    } catch {
      // 小程序暂不可用时继续走网页查询。
    }
  }
  if (!online) {
    try { online = await query12306(train, date, fetchImpl) } catch (error) { onlineError = error }
  }
  const lcr = await lcrRequest
  if (lcr?.stops.length && !online?.stops.length) return lcr

  const domestic = await resolveDomesticTrain(train, date, online, onlineError, loadDatabase, international)
    .catch(error => {
      if (international) return null
      throw error
    })
  if (international) {
    return domestic?.stops.length ? combineTrainResults([domestic, international]) : international
  }
  if (!lcr?.stops.length) return domestic
  const { alternatives = [], ...lcrPrimary } = lcr
  const lcrResults = [lcrPrimary, ...alternatives]
  if (train === 'C85' || train === 'C86') {
    const endpoints = [domestic.from, domestic.to].map(normalizeStationName)
    if (endpoints.includes('昆明') && endpoints.includes('香格里拉')) {
      return combineTrainResults([domestic, ...lcrResults])
    }
  }
  return combineTrainResults([...lcrResults, domestic])
}

async function resolveDomesticTrain(train, date, online, onlineError, loadDatabase, international) {
  let database
  try { database = await loadDatabase() } catch (error) {
    const supplements = fallbackDatabase(error, loadDatabase)
    const detail = lltTrainDetail(supplements, train, date)
    if (detail.stops.length) {
      if (!online?.stops.length) return { ...detail, offlineFallback: true }
      database = supplements
    } else {
      if (onlineError) throw onlineError
      return { ...online, warnings: [online.stops.length ? '路路通数据暂不可用，里程暂缺。' : '12306 未查到车次，路路通数据暂不可用，请稍后重试。'] }
    }
  }
  const scheduled = findInternationalDomesticRecord(database, train, date)
  if (online?.stops.length) {
    // 同一车次调图前后可能分别使用带后缀和无后缀的记录号。
    const stations = online.stops.map(stop => normalizeStationName(stop.station))
    const records = scheduled ? [scheduled] : [...database.trains.values()]
    const matched = records.filter(item =>
      item.stops.length === stations.length &&
      (scheduled || matchingTrainRecord(train, item.train)) &&
      item.stops.every((stop, index) => normalizeStationName(stop.station) === stations[index]))
    return supplementOnlineStops(online, matched, date, database.version)
  }
  const candidates = scheduled ? [scheduled] : [...database.trains.values()].filter(item =>
    /^[A-Z]?\d+(?:\/[A-Z]?\d+)*$/.test(item.train) && matchesTrain(item.train, train)
    && (!international || runsOnDate(item.schedule, date)))
  if (candidates.length === 1) {
    const offline = candidates[0]
    return { ...offline, date, from: offline.stops[0].station, to: offline.stops.at(-1).station,
      source: '路路通（离线参考）', offlineFallback: true, mileageVersion: database.version,
      warnings: [`12306 未提供时刻表，现显示路路通离线数据（${database.version}），不能确认所选日期是否开行。`] }
  }
  if (onlineError) throw onlineError
  return { ...online, warnings: candidates.length > 1 ? ['路路通存在多个同名车次，无法确定对应时刻表。'] : [] }
}

function supplementOnlineStops(online, matched, date, version) {
  const running = matched.filter(item => runsOnDate(item.schedule, date))
  const preferred = running.length ? running : matched
  const turns = preferred.length === 1 ? preferred[0].stops : []

  // 当天方案缺少里程时，仍可使用其他日期同站序的可靠里程。
  const complete = item => item.mileageReliable !== false &&
    item.stops.every(stop => stop.mileage != null)
  const current = running.filter(complete)
  const candidates = current.length ? current : matched.filter(complete)
  const reference = candidates[0]?.stops
  const consistent = reference && candidates.every(item =>
    item.stops.every((stop, index) => stop.mileage === reference[index].mileage))

  const stops = online.stops.map((stop, index) => ({
    ...stop,
    ...(turns[index]?.isTurn === true ? { isTurn: true } : {}),
    ...(consistent ? { mileage: reference[index].mileage } : {}),
  }))
  if (!consistent) {
    return { ...online, stops, warnings: ['路路通未找到站序一致且里程完整的车次记录，里程暂缺。'] }
  }
  return { ...online, stops, mileageVersion: version }
}
