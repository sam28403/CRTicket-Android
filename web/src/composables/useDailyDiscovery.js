import { onScopeDispose, ref, shallowRef, watch } from 'vue'
import { loadLltDatabase } from '../android/railway/lltLoader.js'
import { trainQueryRange } from '../utils/trainQueryDate.js'

// Only the selected cards are persisted. A failed request never replaces a good snapshot.
export function useDailyDiscovery(kind, visible, fetchCards, failure, variant = () => '') {
  const storageKey = 'crticket-daily-' + kind
  const cards = shallowRef([])
  const day = ref(trainQueryRange().today)
  const loading = ref(true)
  const error = ref('')
  let loadedKey
  let pending
  let timer
  let disposed = false

  function key() {
    return [day.value, loadLltDatabase.archiveKey, variant()].join('/')
  }

  function restore(expected) {
    try {
      const saved = JSON.parse(localStorage.getItem(storageKey))
      if (saved?.key === expected && Array.isArray(saved.cards)) return saved.cards
    } catch { /* Storage is optional. */ }
  }

  async function refresh() {
    if (disposed || !visible() || pending || loadedKey === key()) return
    const controller = new AbortController()
    pending = controller
    loading.value = true
    error.value = ''
    let expected = key()
    try {
      await loadLltDatabase.local()
      if (disposed) return
      expected = key()
      const saved = restore(expected)
      if (saved) {
        cards.value = saved
        loadedKey = expected
        return
      }
      const date = day.value
      const mode = variant()
      const { rows, archiveKey } = await fetchCards(date, controller.signal)
      // The first download may have supplied the very database used by this request.
      if (archiveKey) expected = [date, archiveKey, mode].join('/')
      if (disposed || expected !== key()) return
      cards.value = rows
      loadedKey = expected
      try {
        localStorage.setItem(storageKey, JSON.stringify({ key: expected, cards: rows }))
      } catch { /* Keep the in-memory snapshot when storage is full. */ }
    } catch (err) {
      if (!disposed && expected === key() && err.code !== 'ERR_CANCELED') error.value = failure
    } finally {
      pending = null
      if (!disposed && expected !== key() && visible()) refresh()
      else loading.value = false
    }
  }

  function schedule() {
    clearTimeout(timer)
    day.value = trainQueryRange().today
    refresh()
    const midnight = Date.parse(day.value + 'T00:00:00+08:00') + 86400000
    timer = setTimeout(schedule, Math.max(1, midnight - Date.now()))
  }

  watch([visible, variant], schedule, { immediate: true })
  document.addEventListener('visibilitychange', schedule)
  window.addEventListener('crticket-timetable-replaced', schedule)
  window.addEventListener('crticket-archive-updated', schedule)
  onScopeDispose(() => {
    disposed = true
    pending?.abort()
    clearTimeout(timer)
    document.removeEventListener('visibilitychange', schedule)
    window.removeEventListener('crticket-timetable-replaced', schedule)
    window.removeEventListener('crticket-archive-updated', schedule)
  })
  return { cards, day, loading, error, refresh }
}
