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
  validator, cancel,
}) {
  const signal = AbortSignal.any([cancel, AbortSignal.timeout(90000)])
  // Only the source that supplied the archive can validate its ETag.
  const sources = validator?.url === secondary ? [secondary, primary] : [primary, secondary]
  let officialError
  for (const url of sources) {
    try {
      // Leave a full minute for the second host when a request stalls on the first.
      const timeout = url === sources[0] ? 30000 : 60000
      const tag = validator?.url === url ? validator.etag : undefined
      const result = await download(fetchImpl, url, signal, timeout, tag)
      if (result.unchanged) return result
      const { bytes, etag } = result
      const database = await parse(bytes)
      signal.throwIfAborted()
      if (current && database.version < current) {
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
