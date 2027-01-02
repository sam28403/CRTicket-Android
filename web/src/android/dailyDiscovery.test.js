import test from 'node:test'
import assert from 'node:assert/strict'
import { setImmediate as tick } from 'node:timers/promises'
import { effectScope, ref } from 'vue'
import { useDailyDiscovery } from '../composables/useDailyDiscovery.js'
import { loadLltDatabase } from './railway/lltLoader.js'

function environment(t) {
  const scopes = []
  t.after(() => scopes.forEach(scope => scope.stop()))
  const values = new Map()
  for (const [key, value] of Object.entries({
    window: new EventTarget(),
    document: new EventTarget(),
    localStorage: {
      getItem: key => values.get(key) ?? null,
      setItem: (key, value) => values.set(key, value),
    },
  })) {
    const previous = Object.getOwnPropertyDescriptor(globalThis, key)
    Object.defineProperty(globalThis, key, { configurable: true, value })
    t.after(() => {
      if (previous) Object.defineProperty(globalThis, key, previous)
      else delete globalThis[key]
    })
  }
  t.mock.method(loadLltDatabase, 'local', async () => undefined)
  return (fetchCards, visible = ref(true)) => {
    const scope = effectScope()
    scopes.push(scope)
    const state = scope.run(() => useDailyDiscovery('trains', () => visible.value, fetchCards, 'failed'))
    return { ...state, stop: () => scope.stop() }
  }
}

test('进入详情不请求推荐，慢加载期间合并请求，当天返回和重启复用，跨日更新', async t => {
  const mount = environment(t)
  let now = Date.parse('2027-01-05T23:59:00+08:00')
  t.mock.method(Date, 'now', () => now)
  const visible = ref(false)
  const first = Promise.withResolvers()
  const fetch = t.mock.fn(async date => {
    await first.promise
    return { rows: [date] }
  })
  const page = mount(fetch, visible)
  await tick()
  assert.equal(fetch.mock.callCount(), 0)
  visible.value = true
  await tick()
  document.dispatchEvent(new Event('visibilitychange'))
  await page.refresh()
  assert.equal(page.loading.value, true)
  assert.equal(fetch.mock.callCount(), 1)
  first.resolve()
  await tick()
  assert.equal(page.loading.value, false)
  visible.value = false
  await tick()
  visible.value = true
  await tick()
  page.stop()
  const reopened = mount(fetch)
  await tick()
  assert.deepEqual(reopened.cards.value, ['2027-01-05'])
  assert.equal(fetch.mock.callCount(), 1)
  now += 60000
  document.dispatchEvent(new Event('visibilitychange'))
  await tick()
  assert.deepEqual(reopened.cards.value, ['2027-01-06'])
  assert.equal(fetch.mock.callCount(), 2)
})

test('换库时丢弃旧请求，失败可重试，真实空结果也只读一次', async t => {
  const mount = environment(t)
  const slow = Promise.withResolvers()
  let calls = 0
  const page = mount(async () => {
    calls++
    if (calls === 1) return slow.promise
    if (calls === 2) throw new Error('offline')
    return { rows: [] }
  })
  await tick()
  window.dispatchEvent(new Event('crticket-archive-updated'))
  slow.resolve({ rows: ['old'], archiveKey: 'obsolete' })
  await tick()
  assert.equal(page.error.value, 'failed')
  assert.deepEqual(page.cards.value, [])
  await page.refresh()
  assert.equal(page.error.value, '')
  assert.equal(page.loading.value, false)
  await page.refresh()
  assert.equal(calls, 3)
})
