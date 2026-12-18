const base = 'http://down.lltskb.com'
const primary = `${base}/an.db`
const secondary = 'http://223.107.87.50:8011/an.db'
const repository = 'sam28403/CRTicket-Android'
const directory = `https://api.github.com/repos/${repository}/contents/data?ref=master`
const maxArchiveBytes = 16 * 1024 * 1024

async function download(fetchImpl, url, deadline, timeout, etag) {
  const signal = AbortSignal.any([deadline, AbortSignal.timeout(timeout)])
  signal.throwIfAborted()
  const headers = etag ? { 'If-None-Match': etag } : undefined
  const response = await fetchImpl(url, { signal, timeout, headers })
  signal.throwIfAborted()
  if (etag && response.status === 304) return { unchanged: true }
  if (!response.ok) throw new Error('路路通数据下载失败')
  const bytes = new Uint8Array(await response.arrayBuffer())
  signal.throwIfAborted()
  if (bytes.length > maxArchiveBytes) throw new Error('路路通数据包过大')
  return { bytes, etag: response.headers?.get('etag') }
}

async function manifestVersion(fetchImpl, signal) {
  const { bytes } = await download(fetchImpl, `${base}/android.ver`, signal, 15000)
  const manifest = new TextDecoder().decode(bytes)
    .replace('"name": 应用宝"', '"name": "应用宝"')
  const version = JSON.parse(manifest).version?.data
  if (typeof version !== 'string' || !/^\d{8}$/.test(version)) throw new Error('路路通版本响应异常')
  return version
}

async function githubDatabase(fetchImpl, parse, current, cancel) {
  // 独立计时，官方源耗尽 90 秒后仍能在前端请求时限内尝试备用源。
  const signal = AbortSignal.any([cancel, AbortSignal.timeout(40000)])
  const { bytes } = await download(fetchImpl, directory, signal, 10000)
  const entries = JSON.parse(new TextDecoder().decode(bytes))
  const latest = entries
    .filter(entry => entry.type === 'file' && /^\d{8}\.db$/.test(entry.name))
    .map(entry => entry.name.slice(0, 8))
    .sort().at(-1)
  if (!latest || (current && latest < current)) throw new Error('备用源没有可用的时刻表')
  const url = `https://raw.githubusercontent.com/${repository}/master/data/${latest}.db`
  const { bytes: archive } = await download(fetchImpl, url, signal, 40000)
  const database = await parse(archive)
  signal.throwIfAborted()
  if (database.version !== latest) throw new Error('备用时刻表与文件名版本不一致')
  return { database, bytes: archive }
}

export async function downloadLltDatabase(fetchImpl, parse, current, {
  forceDownload, manual, validator, cancel,
}) {
  const signal = AbortSignal.any([cancel, AbortSignal.timeout(90000)])
  let version
  if (!forceDownload) {
    version = await manifestVersion(fetchImpl, signal).catch(() => null)
    if (current && version && version <= current) return null
  }

  // 清单不可用时优先访问不同主机上的官方备用包。
  // An ETag is only valid for the URL that supplied the cached archive.
  const preferSecondary = version === null || validator?.url === secondary
  const sources = preferSecondary ? [secondary, primary] : [primary, secondary]
  let officialError
  for (const url of sources) {
    try {
      // Leave a full minute for the second host when a pull refresh stalls on the first.
      const timeout = manual && url === sources[0] ? 30000 : 60000
      const tag = validator?.url === url ? validator.etag : undefined
      const result = await download(fetchImpl, url, signal, timeout, tag)
      if (result.unchanged) return result
      const { bytes, etag } = result
      const database = await parse(bytes)
      signal.throwIfAborted()
      if ((version && database.version < version) || (current && database.version < current)) {
        throw new Error('路路通正在更新数据，请稍后重试')
      }
      return { database, bytes, validator: etag ? { url, etag } : undefined }
    } catch (error) {
      cancel.throwIfAborted()
      officialError = error
    }
  }
  try {
    return await githubDatabase(fetchImpl, parse, current, cancel)
  } catch {
    cancel.throwIfAborted()
    throw officialError
  }
}
