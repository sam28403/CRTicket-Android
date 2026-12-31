import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { parseLltArchive } from './railway/lltParser.js'
import { lltTrainDetail } from './railway/lltDetail.js'
import { lcrTrainDetail } from './railway/timetables/lcrOffline.js'
import { comparisonTrainStatuses } from './trainComparison.js'

test('comparison cards distinguish Z3, V3 and V1122 and V3 opens a valid timetable', () => {
  const path = new URL('../../../data/20261205.db', import.meta.url)
  const database = parseLltArchive(readFileSync(path))
  const statuses = comparisonTrainStatuses(database, ['Z3', 'V3', 'V1122'], '2026-12-03')
  assert.deepEqual(statuses, {
    Z3: { state: 'running', date: '2026-12-03', record: 'Z3', source: 'online' },
    V3: { state: 'inactive', date: '2026-12-09', record: 'V3', source: 'online' },
    V1122: { state: 'missing' },
  })
  const { record, date } = statuses.V3
  assert.ok(lltTrainDetail(database, record, date).stops.length > 0)
})

test('comparison considers alternate records and looks only for future departures', () => {
  const record = (train, startDate, endDate = startDate) => ({
    train, stops: [{}], schedule: { startDate, endDate },
  })
  const database = { trains: new Map([
    ['V5', record('V5', '2026-12-02')],
    ['V6/5B', record('V6/5B', '2026-12-09')],
    ['V7', record('V7', '2026-11-01', '2026-11-30')],
  ]) }
  assert.deepEqual(comparisonTrainStatuses(database, ['V5', 'V7'], '2026-12-03'), {
    V5: { state: 'inactive', date: '2026-12-09', record: 'V6/5B', source: 'online' },
    V7: { state: 'inactive' },
  })
})

test('departures beyond the online window prefer an available timetable today', () => {
  const record = (train, startDate) => ({ train, stops: [{}], schedule: { startDate, endDate: startDate } })
  const database = { trains: new Map([
    ['V3', record('V3', '2026-12-24')],
    ['V5', record('V5', '2026-12-24')],
    ['V6', record('V6', '2026-12-17')],
    ['V7', record('V7', '2026-12-18')],
  ]) }
  const trains = ['V3', 'V5', 'V6', 'V7']
  assert.deepEqual(comparisonTrainStatuses(database, trains, '2026-12-03'), {
    V3: { state: 'inactive', date: '2026-12-03', record: 'V3', source: 'llt' },
    V5: { state: 'inactive', date: '2026-12-24', record: 'V5', source: 'llt' },
    V6: { state: 'inactive', date: '2026-12-17', record: 'V6', source: 'online' },
    V7: { state: 'inactive', date: '2026-12-18', record: 'V7', source: 'llt' },
  })
  assert.deepEqual(comparisonTrainStatuses(database, ['V5'], '2026-12-03', { includeNotRunning: true }), {
    V5: { state: 'inactive', date: '2026-12-03', record: 'V5', source: 'llt' },
  })
})

test('Z290 follows the shortened Hangzhou–Kunming service under Z287', () => {
  const path = new URL('../../../data/20261205.db', import.meta.url)
  const database = parseLltArchive(readFileSync(path))
  const date = '2026-12-03'
  assert.deepEqual(comparisonTrainStatuses(database, ['Z290'], date), {
    Z290: { state: 'running', date, record: 'Z287', source: 'online', queryTrain: 'Z287' },
  })
  assert.deepEqual(comparisonTrainStatuses(database, ['Z290'], date, { onlineAllowed: false }), {
    Z290: { state: 'running', date, record: 'Z287', source: 'llt', queryTrain: 'Z287' },
  })
  database.trains.set('Z290/87', {
    ...database.trains.get('Z287'), train: 'Z290/87',
  })
  assert.deepEqual(comparisonTrainStatuses(database, ['Z290'], date), {
    Z290: { state: 'running', date, record: 'Z290/87', source: 'online' },
  })
})

test('V212 follows the shortened Hangzhou–Guangzhou Baiyun service under V209', () => {
  const database = parseLltArchive(readFileSync(new URL('../../../data/20261205.db', import.meta.url)))
  const date = '2026-12-03'
  assert.deepEqual(comparisonTrainStatuses(database, ['V212'], date), {
    V212: { state: 'running', date, record: 'V209', source: 'online', queryTrain: 'V209' },
  })
  database.trains.delete('V209')
  assert.deepEqual(comparisonTrainStatuses(database, ['V212'], date), {
    V212: { state: 'missing' },
  })
})

test('N396 follows the shortened Jinan–Shenzhen service under N397', () => {
  const database = parseLltArchive(readFileSync(new URL('../../../data/20261205.db', import.meta.url)))
  const date = '2026-12-03'
  assert.deepEqual(comparisonTrainStatuses(database, ['N396'], date), {
    N396: { state: 'running', date, record: 'N397', source: 'online', queryTrain: 'N397' },
  })
  const original = { ...database.trains.get('N397'), train: 'N396/7' }
  database.trains.set(original.train, original)
  assert.deepEqual(comparisonTrainStatuses(database, ['N396'], date), {
    N396: { state: 'running', date, record: 'N396/7', source: 'online' },
  })
})

test('comparison opens V159 and V160 using the Laos timetable and local date', () => {
  const database = { trains: new Map() }
  const trains = ['V159', 'V160']
  const vientianeDate = '2026-12-02'
  for (const onlineAllowed of [true, false]) {
    const statuses = comparisonTrainStatuses(database, trains, '2026-12-03', { onlineAllowed, vientianeDate })
    for (const train of trains) {
      assert.deepEqual(statuses[train], {
        state: 'running', date: vientianeDate, record: train, dataset: 'lcr',
        source: onlineAllowed ? 'online' : 'llt',
      })
      assert.ok(lcrTrainDetail(train, statuses[train].date).stops.length)
    }
  }
})
