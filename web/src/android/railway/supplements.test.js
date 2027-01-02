import test from 'node:test'
import assert from 'node:assert/strict'
import { requestRailway } from './api.js'
import { loadLltDatabase } from './lltLoader.js'
import { queryStation } from './station.js'
import { queryTrainInfo } from './trainInfo.js'
import { addSupplement } from './timetables/supplements.js'

const date = '2027-01-05'
const unavailable = async () => { throw new Error('没有数据库') }

test('显示不开行车次只扩展列表，推荐候选与关闭时完全一致', async t => {
  t.mock.method(globalThis, 'fetch', async () => new Response(null, { status: 404 }))
  const previous = globalThis.CRTicketDeveloper
  let enabled = false
  globalThis.CRTicketDeveloper = {
    lltAutoUpdate: () => false,
    showNonRunningTrains: () => enabled,
  }
  t.after(() => { globalThis.CRTicketDeveloper = previous })
  const path = '/llt-trains?date=2026-12-27'
  const normal = await requestRailway(path + '&discovery=1')
  enabled = true
  const list = await requestRailway(path)
  assert.ok(list.trains.some(row => row.train === 'C395' && row.notRunning))
  const recommendations = await requestRailway(path + '&discovery=1')
  assert.deepEqual(recommendations, normal)
  assert.ok(recommendations.trains.length > 0)
  assert.ok(recommendations.trains.every(row => !row.notRunning))
  const detail = await requestRailway('/llt-trains/detail?train=C395&date=2026-12-27')
  assert.ok(detail.stops.length > 0)
})

test('无库时列表、详情和车站发现共享补录数据，不生成数据库版本', async t => {
  t.mock.method(globalThis, 'fetch', async () => new Response(null, { status: 404 }))
  const previous = globalThis.CRTicketDeveloper
  globalThis.CRTicketDeveloper = { lltAutoUpdate: () => false }
  t.after(() => { globalThis.CRTicketDeveloper = previous })

  const list = await requestRailway(`/llt-trains?date=${date}&refresh=1`)
  assert.equal(list.version, undefined)
  assert.equal(list.total, 84)
  assert.equal(list.trains.filter(row => row.dataset === 'lcr').length, 8)
  assert.equal(new Set(list.trains.map(row => row.train)).size, 84)
  assert.equal(await loadLltDatabase.local(), undefined)

  const detail = (train, day) => requestRailway(`/llt-trains/detail?train=${train}&date=${day}`)
  assert.equal((await detail('C395', date)).stops.at(-1).mileage, 144)
  assert.equal((await detail('C395', '2026-12-27')).stops.length, 0)
  assert.equal((await detail('C395', '2027-06-15')).stops.length, 0)
  await assert.rejects(detail('G1', date), /暂无路路通数据库/)
  for (const [train, day] of [['V4', '2027-01-04'], ['V24', '2027-01-08']]) {
    const rows = (await requestRailway(`/llt-trains?date=${day}`)).trains
    assert.deepEqual(rows.filter(row => /^V(4|24)$/.test(row.train)).map(row => row.train), [train])
    const result = await detail(train, day)
    assert.equal(result.from, '二连')
    assert.equal(result.to, '北京')
    assert.ok(result.alternatives[0].stops.length > result.stops.length)
  }
  const { stations } = await requestRailway(`/station/discovery?date=${date}`)
  assert.ok(stations.some(row => row.station === '万象'))
  const board = await queryStation({ name: '柯桥' }, date)
  assert.equal(stations.find(row => row.station === '柯桥').total, board.trains.length)
  assert.equal(board.trains.find(row => row.train === 'C396').arrival, '14:49')
})

test('无库时在线查询失败可读取开行日补录，取消查询和手动库错误不回退', async () => {
  const result = await queryTrainInfo('C395', date, unavailable, unavailable)
  assert.equal(result.offlineFallback, true)
  assert.equal(result.stops[0].departure, '10:16')
  const station = { name: '绍兴' }
  const imported = Object.assign(async () => unavailable(), { usingImported: true })
  await assert.rejects(queryStation(station, date, { loadDatabase: imported }), /没有数据库/)
  await assert.rejects(queryStation(station, date, {
    loadDatabase: async () => { throw new DOMException('cancelled', 'AbortError') },
  }), { name: 'AbortError' })
})

test('合并补录时同名原库记录优先，重复合并不新增记录', () => {
  const original = { train: 'C395', stops: [] }
  const database = { trains: new Map([['C395', original]]) }
  addSupplement(database)
  addSupplement(database)
  assert.equal(database.trains.get('C395'), original)
  assert.equal(database.trains.size, 78)
})
