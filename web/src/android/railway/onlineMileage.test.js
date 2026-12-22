import test from 'node:test'
import assert from 'node:assert/strict'
import { queryTrainInfo } from './trainInfo.js'

const date = '2026-12-27'
const daily = { startDate: date, endDate: '2026-12-30' }

function record(train, mileage, schedule = daily) {
  return { train, schedule, stops: [
    { station: '北京', mileage: 0 },
    { station: '上海', mileage },
  ] }
}

async function lookup(records, day = date) {
  const fetchImpl = async url => url.includes('/search/')
    ? Response.json({ data: [{ train_no: 'id', station_train_code: 'G5' }] })
    : Response.json({ data: { data: [
      { station_name: '北京', start_time: '08:00' },
      { station_name: '上海', arrive_time: '12:00' },
    ] } })
  const trains = new Map(records.map(item => [item.train, item]))
  const result = await queryTrainInfo('G5', day, fetchImpl, async () => ({ trains }))
  assert.equal(result.train, 'G5')
  assert.equal(result.source, '12306')
  return result.stops.at(-1).mileage
}

test('在线里程按始发日切换同站序方案，保留在线车次号', async () => {
  const records = [
    record('G5', 1400, { ...daily, startDate: '2026-12-28' }),
    record('G5B', 1334, { ...daily, endDate: date }),
    record('G50B', 100),
  ]
  assert.equal(await lookup(records), 1334)
  assert.equal(await lookup(records, '2026-12-28'), 1400)
})

test('途中换号按周期优先匹配，站序不符或里程冲突时不填里程', async () => {
  const scheme = record('G6/5C', 1334, { ...daily, rule: { period: 2, mask: 1 } })
  assert.equal(await lookup([scheme]), 1334)
  const alternate = record('G5', 1400, { ...daily, rule: { period: 2, mask: 2 } })
  assert.equal(await lookup([scheme, alternate], date), 1334)
  assert.equal(await lookup([scheme, alternate], '2026-12-28'), 1400)
  assert.equal(await lookup([scheme], '2026-12-28'), 1334)
  assert.equal(await lookup([scheme], '2026-12-29'), 1334)
  assert.equal(await lookup([record('G5B', 1334, null)]), 1334)
  assert.equal(await lookup([{ ...scheme, stops: [...scheme.stops].reverse() }]), null)
  assert.equal(await lookup([scheme, record('G5', 1400)]), null)
})

test('同站序里程一致或当天里程不可用时仍补全可靠里程', async () => {
  const old = record('G5B', 1334, { ...daily, endDate: date })
  assert.equal(await lookup([old, record('G5', 1334)]), 1334)
  assert.equal(await lookup([old, record('G5', null)], '2026-12-28'), 1334)
  const unreliable = { ...record('G5', 1400), mileageReliable: false }
  assert.equal(await lookup([old, unreliable], '2026-12-28'), 1334)
  assert.equal(await lookup([unreliable]), null)
})
