import domestic from './llt-offline.json' with { type: 'json' }
import hangzhouNingbo from './hangzhouNingbo.js'

const records = [...domestic.trains, ...hangzhouNingbo]

export const supplementDatabase = {
  trains: new Map(records.map(item => [item.train, item])),
}

export function addSupplement(database) {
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
