import { useTimetableVisibility } from './useTimetableVisibility.js'
import { useDailyDiscovery } from './useDailyDiscovery.js'
import { onBeforeUnmount, ref } from 'vue'
import api, { timetableTimeout } from '@/api.js'
import { trainQueryRange } from '@/utils/trainQueryDate.js'
import { addTrainHistory, dailyTrainRecommendations } from '@/utils/trainDiscovery.js'

const historyKey = 'crticket-train-query-history'

export function useTrainDiscovery(route, router) {
  const history = ref([])
  function restoreHistory() {
    history.value = []
    try {
      const saved = JSON.parse(localStorage.getItem(historyKey) || '[]')
      if (Array.isArray(saved)) {
        history.value = saved.slice().reverse().reduce((items, code) =>
          typeof code === 'string' ? addTrainHistory(items, code) : items, [])
      }
    } catch { /* Storage may be unavailable. Queries still work. */ }
  }
  restoreHistory()
  window.addEventListener('crticket-backup-restored', restoreHistory)
  function record(code) {
    history.value = addTrainHistory(history.value, code)
    try { localStorage.setItem(historyKey, JSON.stringify(history.value)) } catch { /* Optional storage. */ }
  }

  function clearHistory() {
    history.value = []
    try { localStorage.removeItem(historyKey) } catch { /* Optional storage. */ }
  }

  function open(code, row) {
    router.push({ path: '/train', query: {
      train: code,
      date: row ? recommendationDate.value : trainQueryRange().today,
      ...(row?.notRunning ? { source: 'llt' } : {}),
      ...(row?.dataset === 'lcr' ? { dataset: 'lcr' } : {}),
    } })
  }

  const showNonRunning = useTimetableVisibility()
  const {
    cards: recommendations, day: recommendationDate, loading: recommendationLoading,
    error: recommendationError, refresh,
  } = useDailyDiscovery(
    'trains',
    () => route.path === '/train' && !route.query.train,
    async (date, signal) => {
      const { data } = await api.get('/llt-trains', {
        params: { date, discovery: 1 }, timeout: timetableTimeout, signal,
      })
      if (!data.success) throw new Error('读取失败')
      return {
        archiveKey: data.archiveKey,
        rows: dailyTrainRecommendations(data.trains || [], date + (data.archiveKey || '')),
      }
    },
    '推荐暂时无法加载，请重试',
    () => showNonRunning.value,
  )
  onBeforeUnmount(() => window.removeEventListener('crticket-backup-restored', restoreHistory))
  return {
    history, recommendations, recommendationDate, recommendationLoading,
    recommendationError, record, clearHistory, open, refresh,
  }
}
