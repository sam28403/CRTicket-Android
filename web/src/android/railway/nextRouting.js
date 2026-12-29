import { isNonAcTrain } from './lltList.js'
import { queryLltRouting } from './lltRouting.js'

export function nextRoutingTrain(database, train, date) {
  if (!database.routing) return null
  const route = queryLltRouting(database, train, date).groups[0]
  if (!route?.rows.length) return null
  const index = route.rows.findIndex(row => row.highlighted)
  if (index < 0) return null
  const next = route.rows[(index + 1) % route.rows.length]
  const record = database.trains.get(next.detailTrain)
  return record && isNonAcTrain(record) ? { ...next, noAirConditioning: true } : next
}
