import domestic from './llt-offline.json' with { type: 'json' }
import hangzhouNingbo from './hangzhouNingbo.js'
import wuhan from './wuhan.js'

const records = [...domestic.trains, ...hangzhouNingbo, ...wuhan]
const oldEnd = '2026-12-27'

function previousCode(code) {
  const number = Number(code.slice(1))
  if (number <= 1444) return 'S' + (number + 7100)
  if (number <= 1462) return 'S' + (number + 7150)
  if (number <= 1476) return 'S' + (number + 7168)
  return 'S' + (number + 7184)
}

// 只截短调图前的新城快线，保留上游更早的截止日期及后续复用车次。
function expireWuhanServices(trains) {
  for (const { train, stops } of wuhan) {
    const oldTrain = train.split('/').map(previousCode).join('/')
    const old = trains.get(oldTrain)
    if (!old || old.stops[0].station !== stops[0].station
      || old.stops.at(-1).station !== stops.at(-1).station) continue
    if (old.schedule.startDate <= oldEnd && old.schedule.endDate > oldEnd) {
      old.schedule.endDate = oldEnd
    }
  }
}

export const supplementDatabase = {
  trains: new Map(records.map(item => [item.train, item])),
}

export function addSupplement(database) {
  expireWuhanServices(database.trains)
  for (const item of records) {
    if (!database.trains.has(item.train)) database.trains.set(item.train, item)
  }
  return database
}

// 仅供查询使用，不写入缓存、不发布数据库版本，也不替代手动选择的库。
export function fallbackDatabase(error, loader) {
  if (loader.usingImported || error.name === 'AbortError') throw error
  return supplementDatabase
}
