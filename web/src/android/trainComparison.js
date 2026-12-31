import { onBeforeUnmount } from 'vue'
import { native } from './platform.js'
import { loadLltDatabase } from './railway/lltLoader.js'
import { runsOnDate } from './railway/lltList.js'
import { resolveOfflineTrainDetail } from './railway/api.js'
import { lcrTrainDetail, lcrTrainRecords } from './railway/timetables/lcrOffline.js'
import { networkEnabled } from './networkFeatures.js'
import { showNonRunningTrains } from './timetableVisibility.js'
import { stationClock } from '../utils/stationTimeZone.js'
import { displayTrainCode } from '../utils/trainDisplay.js'
import { isTrainQueryDateInRange } from '../utils/trainQueryDate.js'

const shortenedRoutes = {
  Z290: { train: 'Z287', from: '杭州', to: '昆明' },
  N396: { train: 'N397', from: '济南', to: '深圳' },
  V212: { train: 'V209', from: '杭州', to: '广州白云' },
}

const lcrCandidates = lcrTrainRecords.map(item => ({ ...item, dataset: 'lcr' }))
const dayMs = 86_400_000
const dayNumber = date => Date.parse(`${date}T00:00:00Z`) / dayMs
const dateString = day => new Date(day * dayMs).toISOString().slice(0, 10)

function nextOperatingDay(schedule, today) {
  const start = dayNumber(schedule?.startDate)
  const end = dayNumber(schedule?.endDate)
  if (!Number.isFinite(start) || !Number.isFinite(end) || start > end) return null
  const anchor = Math.max(start, today)
  const period = schedule.rule?.period ?? 1
  for (let day = anchor; day <= end && day < anchor + period; day++) {
    if (runsOnDate(schedule, dateString(day))) return day
  }
  return null
}

export function comparisonTrainStatuses(database, trains, date, {
  onlineAllowed = true,
  includeNotRunning = false,
  imported = false,
  vientianeDate = date,
} = {}) {
  const indexedTrains = new Set([...trains, ...trains.flatMap(train => {
    const route = shortenedRoutes[train]
    return route ? [route.train] : []
  })])
  const candidates = new Map([...indexedTrains].map(train => [train, []]))
  function index(item) {
    if (!item.stops.length) return
    const code = displayTrainCode(item.train)
    const prefix = code.match(/^[A-Z]/)?.[0] ?? ''
    const parts = code.split('/').map(part => /^\d/.test(part) ? prefix + part : part)
    for (const part of new Set(parts)) candidates.get(part)?.push(item)
  }
  for (const item of database.trains.values()) index(item)
  if (!imported) lcrCandidates.forEach(index)

  const todayFor = item => item.dataset === 'lcr' ? vientianeDate : date
  const now = Date.parse(`${date}T00:00:00+08:00`)
  return Object.fromEntries(trains.map(train => {
    const direct = candidates.get(train)
    const shortened = shortenedRoutes[train]
    const alternate = shortened
      ? candidates.get(shortened.train).filter(item =>
        item.stops[0].station === shortened.from && item.stops.at(-1).station === shortened.to
        && !direct.includes(item))
      : []
    const items = [...direct, ...alternate]
    const destination = (item, date, source) => ({
      date, record: item.train, source,
      ...(alternate.includes(item) ? { queryTrain: shortened.train } : {}),
      ...(item.dataset === 'lcr' ? { dataset: 'lcr' } : {}),
    })
    const dates = items.flatMap(item => {
      const today = dayNumber(todayFor(item))
      const day = nextOperatingDay(item.schedule, today)
      return day === null ? [] : [{ day, daysUntil: day - today, item }]
    })
    dates.sort((a, b) => a.daysUntil - b.daysUntil || Number(b.item.train === train) - Number(a.item.train === train))
    const best = dates[0]
    if (!items.length) return [train, { state: 'missing' }]
    const state = best?.daysUntil === 0 ? 'running' : 'inactive'
    const nextDate = best && dateString(best.day)
    if (onlineAllowed && isTrainQueryDateInRange(nextDate, now)) {
      return [train, { state, ...destination(best.item, nextDate, 'online') }]
    }
    const todayCandidates = items.slice().sort((a, b) => Number(b.train === train) - Number(a.train === train))
    const todayRecord = todayCandidates.find(item => {
      try {
        if (item.dataset === 'lcr') return lcrTrainDetail(item.train, vientianeDate).stops.length > 0
        return resolveOfflineTrainDetail(database, item.train, date, { imported, includeNotRunning }).stops.length > 0
      } catch {
        return false
      }
    })
    if (todayRecord) return [train, { state, ...destination(todayRecord, todayFor(todayRecord), 'llt') }]
    if (!best) return [train, { state }]
    return [train, { state, ...destination(best.item, nextDate, 'llt') }]
  }))
}

export function useTrainComparison() {
  if (typeof native?.settingsResult !== 'function') return
  async function request({ detail: { requestId, trains } }) {
    try {
      const database = await loadLltDatabase()
      const now = Date.now()
      const { date } = stationClock(now)
      const statuses = comparisonTrainStatuses(database, trains, date, {
        onlineAllowed: networkEnabled(),
        includeNotRunning: showNonRunningTrains(),
        imported: loadLltDatabase.usingImported,
        vientianeDate: stationClock(now, '万象').date,
      })
      native.settingsResult(JSON.stringify({ id: 'train-comparison:' + requestId, statuses }))
    } catch {
      native.settingsResult(JSON.stringify({ id: 'train-comparison:' + requestId }))
    }
  }
  window.addEventListener('crticket-train-comparison-request', request)
  onBeforeUnmount(() => window.removeEventListener('crticket-train-comparison-request', request))
}
