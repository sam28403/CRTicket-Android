import test from 'node:test'
import assert from 'node:assert/strict'
import { setTimeout as delay } from 'node:timers/promises'
import { createLltLoader } from './lltLoader.js'
import { stationArchive } from './fixtures/stationArchive.js'

const emptyStore = { readArchive: async () => null, writeArchive: async () => {} }
const archive = (version = '20261004') => stationArchive({ version })

test('联网校验遇到旧清单不降级，满七天后跳过清单并持久化下载时间', async context => {
    const day = 86400000
    let now = Date.now()
    context.mock.method(Date, 'now', () => now)
    let saved = { bytes: archive(), checkedAt: now }
    const store = {
        readArchive: async () => saved,
        writeArchive: async value => { saved = value },
    }
    const urls = []
    const fetchImpl = async url => {
        urls.push(url)
        return new Response(url.endsWith('android.ver')
            ? '{"version":{"data":"20261003"}}' : archive('20261011'))
    }
    const load = createLltLoader(fetchImpl, store)
    now += 6 * day
    assert.equal((await load()).version, '20261004')
    assert.equal(urls.length, 0)
    assert.equal((await load.fresh()).version, '20261004')
    now += day
    await load()
    assert.equal((await load.fresh()).version, '20261011')
    assert.deepEqual(urls, ['http://down.lltskb.com/android.ver', 'http://down.lltskb.com/an.db'])
    assert.equal(saved.downloadedAt, now)
    const restart = createLltLoader(fetchImpl, store)
    assert.equal((await restart()).version, '20261011')
    assert.equal(urls.length, 2)
})

test('官方包滞后或损坏时只下载仓库最新日期的数据库，校验包内版本后才替换缓存', async () => {
    let saved = { bytes: archive(), checkedAt: Date.now() }
    let version = '20261005'
    const urls = []
    const load = createLltLoader(async url => {
        urls.push(url)
        if (url.endsWith('android.ver')) return Response.json({ version: { data: '20261006' } })
        if (url.startsWith('http://down.')) return new Response(archive('20261003'))
        if (url.startsWith('http:')) return new Response('broken')
        if (url.startsWith('https://api.')) return Response.json([
            { type: 'dir', name: '20261008.db' },
            { type: 'file', name: '20261006.db' },
            { type: 'file', name: '20261005.db' },
            { type: 'file', name: '../20261009.db' },
        ])
        return new Response(archive(version))
    }, {
        readArchive: async () => saved,
        writeArchive: async value => { saved = value },
    })
    assert.equal((await load.refresh()).version, '20261004')
    assert.equal(load.revision, 0)
    assert.equal(urls.at(-1), 'https://raw.githubusercontent.com/sam28403/CRTicket-Android/master/data/20261006.db')
    version = '20261006'
    assert.equal((await load.refresh()).version, version)
    assert.equal(saved.version, version)
    assert.equal(load.revision, 1)
})

test('损坏清单先尝试备用地址，再用官方主包', async () => {
    const urls = []
    const load = createLltLoader(async url => {
        urls.push(url)
        if (url.endsWith('android.ver')) return new Response('invalid')
        if (url.includes('8011')) throw new Error('offline')
        return new Response(archive())
    }, emptyStore)
    assert.equal((await load()).version, '20261004')
    assert.deepEqual(urls.slice(1), ['http://223.107.87.50:8011/an.db', 'http://down.lltskb.com/an.db'])
})

test('手动刷新跳过清单直接下载，七天后更新失败保留缓存并立即允许重试', async context => {
    let now = Date.now()
    context.mock.method(Date, 'now', () => now)
    let saved = { bytes: archive(), checkedAt: now }
    let online = true
    const urls = []
    const load = createLltLoader(async url => {
        urls.push(url)
        if (!online) throw new Error('offline')
        if (url.endsWith('android.ver')) return Response.json({ version: { data: '20261005' } })
        return new Response(archive('20261006'))
    }, {
        readArchive: async () => saved,
        writeArchive: async value => { saved = value },
    })
    const latest = await load.refresh()
    assert.equal(latest.version, '20261006')
    assert.deepEqual(urls, ['http://down.lltskb.com/an.db'])
    now += 7 * 86400000
    online = false
    assert.equal(await load.refresh(), latest)
    assert.ok(saved.downloadedAt < now)
    online = true
    assert.notEqual(await load.refresh(), latest)
    assert.equal(urls.at(-1), 'http://down.lltskb.com/an.db')
    assert.equal(saved.downloadedAt, now)
})

