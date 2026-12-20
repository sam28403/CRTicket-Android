import { loadLltDatabase } from './railway/lltLoader.js'
import { timetableAutoUpdate } from './networkFeatures.js'

export function initializeTimetableVersion() {
  if (window.CRTicketAndroid && timetableAutoUpdate()) {
    // Do not block the first screen or other local readers on the network.
    loadLltDatabase.fresh().catch(() => {})
  }
  window.crticketTimetableVersion = async () => {
    try { return (await loadLltDatabase()).version } catch { return null }
  }
}
