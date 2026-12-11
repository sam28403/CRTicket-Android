import { normalizeStationName } from './stationName.js'
import { isVientianeStation, shiftClock, timeZoneOffsets } from './stationTimeZone.js'
import { lcrText } from './lcrText.js'
import { internationalText } from './internationalText.js'

const trainTimeZones = [
  { value: 'local', label: lcrText.local },
  { value: 'beijing', label: lcrText.beijing },
  { value: 'vientiane', label: lcrText.vientiane },
]

function internationalTrainTimeZones(zone) {
  return [
    ...trainTimeZones.slice(0, 2),
    { value: zone, label: internationalText[zone] },
  ]
}

export function trainTimeZoneSettings(result) {
  if (!result?.stops?.length) return null
  if (result.foreignTimeZone) {
    return { options: internationalTrainTimeZones(result.foreignTimeZone), defaultZone: 'local' }
  }

  const laosStops = result.stops.filter(stop => isVientianeStation(stop.station)).length
  if (laosStops === 0) return null
  if (laosStops === result.stops.length) {
    return { options: trainTimeZones.slice(1), defaultZone: 'vientiane' }
  }
  return { options: trainTimeZones, defaultZone: 'local' }
}

function shiftStop(stop, offset) {
  const arrivalDay = stop.arrivalDay ?? 0
  const departureDay = stop.departureDay ?? (
    arrivalDay + Number(Boolean(stop.arrival && stop.departure && stop.departure < stop.arrival))
  )
  const arrival = stop.arrival && shiftClock(stop.arrival, arrivalDay, offset)
  const departure = stop.departure && shiftClock(stop.departure, departureDay, offset)

  return {
    ...stop,
    arrival: arrival ? arrival.clock : stop.arrival,
    arrivalDay: arrival ? arrival.day : arrivalDay,
    departure: departure ? departure.clock : stop.departure,
    departureDay: departure ? departure.day : departureDay,
  }
}

export function trainStopsInTimeZone(stops, zone, sourceZone = 'beijing') {
  if (sourceZone === 'local') {
    const offset = timeZoneOffsets[zone]
    return Number.isFinite(offset)
      ? stops.map(stop => shiftStop(stop, offset - stop.utcOffsetMinutes))
      : stops
  }
  const sourceOffset = timeZoneOffsets[sourceZone] ?? timeZoneOffsets.beijing
  if (zone === 'beijing' || zone === 'vientiane') {
    const offset = timeZoneOffsets[zone] - sourceOffset
    return offset ? stops.map(stop => shiftStop(stop, offset)) : stops
  }

  // 包含两个口岸时按站序识别老挝段，包括站名表尚未收录的停靠站。
  const stations = stops.map(stop => normalizeStationName(stop.station))
  const mohan = stations.indexOf('磨憨')
  const boten = stations.indexOf('磨丁')

  return stops.map((stop, index) => {
    const inLaos = mohan >= 0 && boten >= 0
      ? (boten > mohan ? index >= boten : index <= boten)
      : isVientianeStation(stations[index])
    const offset = timeZoneOffsets[inLaos ? 'vientiane' : 'beijing'] - sourceOffset
    return offset ? shiftStop(stop, offset) : stop
  })
}
