import test from 'node:test'
import assert from 'node:assert/strict'
import { queryTrainInfo } from './trainInfo.js'
import { lltTrainDetail } from './lltDetail.js'

const date = '2027-01-02'
const schedule = { startDate: date, endDate: '2027-01-03' }
const stops = [{ station: '太原', mileage: 0 }, { station: '阳泉曲', mileage: 183 }]

function database(...items) {
  return { trains: new Map(items.map(item => [item.train, { schedule, stops, ...item }])) }
}

async function online(train, service, trainTypeCode, backup = false) {
  const fetchImpl = async url => {
    if (url.includes('/search/')) return Response.json({ data: [{
      station_train_code: train, train_no: 'id', from_station: '太原', to_station: '阳泉曲',
    }] })
    if (backup && url.includes('/queryTrainInfo/')) return Response.json({ data: { data: [] } })
    return Response.json({ data: { data: [
      { station_name: '太原', start_time: '07:06', service_type: service },
      { station_name: '阳泉曲', arrive_time: '10:27' },
    ] } })
  }
  const result = await queryTrainInfo(train, date, fetchImpl, async () => database({ train, trainTypeCode }))
  assert.equal(result.stops.at(-1).mileage, 183)
  return result.noAirConditioning
}

test('12306 主备接口使用首站空调标记，路路通补里程不改变标记', async () => {
  assert.equal(await online('V6811', '0', 0), true)
  assert.equal(await online('Y711', 0, 1, true), true)
  assert.equal(await online('V6811', '1', 48), undefined)
  assert.equal(await online('Y711', '2', 48), undefined)
  assert.equal(await online('V6811', undefined, 48), undefined)
  assert.equal(await online('G900', '0', 54), undefined)
})

test('离线查询按选中的开行方案分别读取非空调标记', () => {
  const db = database(
    { train: 'V6811A', trainTypeCode: 48, schedule: { ...schedule, endDate: date } },
    { train: 'V6811B', trainTypeCode: 0 },
    { train: 'Y1385/Y1388', trainTypeCode: 48 },
    { train: 'T311', trainTypeCode: 54 },
  )
  const result = lltTrainDetail(db, 'V6811', date)
  assert.equal(result.noAirConditioning, true)
  assert.equal(result.alternatives[0].noAirConditioning, undefined)
  assert.equal(lltTrainDetail(db, 'V6811', '2027-01-03').noAirConditioning, undefined)
  assert.equal(lltTrainDetail(db, 'Y1385', date).noAirConditioning, true)
  assert.equal(lltTrainDetail(db, 'T311', date).noAirConditioning, undefined)
})
