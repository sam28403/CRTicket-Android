import assert from 'node:assert/strict'
import test from 'node:test'
import { lcrTrainDetail, listLcrStation, listLcrTrains } from './timetables/lcrOffline.js'
import { listLltStation } from './stationLlt.js'
import { createStationQuery } from './station.js'
import { stationTrainLocation } from '../../utils/stationNavigation.js'
import { resolveOfflineTrainDetail } from './api.js'

test('离线车次按有效期筛选并保留同号线路', () => {
  for (const train of ['C85', 'C86', 'C91', 'C92', 'C95', 'C96', 'V159', 'V160']) {
    assert.equal(lcrTrainDetail(train, '2027-06-14').dataset, 'lcr', train)
    assert.ok(lcrTrainDetail(train, '2027-06-14').stops.length, train)
    assert.equal(lcrTrainDetail(train, '2027-06-15').stops.length, 0, train)
  }
  assert.ok(lcrTrainDetail('C95', '2026-11-11').stops.length)
  assert.ok(lcrTrainDetail('C96', '2026-11-17').stops.length)
  assert.equal(lcrTrainDetail('D88', '2026-11-11').stops.length, 0)
  const domestic = { trains: [{ train: 'C85', from: '昆明', to: '香格里拉' }] }
  const rows = listLcrTrains('2026-11-11', domestic).trains.filter(row => row.train === 'C85')
  assert.equal(rows.length, 2)
  assert.equal(rows[1].dataset, 'lcr')
})

test('同号路路通方案与中老铁路时刻同时出现在可选结果中', () => {
  const date = '2026-11-11'
  const trains = new Map(['C85B', 'C85C'].map(train => [train, {
    train,
    schedule: { startDate: date, endDate: date },
    stops: [{ station: '昆明' }, { station: '香格里拉' }],
  }]))
  const result = resolveOfflineTrainDetail({ trains }, 'C85', date)
  assert.equal(result.record, 'C85B')
  assert.deepEqual(result.alternatives.map(item => item.record || item.dataset), ['C85C', 'lcr'])
})

test('老挝段快照仅保留新车次，按各自方向和生效日期查询', () => {
  assert.equal(listLcrStation('万象', '2026-11-12').length, 6)
  assert.equal(listLcrStation('万象', '2026-11-25').length, 8)
  for (const train of ['K11', 'K12']) {
    assert.deepEqual(lcrTrainDetail(train, '2026-11-24').stops, [])
  }
  for (const [train, from, to] of [['V159', '磨丁', '万象'], ['V160', '万象', '磨丁']]) {
    assert.deepEqual(lcrTrainDetail(train, '2026-11-24').stops, [])
    const stops = lcrTrainDetail(train, '2026-11-25').stops
    assert.equal(stops[0].station, from)
    assert.equal(stops.at(-1).station, to)
    assert.ok(stops.every(stop => stop.train === train))
  }
})

test('万象大屏在北京时间零点后仍查询当地当天，详情默认查询同一线路的在线时刻', async () => {
  const request = createStationQuery({
    now: () => Date.parse('2026-11-11T16:30:00Z'),
    loadDatabase: async () => { throw new Error('offline') },
  })
  const date = '2026-11-11'
  const board = await request({ station: '万象', date })
  const row = board.trains.find(item => item.train === 'C85')
  assert.equal(board.date, date)
  assert.deepEqual(stationTrainLocation(row, board.source, date).query, {
    train: 'C85', date, dataset: 'lcr',
  })
  const beijing = lcrTrainDetail('C85', date).stops.find(stop => stop.station === '万象')
  assert.equal(row.arrival, `${String(Number(beijing.arrival.slice(0, 2)) - 1).padStart(2, '0')}${beijing.arrival.slice(2)}`)
  assert.ok(listLcrStation('磨丁', date).length)
})

test('北京时间次日首小时的停站归入万象前一天', () => {
  const item = {
    train: 'D88',
    schedule: { startDate: '2026-11-11', endDate: '2026-11-11' },
    stops: [
      { station: '磨憨', departure: '23:40' },
      { station: '磨丁', arrival: '00:15', arrivalDay: 1, departure: '01:10', departureDay: 1 },
    ],
  }
  const database = { trains: new Map([[item.train, item]]) }
  const [first] = listLltStation(database, '磨丁', '2026-11-11')
  const [second] = listLltStation(database, '磨丁', '2026-11-12')
  assert.equal(first.arrival, '23:15')
  assert.equal(first.departureLabel, '次日 00:10')
  assert.equal(second.arrivalLabel, '昨日 23:15')
  assert.equal(second.departure, '00:10')
  assert.equal(second.trainDate, '2026-11-11')
})
