import { timetableAutoUpdate } from '../networkFeatures.js'
import { nativeFetch } from './nativeFetch.js'
import { parseLltArchive } from './lltParser.js'
import { readEffectiveArchive, writeArchive, clearArchive } from './archiveStore.js'
import { addSupplement } from './timetables/supplements.js'
import { downloadLltDatabase } from './lltDownload.js'

const checkInterval = 7 * 24 * 60 * 60 * 1000

export async function archiveHash(bytes) {
    const digest = await crypto.subtle.digest('SHA-256', bytes)
    return Array.from(new Uint8Array(digest), byte => byte.toString(16).padStart(2, '0')).join('')
}

// A startup check may return the same bytes without an ETag.
async function decodeSnapshot(bytes) {
    const [database, hash] = await Promise.all([
        decodeArchive(bytes),
        archiveHash(bytes).catch(() => ''),
    ])
    database.archiveHash = hash
    return database
}

export async function decodeArchive(bytes) {
    if (!globalThis.Worker) return parseLltArchive(bytes)
    return new Promise((resolve, reject) => {
        const worker = new Worker(new URL('./lltWorker.js', import.meta.url), { type: 'module' })
        worker.onmessage = ({ data }) => {
            worker.terminate()
            if (data.error) reject(new Error(data.error))
            else resolve(data.database)
        }
        worker.onerror = event => {
            worker.terminate()
            reject(new Error(event.message || '时刻表解析失败'))
        }
        const copy = bytes.slice()
        worker.postMessage(copy, [copy.buffer])
    })
}

