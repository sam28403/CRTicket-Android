import test from 'node:test'
import assert from 'node:assert/strict'
import { summarizeTravelCards } from './travelCards.js'

const train = {
  train: 'V24',
  schedule: {
    startDate: '2026-11-01',
    endDate: '2026-11-30',
    rule: { period: 2, mask: 1 },
  },
  stops: [
    { station: '甲', departure: '21:00', departureDay: 0, mileage: 0 },
    { station: '二连', departure: '23:00', departureDay: 0, mileage: 120 },
    { station: '北京', arrival: '02:15', arrivalDay: 1, mileage: 550 },
  ],
}
const database = { trains: new Map([[train.train, train]]) }

test('a train appears without strike-through even between operating days', () => {
  const { trains } = summarizeTravelCards(
    database, [{ key: 0, train: 'V24' }], [], Date.parse('2026-11-20T04:00:00Z'), false,
  )
  assert.equal(trains[0].notRunning, undefined)
  assert.equal(trains[0].stationCount, 3)
})

test('an article section uses matching stops, elapsed time and distance from the local timetable', () => {
  const { trains } = summarizeTravelCards(
    database, [{ key: 0, train: 'V24', from: '二连', to: '北京' }], [],
    Date.parse('2026-12-01T04:00:00Z'), false,
  )
  assert.deepEqual(trains[0], {
    key: 0, train: 'V24',
    from: '二连', to: '北京', duration: '03:15', stationCount: 2, mileage: 430,
  })
})

test('旅游区间卡片跟随匹配记录的空调标记，按日期切换方案', () => {
  const records = new Map(['V24', 'V24B'].map((code, index) => [code, {
    ...train, train: code, trainTypeCode: index ? 0 : 48,
    schedule: { ...train.schedule, rule: { period: 2, mask: index ? 2 : 1 } },
  }]))
  const marker = { key: 0, train: 'V24', from: '二连', to: '北京' }
  function card(day) {
    return summarizeTravelCards({ trains: records }, [marker], [], Date.parse(day), false).trains[0]
  }
  assert.equal(card('2026-11-01').noAirConditioning, true)
  assert.equal(card('2026-11-02').noAirConditioning, undefined)
  assert.equal(card('2026-11-01').mileage, 430)
})
