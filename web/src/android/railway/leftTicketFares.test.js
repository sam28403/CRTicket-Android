import test from 'node:test'
import assert from 'node:assert/strict'
import { parseTrains } from './leftTicket.js'

function parse(values) {
  const fields = Array(56).fill('')
  Object.assign(fields, { 2: 'reference-id', 3: 'V6061', ...values })
  return parseTrains({ result: [fields.join('|')], map: {} })[0]
}

test('余票响应保留售罄席别的价格与分铺报价，忽略格式错误的铺位字段', () => {
  const values = {
    23: '无', 28: '无',
    39: '3028350000404555000010156500001015653222',
    53: '33028353103045320294543045554104765',
  }
  const row = parse(values)
  assert.equal(row.seats.hardSleeper, '0')
  assert.deepEqual(row.fares, { hardSleeper: [283.5], softSleeper: [455.5] })
  assert.deepEqual(row.berthFares, {
    hardSleeper: [{ level: 3, price: 283.5 }, { level: 2, price: 294.5 }, { level: 1, price: 304.5 }],
    softSleeper: [{ level: 3, price: 455.5 }, { level: 1, price: 476.5 }],
  })
  assert.deepEqual(parse({ ...values, 53: values[53] + 'broken' }).berthFares, {})
})

test('同一席别栏保留多个价格，并细分其他席别和软座名称', () => {
  const row = parse({
    22: '有', 26: '有', 30: '有', 31: '有', 35: '7OS5Q',
    39: '7006050021O057600021S060000021O057600021O0576030885022400021Q010500021',
    53: '53022405102330',
  })
  assert.deepEqual(row.seatLabels, { first: '一等软座' })
  assert.equal(row.seats.second, '>20')
  assert.equal(row.seats['5'], '>20')
  assert.equal(row.seats.Q, '>20')
  assert.deepEqual(row.fares, { first: [60.5], second: [576, 600], standing: [576], 5: [224], Q: [105] })
  assert.deepEqual(row.berthFares['5'], [{ level: 3, price: 224 }, { level: 1, price: 233 }])
})

test('非空调标记只使用当前 V、Y 车次余票行的字段，缺失及其他值不标记', () => {
  assert.equal(parse({ 3: 'V7553', 14: '0' }).noAirConditioning, true)
  assert.equal(parse({ 3: 'Y711', 14: '0' }).noAirConditioning, true)
  for (const [train, feature] of [['V7553', '3'], ['V7553', '1'], ['Y711', ''], ['G900', '0'], ['T311', '0']]) {
    assert.equal(parse({ 3: train, 14: feature }).noAirConditioning, undefined)
  }
})
