import { hasAvailableSeat } from './seatAvailability.js'
import { matchesDepartureTime } from './trainTime.js'
import { isOrdinaryTrain } from './trainTypeRules.js'

export { isOrdinaryTrain } from './trainTypeRules.js'

export const ticketSeatColumns = [
  ['second', '二等座'],
  ['first', '一等座'],
  ['premiumSleeper', '优选一等座'],
  ['business', '商务座'],
  ['premium', '特等座'],
  ['advancedSleeper', '高级软卧'],
  ['softSleeper', '软卧 / 动卧'],
  ['hardSleeper', '硬卧'],
  ['softSeat', '软座'],
  ['hardSeat', '硬座'],
  ['standing', '无座'],
  ['other', '其他'],
]

export function matchesTicketMonitor(row, filters, date) {
  const trains = filters.trainFilters.map(value => value.trim().toUpperCase())
  const ordinary = isOrdinaryTrain(row.train, date)
  return (
    (!trains.length || trains.includes(String(row.train).toUpperCase())) &&
    ((!filters.highSpeedOnly && !filters.ordinaryOnly) ||
      (filters.highSpeedOnly && !ordinary) ||
      (filters.ordinaryOnly && ordinary)) &&
    (!filters.selectedDepartureStations.length ||
      filters.selectedDepartureStations.includes(row.from)) &&
    (!filters.selectedArrivalStations.length ||
      filters.selectedArrivalStations.includes(row.to)) &&
    matchesDepartureTime(row.departure, filters.timeRange)
  )
}

export const watchedTicketColumns = filters => ticketSeatColumns.filter(
  ([key]) => !filters.seatFilters.length || filters.seatFilters.includes(key)
)

export const rowHasTicket = (row, columns) =>
  row.canBuy && columns.some(([key]) => hasAvailableSeat(row.seats?.[key]))
