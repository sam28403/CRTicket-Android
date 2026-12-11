import test from 'node:test'
import assert from 'node:assert/strict'
import { isOrdinaryTrain, trainTypeLabels } from './trainTypeRules.js'
import { matchesTicketMonitor } from './ticketMonitorFilters.js'

test('当前 C 字头普速范围截至 C4699，保留 C1 至 C999', () => {
  for (const train of ['C1', 'C999', 'C4001', 'C4699', ' c4699 ']) {
    assert.equal(isOrdinaryTrain(train), true, train)
  }
  for (const train of ['C0', 'C1000', 'C4000', 'C4700', 'C4999', 'C5000']) {
    assert.equal(isOrdinaryTrain(train), false, train)
  }
})

test('规则 1 的普速类别包含 Z、N、V、Y 字头及指定 D、S 号段', () => {
  for (const train of [
    'Z1', 'Y1',
    'N1', 'N1998', 'V1', 'V6501', 'V7998', ' n1 ', ' v6501 ',
    'D1', 'D300', 'D701', 'D800', 'S101', 'S999', 'S1001', 'S2999',
  ]) {
    assert.equal(isOrdinaryTrain(train), true, train)
  }
  for (const train of [
    'T1', 'K1', 'L1', '1461',
    'X1', 'G1', 'D0', 'D301', 'D700', 'D801',
    'S100', 'S1000', 'S3000', '', 'C4699A',
  ]) {
    assert.equal(isOrdinaryTrain(train), false, train)
  }
})

test('监控按出发日期切换标签和筛选结果', () => {
  const before = '2026-12-27'
  const start = '2026-12-28'
  assert.deepEqual(trainTypeLabels(before), { highSpeed: '高速动车', ordinary: '普速列车' })
  assert.deepEqual(trainTypeLabels(start), { highSpeed: '200 km/h以上', ordinary: '200 km/h以下' })

  const filters = {
    trainFilters: [],
    highSpeedOnly: false,
    ordinaryOnly: false,
    selectedDepartureStations: [],
    selectedArrivalStations: [],
    timeRange: [0, 24],
  }
  for (const train of ['D301', ' c4700 ', 'S3000']) {
    const row = { train, departure: '08:00' }
    assert.equal(matchesTicketMonitor(row, { ...filters, ordinaryOnly: true }, before), false, train)
    assert.equal(matchesTicketMonitor(row, { ...filters, ordinaryOnly: true }, start), true, train)
    assert.equal(matchesTicketMonitor(row, { ...filters, highSpeedOnly: true }, before), true, train)
    assert.equal(matchesTicketMonitor(row, { ...filters, highSpeedOnly: true }, start), false, train)
  }
  for (const train of ['Z1', 'N1', 'V6501', 'Y1']) {
    assert.equal(isOrdinaryTrain(train, start), true, train)
  }
  for (const train of ['G1', 'X1', 'T1', 'K1', '1461', 'C4699A']) {
    assert.equal(isOrdinaryTrain(train, '2027-01-01'), false, train)
  }
})
