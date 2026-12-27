import test from 'node:test'
import assert from 'node:assert/strict'
import { getTrainQueryNumberError } from './trainQueryValidation.js'

test('在线查询提示中的示例均为有效车次', () => {
  for (const train of ['G3', 'T2352', 'V6061']) {
    assert.equal(getTrainQueryNumberError(train), '')
  }
})

test('在线查询复用已启用 N、V、X 号段的车次规则', () => {
  for (const train of ['G1', 'g97', 'N1', 'N1998', 'V1', 'V6501', 'V7998', 'X1', 'x9998']) {
    assert.equal(getTrainQueryNumberError(train), '')
  }
  for (const train of ['1461', '50001', 'N1999', 'V6000', 'X9999', 'G12345', 'G1/G2', 'G1B', ' G1']) {
    assert.equal(getTrainQueryNumberError(train), '请输入完整车次，例如 G3、T2352 或 V6061')
  }
  assert.equal(getTrainQueryNumberError(''), '请输入车次')
})

test('离线列表和通知入口保留完整换号记录，方案后缀不绕过车次规则', () => {
  assert.equal(getTrainQueryNumberError('G100/G97', true, 'G100/G97B'), '')
  assert.equal(getTrainQueryNumberError('G97/100', true, 'G97/100B'), '')
  assert.notEqual(getTrainQueryNumberError('1461/1462', true), '')
  assert.equal(getTrainQueryNumberError('N1/N2', true), '')
  assert.equal(getTrainQueryNumberError('V6501/6504', true, 'V6501/6504B'), '')
  assert.equal(getTrainQueryNumberError('G97', true, 'G100/G97B'), '')
  for (const [train, record] of [
    ['N1999', 'N1999'], ['G97/X9999', 'G97/X9999B'], ['G97/', 'G97/'], ['G12345', 'G12345B'],
  ]) {
    assert.notEqual(getTrainQueryNumberError(train, true, record), '')
  }
  assert.notEqual(getTrainQueryNumberError('G97B', true), '')
})

test('导入时刻表接受旧车次格式，在线与普通离线仍按各自规则校验', () => {
  assert.equal(getTrainQueryNumberError('Q97', true, '', true), '')
  assert.equal(getTrainQueryNumberError('P98/P99B', true, '', true), '')
  assert.notEqual(getTrainQueryNumberError('Q97', false, '', true), '')
  assert.notEqual(getTrainQueryNumberError('Q97', true), '')
  assert.notEqual(getTrainQueryNumberError('P98/', true, '', true), '')
})