test('下拉刷新遇到进行中的版本检查仍会下载，同版本并发刷新只写入一次', async () => {
    const manifest = Promise.withResolvers()
    const started = Promise.withResolvers()
    const urls = []
    let writes = 0
    const load = createLltLoader(async url => {
        urls.push(url)
        if (url.endsWith('android.ver')) {
            started.resolve()
            return manifest.promise
        }
        return new Response(archive())
    }, {
        readArchive: async () => ({ bytes: archive(), checkedAt: Date.now() }),
        writeArchive: async () => { writes++ },
    })
    const checking = load.fresh()
    await started.promise
    const first = load.refresh()
    const second = load.refresh()
    await delay(0)
    manifest.resolve(Response.json({ version: { data: '20261004' } }))
    await checking
    assert.equal(await first, await second)
    assert.equal(writes, 1)
    assert.deepEqual(urls, ['http://down.lltskb.com/android.ver', 'http://down.lltskb.com/an.db'])
})

test('手动刷新为备用源保留完整下载时间', async () => {
    const deadlines = []
    const load = createLltLoader(async (url, options) => {
        deadlines.push(options.timeout)
        if (url.startsWith('http://down.')) throw new Error('timeout')
        return new Response(archive())
    }, emptyStore)
    assert.equal((await load.refresh()).version, '20261004')
    assert.deepEqual(deadlines, [30000, 60000])
})

test('下拉刷新保存文件标识，重启后 304 复用缓存，同版本文件变更时替换', async () => {
    let saved = { bytes: archive(), checkedAt: Date.now() }
    let tag = '"first"'
    let writes = 0
    const store = {
        readArchive: async () => saved,
        writeArchive: async value => { saved = value; writes++ },
    }
    const requests = []
    const fetchImpl = async (url, options) => {
        const match = options.headers?.['If-None-Match']
        requests.push([url, match])
        if (match === tag) return new Response(null, { status: 304 })
        return new Response(archive(), { headers: { ETag: tag } })
    }
    await createLltLoader(fetchImpl, store).refresh()
    const load = createLltLoader(fetchImpl, store)
    const cached = await load.local()
    const downloadedAt = saved.downloadedAt
    assert.equal(await load.refresh(), cached)
    assert.equal(saved.downloadedAt, downloadedAt)
    assert.equal(writes, 1)
    assert.equal(load.revision, 0)
    tag = '"second"'
    assert.notEqual(await load.refresh(), cached)
    assert.equal(writes, 2)
    assert.equal(saved.validator.etag, tag)
    assert.equal(load.revision, 1)
    assert.deepEqual(requests.map(([, match]) => match), [undefined, '"first"', '"first"'])
    assert.ok(requests.every(([url]) => url.endsWith('/an.db')))
})

test('不同下载地址不共享文件标识，切换后优先核对上次成功的地址', async () => {
    const primary = 'http://down.lltskb.com/an.db'
    const secondary = 'http://223.107.87.50:8011/an.db'
    const calls = []
    const load = createLltLoader(async (url, options) => {
        calls.push([url, options.headers?.['If-None-Match']])
        if (url === primary) throw new Error('offline')
        if (calls.length === 3) return new Response(null, { status: 304 })
        return new Response(archive(), { headers: { ETag: '"backup"' } })
    }, {
        readArchive: async () => ({
            bytes: archive(), checkedAt: Date.now(), validator: { url: primary, etag: '"primary"' },
        }),
        writeArchive: async () => {},
    })
    const first = await load.refresh()
    assert.equal(await load.refresh(), first)
    assert.deepEqual(calls, [[primary, '"primary"'], [secondary, undefined], [secondary, '"backup"']])
})
