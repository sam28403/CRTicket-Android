import test from 'node:test'
import assert from 'node:assert/strict'
import { internationalQueryCode, internationalTrainDetail } from './internationalTrain.js'
import { queryTrainInfo } from './trainInfo.js'
import { trainStopsInTimeZone } from '../../utils/trainTimeZoneDisplay.js'
import { getTrainQueryNumberError } from '../../utils/trainQueryValidation.js'

test('国际联运别名进入车次查询，反向车次仍可独立查询', () => {
  for (const [alias, code] of [
    ['V27/8', 'V27'], ['V28', 'V28'], ['V3888/9/90/87', 'V3888'], ['V3887', 'V3890'],
  ]) {
    assert.equal(getTrainQueryNumberError(alias), '')
    assert.equal(internationalQueryCode(alias), code)
  }
})

test('国际联运保留跨日、所选时区和境外站的大屏可用性', () => {
  const result = internationalTrainDetail('V3701', '2026-12-02')
  const [dongDang] = result.stops.filter(stop => stop.station === '同登')
  assert.equal(dongDang.stationBoardAvailable, false)
  assert.equal(dongDang.arrivalDay, 0)
  assert.equal(dongDang.departureDay, 1)
  const converted = trainStopsInTimeZone([dongDang], 'beijing', result.timeZone)[0]
  assert.equal(converted.arrival, '00:22')
  assert.equal(converted.arrivalDay, 1)
  assert.equal(converted.departure, '02:55')
  assert.equal(result.stops[0].stationBoardAvailable, true)
})

test('境内时刻优先，境内服务失败时显示联运参考时刻', async () => {
  const missing = async () => new Response('{"data":[]}')
  const unavailable = async () => { throw new Error('Unavailable') }
  const date = '2026-12-02'
  const record = {
    train: 'V3888/V3889B',
    schedule: { startDate: date, endDate: date },
    stops: [{ station: '呼和浩特' }, { station: '二连' }],
  }
  const database = { version: '20261202', trains: new Map([[record.train, record]]) }
  const result = await queryTrainInfo('V3888', date, missing, async () => database)
  assert.equal(result.train, record.train)
  assert.equal(result.alternatives[0].dataset, 'international')
  assert.equal((await queryTrainInfo('V3888', date, unavailable, unavailable)).dataset, 'international')
})
