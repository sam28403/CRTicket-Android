import assert from 'node:assert/strict'
import { test } from 'node:test'
import { ref } from 'vue'
import { getLcrText } from './lcrText.js'
import { useTrainTimeZone } from '../composables/useTrainTimeZone.js'
import { trainStopsInTimeZone, trainTimeZoneSettings } from './trainTimeZoneDisplay.js'

test('中老铁路来源和时区标签按语言显示', () => {
  const labels = locale => {
    const { offlineSource, vientiane } = getLcrText(locale)
    return [offlineSource, vientiane]
  }
  assert.deepEqual(labels('zh-CN'), ['中老铁路（离线）', '万象时间'])
  for (const locale of ['zh-TW', 'zh-HK', 'zh-Hant', 'zh-Hant-HK']) {
    assert.deepEqual(labels(locale), ['中寮鐵路（離線）', '永珍時間'])
  }
  assert.deepEqual(labels('en-US'), ['Laos-China Railway (offline)', 'Vientiane time'])
})

test('实际停靠站决定同号线路和改号车次的时区选项', () => {
  const schedule = (train, ...stations) => ({ train, stops: stations.map(station => ({ station })) })
  const settings = (...args) => trainTimeZoneSettings(schedule(...args))
  assert.equal(settings('C85', '昆明', '香格里拉'), null)
  assert.equal(settings('Y1025', '西双版纳', '昆明'), null)
  assert.equal(settings('D87'), null)

  const laos = settings('C85', '琅勃拉邦', '万象南')
  assert.equal(laos.defaultZone, 'vientiane')
  assert.deepEqual(laos.options.map(zone => zone.value), ['beijing', 'vientiane'])
  assert.equal(settings('V812', '万象', '万荣').defaultZone, 'vientiane')

  const crossBorder = settings('D95', '昆明南', '磨憨', '磨丁', '萬象')
  assert.equal(crossBorder.defaultZone, 'local')
  assert.deepEqual(crossBorder.options.map(zone => zone.value), ['local', 'beijing', 'vientiane'])
  const international = trainTimeZoneSettings({ ...schedule('V3701', '南宁', '嘉林'), foreignTimeZone: 'hanoi' })
  assert.equal(international.defaultZone, 'local')
  assert.deepEqual(international.options.map(zone => zone.value), ['local', 'beijing', 'hanoi'])
})

test('切换同号线路重设默认时区，实时与图定时刻使用相同的选择', () => {
  const scheduledStops = [{ station: '磨憨', departure: '23:10' }, { station: '磨丁', arrival: '00:05', arrivalDay: 1 }]
  const stops = [scheduledStops[0], { ...scheduledStops[1], arrival: '00:20' }]
  const schedule = ref({ train: 'D95', stops: scheduledStops })
  const timing = ref({ ...schedule.value, stops, scheduledStops })
  const { selected, result, select, options } = useTrainTimeZone(timing, schedule)
  assert.equal(selected.value, 'local')
  assert.equal(result.value.stops[1].arrival, '23:20')
  assert.equal(result.value.scheduledStops[1].arrival, '23:05')
  assert.equal(result.value.scheduledStops[1].arrivalDay, 0)

  select('beijing')
  assert.equal(result.value.stops[1].arrival, '00:20')
  assert.equal(result.value.scheduledStops[1].arrival, '00:05')

  schedule.value = { train: 'D95', stops: [{ station: '万象' }, { station: '万荣' }] }
  assert.equal(selected.value, 'vientiane')
  assert.deepEqual(options.value.map(zone => zone.value), ['beijing', 'vientiane'])
  schedule.value = { train: 'D95', stops: [{ station: '昆明南' }, { station: '普洱' }] }
  assert.equal(selected.value, '')
  assert.deepEqual(options.value, [])
})

test('跨境列车在两个方向都按口岸站序换算，保留原始时刻和停留时长', () => {
  const stops = Object.freeze([
    Object.freeze({ station: '万象', departure: '12:25' }),
    Object.freeze({ station: '老挝境内新增站', arrival: '13:17' }),
    Object.freeze({ station: '磨丁', arrival: '15:31', departure: '16:25', stay: 54 }),
    Object.freeze({ station: '磨憨', arrival: '16:37', departure: '17:29', stay: 52 }),
  ])
  assert.deepEqual(trainStopsInTimeZone(stops, 'local').map(stop => stop.arrival), [
    undefined, '12:17', '14:31', '16:37',
  ])
  const reverse = [...stops].reverse()
  assert.deepEqual(trainStopsInTimeZone(reverse, 'local').map(stop => stop.departure), [
    '17:29', '15:25', undefined, '11:25',
  ])
  assert.equal(trainStopsInTimeZone(stops, 'vientiane')[3].arrival, '15:37')
  assert.equal(trainStopsInTimeZone(stops, 'local')[2].stay, 54)
  assert.deepEqual(trainStopsInTimeZone(stops, 'beijing'), stops)
})

test('旅游专列按实际站点处理全中国和全老挝线路，并保留换算后的日期', () => {
  const china = [{ station: '西双版纳', departure: '21:09' }, { station: '昆明', arrival: '08:41', arrivalDay: 1 }]
  assert.deepEqual(trainStopsInTimeZone(china, 'local'), china)
  assert.equal(trainStopsInTimeZone(china, 'vientiane')[1].arrival, '07:41')

  const laos = [
    { station: '万象', departure: '00:15', arrivalDay: 0 },
    { station: '万荣', arrival: '00:50', departure: '01:02', arrivalDay: 0 },
    { station: '琅勃拉邦', arrival: '00:20', arrivalDay: 1 },
  ]
  const local = trainStopsInTimeZone(laos, 'local')
  assert.deepEqual(local.map(stop => [stop.arrival, stop.arrivalDay]), [
    [undefined, 0], ['23:50', -1], ['23:20', 0],
  ])
  assert.deepEqual(local.map(stop => [stop.departure, stop.departureDay]), [
    ['23:15', -1], ['00:02', 0], [undefined, 1],
  ])
  assert.deepEqual(trainStopsInTimeZone(laos, 'vientiane'), local)
})

test('中老铁路时刻以万象为基准，切换到北京时加一小时并更新跨日数', () => {
  const stops = [{ station: '万象', departure: '23:35', departureDay: 0 }]
  assert.equal(trainStopsInTimeZone(stops, 'vientiane', 'vientiane'), stops)
  const [stop] = trainStopsInTimeZone(stops, 'beijing', 'vientiane')
  assert.equal(stop.departure, '00:35')
  assert.equal(stop.departureDay, 1)
})

test('跨境时刻以万象为基准时，当地时间只调整中国段', () => {
  const stops = [{ station: '磨丁', departure: '22:10' }, { station: '磨憨', arrival: '23:20' }]
  const local = trainStopsInTimeZone(stops, 'local', 'vientiane')
  assert.equal(local[0].departure, '22:10')
  assert.equal(local[1].arrival, '00:20')
  assert.equal(local[1].arrivalDay, 1)
})
