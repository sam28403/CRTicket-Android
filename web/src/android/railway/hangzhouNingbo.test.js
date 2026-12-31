import test from 'node:test'
import assert from 'node:assert/strict'
import services from './timetables/hangzhouNingbo.js'
import { runsOnDate } from './lltList.js'
import { supplementDatabase } from './lltLoader.js'
import { queryStation } from './station.js'
import { resolveOfflineTrainDetail } from './api.js'

test('杭绍甬补录车次及开行日期', () => {
  const expected = ['C387', ...Array.from({ length: 12 }, (_, i) => `C${389 + i}`)]
  assert.deepEqual(services.map(item => item.train), expected)
  for (const item of services) {
    assert.equal(supplementDatabase.trains.get(item.train), item)
    assert.equal(runsOnDate(item.schedule, '2026-12-28'), true)
    assert.equal(runsOnDate(item.schedule, '2026-12-27'), false)
    assert.ok(item.stops.length >= 2)
    assert.equal(item.stops[0].mileage, 0)
  }
})

test('路路通不可用时车站大屏使用当天补录时刻', async () => {
  const unavailable = async () => { throw new Error('离线') }
  const result = await queryStation({ name: '钱清' }, '2026-12-28', {
    loadDatabase: unavailable,
  })
  assert.ok(result.trains.some(row => row.train === 'C387'))
  const detail = resolveOfflineTrainDetail(supplementDatabase, 'C387', '2026-12-28')
  assert.equal(detail.stops[0].station, '钱清')
})
