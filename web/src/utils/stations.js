import stationData from '../station_name.js'
import supplements from '../station_supplements.js'

function readStations(data) {
  return data.split('@').filter(Boolean).map(row => {
    const [code, name, telecode, en, abbr, sequence, cityCode, city] = row.split('|')
    return { code, name, telecode, en, abbr, sequence, cityCode, city }
  })
}

const official = readStations(stationData)
const officialNames = new Set(official.map(station => station.name))
const additional = readStations(supplements).filter(station => !officialNames.has(station.name))

export function parseStations({ officialOnly = false } = {}) {
  return officialOnly ? [...official] : [...official, ...additional]
}

export function stationMatches(catalog, query) {
  if (!query) return []
  const keyword = query.toLowerCase()
  const exact = []
  const partial = []
  for (const station of catalog) {
    if (station.code === keyword) {
      exact.push(station)
    } else if (partial.length < 50 && (
      station.name.includes(query) || station.abbr.includes(keyword) || station.en.includes(keyword)
    )) {
      partial.push(station)
    }
  }
  return exact.concat(partial).slice(0, 50)
}
