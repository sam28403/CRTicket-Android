import test from 'node:test'
import assert from 'node:assert/strict'
import { createTrainQueryCache } from './trainQueryCache.js'

test('返回上一车次恢复同一结果，日期和在线/离线来源独立', () => {
  const cache = createTrainQueryCache()
  const original = { result: { train: 'G1' } }
  cache.set('G1', '2026-10-21', 'llt', original)
  cache.set('G32', '2026-10-21', 'llt', { result: { train: 'G32' } })
  assert.equal(cache.get(' g1 ', '2026-10-21', 'llt'), original)
  assert.equal(cache.get('G1', '2026-10-22', 'llt'), undefined)
  assert.equal(cache.get('G1', '2026-10-21', ''), undefined)
})

test('手动查询的新结果替换旧结果，缓存数量有上限', () => {
  const cache = createTrainQueryCache(2)
  cache.set('G1', '2026-10-21', '', { old: true })
  cache.set('G1', '2026-10-21', undefined, { fresh: true })
  assert.deepEqual(cache.get('G1', '2026-10-21', ''), { fresh: true })
  cache.set('G2', '2026-10-21', '', {})
  cache.set('G3', '2026-10-21', '', {})
  assert.equal(cache.get('G1', '2026-10-21', ''), undefined)
})

test('切换离线停开车次可见性后不会恢复另一种设置的缓存', () => {
  const cache = createTrainQueryCache()
  const date = '2026-12-31'
  cache.set('G3', date, 'llt', { stops: [] })
  cache.set('G3', date, 'llt', { stops: ['北京南'] }, undefined, true)
  assert.deepEqual(cache.get('G3', date, 'llt'), { stops: [] })
  assert.deepEqual(cache.get('G3', date, 'llt', undefined, true), { stops: ['北京南'] })
})
