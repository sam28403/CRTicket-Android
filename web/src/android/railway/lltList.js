import { clockMinutes } from './clock.js'
import { matchingTrainRecord } from '../../utils/trainQueryRecord.js'

const dayMs = 86400000
const categories = ['X', 'G', 'T', 'K', 'D', 'C', 'S', 'Z', 'N', 'V', 'Y']

export function validListDate(date) {
  if (typeof date !== 'string' || !/^\d{4}-\d{2}-\d{2}$/.test(date)) return false
  const parsed = new Date(`${date}T00:00:00Z`)
  return Number.isFinite(parsed.getTime()) && parsed.toISOString().slice(0, 10) === date
}

export function runsOnDate(schedule, date) {
  // 缺少日期元数据时不能把记录当作每天开行。
  if (!schedule?.startDate || !schedule.endDate) return false
  if (date < schedule.startDate || date > schedule.endDate) return false
  if (!schedule.rule) return true
  const days = (
    Date.parse(`${date}T00:00:00Z`) - Date.parse(`${schedule.startDate}T00:00:00Z`)
  ) / dayMs
  return Math.floor(schedule.rule.mask / 2 ** (days % schedule.rule.period)) % 2 === 1
}

export function findLltTrainCandidates(database, train, date, includeNotRunning = false, exactOnly = false) {
  const exact = database.trains.get(train)
  if (exact && (includeNotRunning || runsOnDate(exact.schedule, date))) return [exact]
  // 完整记录号和方案后缀仍须精确匹配，单车次才按沿途车次号查找。
  if (exactOnly || !/^[A-Z]?\d{1,5}$/.test(train)) return []
  return [...database.trains.values()].filter(item => {
    if (!includeNotRunning && !runsOnDate(item.schedule, date)) return false
    return matchingTrainRecord(train, item.train)
  })
}

function sortKey(train) {
  const first = train.split('/')[0]
  const prefix = first.match(/^[A-Z]/)?.[0]
  const category = categories.indexOf(prefix)
  return [
    category >= 0 ? category : categories.length,
    Number(first.match(/\d+/)?.[0] || 0),
  ]
}

export function compareTrains(a, b) {
  const left = sortKey(a.train)
  const right = sortKey(b.train)
  return left[0] - right[0]
    || left[1] - right[1]
    || a.train.localeCompare(b.train, 'en', { numeric: true })
}

export function isNonAcTrain(item) {
  return /^[VY]/.test(item.train) && [48, 49, 50].includes(item.trainTypeCode)
}

export function listLltTrains(database, date, includeNotRunning = false) {
  const rows = []
  for (const item of database.trains.values()) {
    const running = runsOnDate(item.schedule, date)
    if (!running && !includeNotRunning) continue
    const row = lltTrainSummary(item)
    if (!running) row.notRunning = true
    if (isNonAcTrain(item)) row.noAirConditioning = true
    rows.push(row)
  }
  rows.sort(compareTrains)
  return { date, version: database.version, total: rows.length, trains: rows }
}

export function lltTrainSummary(item) {
  const first = item.stops[0]
  const last = item.stops.at(-1)
  const elapsed = first.departure && last.arrival
    ? (last.arrivalDay - (first.departureDay || 0)) * 1440
      + clockMinutes(last.arrival) - clockMinutes(first.departure)
    : null
  const duration = elapsed == null || elapsed < 0
    ? null
    : `${String(Math.floor(elapsed / 60)).padStart(2, '0')}:${String(elapsed % 60).padStart(2, '0')}`
  return {
    train: item.train,
    from: first.station,
    to: last.station,
    duration,
    stationCount: item.stops.length,
    mileage: last.mileage,
  }
}

