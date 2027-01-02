import { useDailyDiscovery } from './useDailyDiscovery.js'
import { computed, onBeforeUnmount, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import api, { timetableTimeout } from '@/api.js'
import {
  addStationHistory, busyStationPicks, dailyStationPicks, stationDiscoveryDates, stationSummaryNow,
} from '@/utils/stationDiscovery.js'
import { stationClock } from '@/utils/stationTimeZone.js'
import { stationLocation } from '@/utils/stationNavigation.js'

const historyKey = 'crticket-station-query-history'

export function useStationDiscovery(now) {
  const route = useRoute()
  const router = useRouter()
  const history = ref([])
  function restoreHistory() {
    history.value = []
    try {
      const saved = JSON.parse(localStorage.getItem(historyKey) || '[]')
      if (Array.isArray(saved)) {
        history.value = saved.slice().reverse().reduce((items, name) =>
          addStationHistory(items, name), [])
      }
    } catch { /* History is optional. */ }
  }
  restoreHistory()
  window.addEventListener('crticket-backup-restored', restoreHistory)
  function record(name) {
    history.value = addStationHistory(history.value, name)
    try { localStorage.setItem(historyKey, JSON.stringify(history.value)) } catch { /* Optional. */ }
  }
  function clearHistory() {
    history.value = []
    try { localStorage.removeItem(historyKey) } catch { /* Optional. */ }
  }
  function open(name) { router.push(stationLocation(name)) }

  const { cards, loading, error, refresh } = useDailyDiscovery(
    'stations',
    () => route.path === '/station' && !route.query.station,
    async (date, signal) => {
      const { vientianeDate } = stationDiscoveryDates()
      const { data } = await api.get('/station/discovery', {
        params: { date, vientianeDate, discovery: 1 }, timeout: timetableTimeout, signal,
      })
      if (!data.success || data.date !== date) throw new Error('读取失败')
      const stations = data.stations || []
      const picks = dailyStationPicks(stations, date + (data.archiveKey || ''))
      const rows = [busyStationPicks(stations), picks]
      return { rows, archiveKey: data.archiveKey }
    },
    '车站推荐暂时无法加载',
  )
  const minute = computed(() => Math.floor(now.value / 60000) * 60000)
  function summarize(row) {
    const clock = stationClock(minute.value, row.station)
    return stationSummaryNow(row.nextDay?.date === clock.date ? row.nextDay : row, clock.time)
  }
  const busy = computed(() => (cards.value[0] || []).map(summarize))
  const recommendations = computed(() => (cards.value[1] || []).map(summarize))
  onBeforeUnmount(() => window.removeEventListener('crticket-backup-restored', restoreHistory))
  return { history, busy, recommendations, loading, error, record, clearHistory, open, refresh }
}