export function createLltLoader(
    fetchImpl = nativeFetch,
    store = { readArchive: readEffectiveArchive, writeArchive, clearArchive },
    bundledArchive,
    options = {},
) {
    const autoUpdate = options.autoUpdate || timetableAutoUpdate
    const publishVersion = options.publish || (database => globalThis.CRTicketAndroid?.lltVersion?.(database.version))
    let published
    const publish = database => {
        if (published === database) return
        publishVersion(database)
        published = database
    }
    let cached
    let imported = false
    let checkedAt = 0
    let validator
    let initialization
    let pending
    let clearing
    let importing
    let generation = 0
    let refreshController
    let revision = 0
    Object.defineProperty(load, 'archiveKey', {
        get: () => cached
            ? `${cached.version}:${imported ? 'import' : 'official'}:${cached.archiveHash}`
            : 'supplements',
    })
    Object.defineProperty(load, 'revision', { get: () => revision })
    Object.defineProperty(load, 'usingImported', { get: () => imported })

    async function refresh() {
        if (!autoUpdate()) return cached
        refreshController = new AbortController()
        const { signal } = refreshController
        const next = await downloadLltDatabase(
            fetchImpl, decodeSnapshot, imported ? undefined : cached?.version,
            {
                cancel: signal,
                validator: cached && !imported ? validator : undefined,
            },
        )
        signal.throwIfAborted()
        if (!autoUpdate()) return cached
        checkedAt = Date.now()
        if (next.unchanged) return cached
        validator = next.validator
        const previousKey = load.archiveKey
        cached = addSupplement(next.database)
        imported = false
        revision++
        publish(cached)
        if (previousKey !== load.archiveKey) options.onUpdate?.()
        await store.writeArchive({
            bytes: next.bytes, checkedAt, downloadedAt: checkedAt, validator, version: cached.version,
        }).catch(() => {})
        return cached
    }

    async function load(mode = 'cached') {
        const fresh = mode === 'check'
        await clearing
        if (importing) await Promise.allSettled([importing])
        const currentGeneration = generation
        if (!initialization) {
            initialization = (async () => {
                const saved = await store.readArchive(autoUpdate()).catch(() => null)
                if (saved) {
                    try {
                        cached = await decodeSnapshot(new Uint8Array(saved.bytes))
                        imported = saved.imported === true
                        if (!imported) addSupplement(cached)
                        checkedAt = saved.checkedAt || saved.downloadedAt || 0
                        validator = imported ? undefined : saved.validator
                    } catch {
                        cached = null
                    }
                }
                if (!cached && bundledArchive) {
                    try {
                        const bytes = await bundledArchive()
                        if (bytes) {
                            cached = addSupplement(await decodeSnapshot(bytes))
                        }
                    } catch {
                        // A missing or damaged bundle falls back to the online loader.
                    }
                }
            })()
        }
        await initialization
        if (currentGeneration !== generation) throw new DOMException('Cache cleared', 'AbortError')
        if (cached) publish(cached)
        if (mode === 'local') return cached
        if (!autoUpdate()) {
            if (!cached) throw new Error('本机暂无路路通数据库')
            return cached
        }
        if (!fresh && cached && !imported && Date.now() - checkedAt < checkInterval) return cached
        if (!pending) {
            // A failed check leaves the deadline unchanged so the next query can retry.
            pending = refresh().finally(() => { pending = null })
            if (cached) pending.catch(() => {})
        }
        // An already downloaded database is immediately available while checking updates.
        if (!fresh && cached) return cached
        return pending
    }

    // Quiz counts require a successful online version check, never stale fallback.
    load.fresh = () => load('check')
    load.refresh = () => load.fresh().catch(error => {
        if (!cached || error.name === 'AbortError') throw error
        return cached
    })
    load.local = () => load('local')

    load.pauseUpdates = async function pauseUpdates() {
        refreshController?.abort(new DOMException('Updates disabled', 'AbortError'))
        await Promise.allSettled([pending])
    }

    if (typeof __CRTICKET_CI__ === 'undefined' || __CRTICKET_CI__) {
        load.reloadSelection = async function reloadSelection() {
            await clearing
            await Promise.allSettled([importing, initialization])
            if (imported) {
                generation++
                revision++
                cached = undefined
                published = undefined
                imported = false
                initialization = undefined
                checkedAt = 0
                validator = undefined
                publishVersion({ version: '' })
            }
        }

        load.importArchive = function importArchive(
            bytes, commit = archive => store.writeArchive(archive),
        ) {
            if (importing) return Promise.reject(new Error('正在导入路路通数据'))
            const previousClear = clearing
            importing = (async () => {
                if (autoUpdate()) throw new Error('请先关闭自动更新')
                const next = await decodeSnapshot(bytes)
                await previousClear
                await load.pauseUpdates()
                await Promise.allSettled([initialization])
                if (autoUpdate()) throw new Error('请先关闭自动更新')
                // Commit before replacing memory so a failed save preserves the current database.
                await commit({ bytes, checkedAt: 0, imported: true }, next.version)
                generation++
                cached = next
                imported = true
                revision++
                checkedAt = 0
                validator = undefined
                initialization = Promise.resolve()
                publish(next)
                return next
            })().finally(() => { importing = undefined })
            return importing
        }

    }

    load.clear = function clear() {
        if (clearing) return clearing
        generation++
        revision++
        refreshController?.abort(new DOMException('Cache cleared', 'AbortError'))
        clearing = (async () => {
            // An initialization or download must not write the archive back after cleanup.
            await Promise.allSettled([initialization, pending, importing])
            if (imported && cached) {
                await store.clearArchive()
                initialization = Promise.resolve()
                pending = undefined
                return
            }
            cached = undefined
            imported = false
            published = undefined
            checkedAt = 0
            validator = undefined
            initialization = undefined
            pending = undefined
            await store.clearArchive()
        })().finally(() => {
            clearing = undefined
            options.onUpdate?.()
        })
        return clearing
    }
    return load
}

async function readBundledArchive() {
    const response = await fetch('/offline/an.db', { cache: 'no-store' })
    if (!response.ok) return null
    return new Uint8Array(await response.arrayBuffer())
}

export const loadLltDatabase = createLltLoader(undefined, undefined, readBundledArchive, {
    onUpdate: () => globalThis.window?.dispatchEvent?.(new Event('crticket-archive-updated')),
})
