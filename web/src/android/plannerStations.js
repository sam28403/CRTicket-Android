import { onBeforeUnmount } from 'vue'
import {
  queryOfficialStationSearch as queryStationSearch,
  officialStations as stations,
} from '../composables/useTicketShared.js'

export function usePlannerStations() {
  const codes = new Map(stations.map(station => [station.name, station.telecode]))
  window.crticketPlannerStations = query => {
    let names = []
    queryStationSearch(query, items => {
      names = items.slice(0, 8).map(item => item.value)
    })
    return { names, code: codes.get(query) }
  }
  onBeforeUnmount(() => { delete window.crticketPlannerStations })
}
