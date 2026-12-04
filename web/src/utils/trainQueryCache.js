// Each visited query keeps its completed result; the Query button still fetches afresh.
export function createTrainQueryCache(limit = 16) {
  const entries = new Map()
  const key = (train, date, source, dataset, includeNotRunning) => JSON.stringify([
    String(train || '').trim().toUpperCase(), date, source === 'llt' ? 'llt' : '', dataset || '',
    source === 'llt' && includeNotRunning === true,
  ])
  return {
    clear() { entries.clear() },
    get(train, date, source, dataset, includeNotRunning) {
      return entries.get(key(train, date, source, dataset, includeNotRunning))
    },
    set(train, date, source, snapshot, dataset, includeNotRunning) {
      const id = key(train, date, source, dataset, includeNotRunning)
      entries.delete(id)
      entries.set(id, snapshot)
      if (entries.size > limit) entries.delete(entries.keys().next().value)
    },
  }
}
