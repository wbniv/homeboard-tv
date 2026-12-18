// Watch-together probe service (throwaway): see docs/plans/2026-12-18-watch-together-measurements.md.
//
//   /config                      ICE servers for the page (STUN/TURN), and the service's clock
//   /room/:id/ws                 clock and coordination: members, the host's announcements, ping/pong
//   /room/:id/tracker            route C: a WebSocket BitTorrent tracker (the WebTorrent protocol), the only one pages use
//   /a/:key                      route A: GET/HEAD with Range from R2; POST .../mpu, PUT .../mpu/:upload/:part,
//                                POST .../mpu/:upload/complete for the host's multipart upload
//   /b/:id/meta                  route B: the host describes the file before sending pieces
//   /b/:id/piece/:i              route B: the host PUTs one piece; held until it fits the memory window
//   /b/:id/video?v=NAME          route B: a viewer plays this like a file; Range requests stream from memory
//   /b/:id/stats                 route B: what the Durable Object holds and has passed on
//
// Everything a room knows lives in one Durable Object's memory; nothing of route B is stored.

const json = (value, status = 200) =>
  new Response(JSON.stringify(value), { status, headers: { 'content-type': 'application/json', 'cache-control': 'no-store' } })

export default {
  async fetch(request, env) {
    const url = new URL(request.url)
    const parts = url.pathname.split('/').filter(Boolean)
    if (url.pathname === '/config') return json({ iceServers: JSON.parse(env.ICE_SERVERS || '[]'), now: Date.now() })
    if ((parts[0] === 'room' || parts[0] === 'b') && parts[1]) return env.ROOM.get(env.ROOM.idFromName(parts[1])).fetch(request)
    if (parts[0] === 'a' && parts[1]) return routeA(request, env, parts)
    return env.ASSETS.fetch(request)
  },
}

// Parses a single "bytes=" range against a known size. Returns {offset, length} or null for the whole file.
function parseRange(header, size) {
  const m = /^bytes=(\d*)-(\d*)$/.exec(header || '')
  if (!m) return null
  if (m[1] === '') {
    const n = Math.min(Number(m[2]), size)
    return { offset: size - n, length: n }
  }
  const start = Number(m[1])
  const end = m[2] === '' ? size - 1 : Math.min(Number(m[2]), size - 1)
  return { offset: start, length: end - start + 1 }
}

async function routeA(request, env, parts) {
  const key = parts[1]
  if (parts[2] === 'mpu') {
    if (request.method === 'POST' && !parts[3]) {
      const upload = await env.STORE.createMultipartUpload(key, { httpMetadata: { contentType: 'video/mp4' } })
      return json({ uploadId: upload.uploadId })
    }
    const upload = env.STORE.resumeMultipartUpload(key, parts[3])
    if (request.method === 'PUT' && parts[4]) {
      const part = await upload.uploadPart(Number(parts[4]), request.body)
      return json({ partNumber: part.partNumber, etag: part.etag })
    }
    if (request.method === 'POST' && parts[4] === 'complete') {
      const object = await upload.complete(await request.json())
      return json({ key: object.key, size: object.size })
    }
    return json({ error: 'bad multipart request' }, 400)
  }
  const head = await env.STORE.head(key)
  if (!head) return json({ error: 'not stored' }, 404)
  const size = head.size
  const range = parseRange(request.headers.get('range'), size)
  if (range && (range.offset >= size || range.length <= 0))
    return new Response(null, { status: 416, headers: { 'content-range': `bytes */${size}` } })
  const headers = new Headers({ 'accept-ranges': 'bytes', 'content-type': 'video/mp4', 'cache-control': 'no-store' })
  if (request.method === 'HEAD') {
    headers.set('content-length', String(size))
    return new Response(null, { headers })
  }
  const body = r2Stream(env, key, range ? range.offset : 0, range ? range.length : size)
  if (!range) {
    headers.set('content-length', String(size))
    return new Response(body, { headers })
  }
  headers.set('content-length', String(range.length))
  headers.set('content-range', `bytes ${range.offset}-${range.offset + range.length - 1}/${size}`)
  return new Response(body, { status: 206, headers })
}

// Reads a long range as a series of bounded 4 MiB R2 reads, one ahead of the viewer. Local R2 (wrangler dev's
// simulator) holds back an open-ended range at a non-zero offset until it has read the whole range, about 16 ms per MB
// (2026-12-18: `bytes=9000000-` of the 362 MB test file took 5.7 s to its first megabyte, `bytes=9000000-10048575`
// 66 ms), and browsers ask for media with exactly such open-ended ranges. Real R2 streams; Part 2 checks that.
const R2_STEP = 4 * 1024 * 1024
function r2Stream(env, key, offset, length) {
  let pos = offset
  const end = offset + length
  return new ReadableStream({
    async pull(controller) {
      if (pos >= end) return controller.close()
      const n = Math.min(R2_STEP, end - pos)
      const object = await env.STORE.get(key, { range: { offset: pos, length: n } })
      controller.enqueue(new Uint8Array(await object.arrayBuffer()))
      pos += n
    },
  }, { highWaterMark: 1 })
}

const CHUNK = 64 * 1024
const BEHIND = 8 // pieces kept behind the slowest viewer, for small jumps back
const VIEWER_IDLE_MS = 30_000

export class Room {
  constructor(state, env) {
    this.members = new Map() // WebSocket -> {name, role}
    this.announcements = {} // key -> value, replayed to late joiners
    this.swarms = new Map() // info_hash -> Map(peer_id -> {ws, seeder})
    this.trackerLog = [] // who was introduced to whom, for the address census
    this.b = null
  }

  async fetch(request) {
    const url = new URL(request.url)
    const parts = url.pathname.split('/').filter(Boolean)
    if (parts[0] === 'room' && parts[2] === 'ws') return this.accept((ws) => this.onClient(ws))
    if (parts[0] === 'room' && parts[2] === 'tracker') return this.accept((ws) => this.onTrackerSocket(ws))
    if (parts[0] === 'room' && parts[2] === 'tracker-log') return json(this.trackerLog)
    if (parts[0] === 'b') {
      if (parts[2] === 'meta' && request.method === 'POST') return this.bMeta(await request.json())
      if (parts[2] === 'piece' && request.method === 'PUT') return this.bPiece(Number(parts[3]), request)
      if (parts[2] === 'video') return this.bVideo(request, url.searchParams.get('v') || 'anon')
      if (parts[2] === 'stats') return json(this.bStats())
    }
    return json({ error: 'not found' }, 404)
  }

  accept(onOpen) {
    const pair = new WebSocketPair()
    pair[1].accept()
    onOpen(pair[1])
    return new Response(null, { status: 101, webSocket: pair[0] })
  }

  // ── Clock and coordination ────────────────────────────────────────────────
  broadcast(message) {
    const text = JSON.stringify(message)
    for (const ws of this.members.keys()) try { ws.send(text) } catch {}
  }

  memberList() {
    return [...this.members.values()]
  }

  onClient(ws) {
    this.members.set(ws, { name: '?', role: '?' })
    ws.addEventListener('message', (event) => {
      let m
      try { m = JSON.parse(event.data) } catch { return }
      if (m.type === 'ping') return ws.send(JSON.stringify({ type: 'pong', c: m.c, s: Date.now() }))
      if (m.type === 'hello') {
        this.members.set(ws, { name: String(m.name), role: String(m.role) })
        ws.send(JSON.stringify({ type: 'announcements', value: this.announcements }))
        return this.broadcast({ type: 'members', value: this.memberList() })
      }
      if (m.type === 'announce') {
        this.announcements[m.key] = m.value
        return this.broadcast({ type: 'announce', key: m.key, value: m.value })
      }
    })
    const gone = () => {
      this.members.delete(ws)
      this.broadcast({ type: 'members', value: this.memberList() })
    }
    ws.addEventListener('close', gone)
    ws.addEventListener('error', gone)
  }

  // ── Route C: WebSocket tracker (bittorrent-tracker's WebRTC protocol) ────────
  // The tracker only forwards WebRTC offers and answers between members of this room; pieces never pass through it.
  onTrackerSocket(ws) {
    const mine = new Set() // `${info_hash}\n${peer_id}` this socket announced
    ws.addEventListener('message', (event) => {
      let m
      try { m = JSON.parse(event.data) } catch { return }
      if (m.action === 'scrape') {
        const files = {}
        for (const ih of [].concat(m.info_hash || [...this.swarms.keys()])) files[ih] = this.counts(ih)
        return ws.send(JSON.stringify({ action: 'scrape', files }))
      }
      if (m.action !== 'announce' || typeof m.info_hash !== 'string' || typeof m.peer_id !== 'string') return
      const ih = m.info_hash
      if (!this.swarms.has(ih)) this.swarms.set(ih, new Map())
      const swarm = this.swarms.get(ih)
      if (m.answer !== undefined) {
        const to = swarm.get(m.to_peer_id)
        this.trackerLog.push({ t: Date.now(), kind: 'answer', from: hex(m.peer_id), to: hex(m.to_peer_id || ''), delivered: !!to })
        if (to) to.ws.send(JSON.stringify({ action: 'announce', answer: m.answer, offer_id: m.offer_id, peer_id: m.peer_id, info_hash: ih }))
        return
      }
      if (m.event === 'stopped') {
        swarm.delete(m.peer_id)
        mine.delete(`${ih}\n${m.peer_id}`)
        return
      }
      swarm.set(m.peer_id, { ws, seeder: m.left === 0 || m.event === 'completed' })
      mine.add(`${ih}\n${m.peer_id}`)
      ws.send(JSON.stringify({ action: 'announce', interval: 120, info_hash: ih, ...this.counts(ih) }))
      const offers = Array.isArray(m.offers) ? m.offers : []
      const others = [...swarm.entries()].filter(([id]) => id !== m.peer_id)
      for (let i = others.length - 1; i > 0; i--) {
        const j = Math.floor(Math.random() * (i + 1))
        ;[others[i], others[j]] = [others[j], others[i]]
      }
      const n = Math.min(offers.length, others.length, Number(m.numwant) || 50)
      for (let i = 0; i < n; i++) {
        const [id, peer] = others[i]
        this.trackerLog.push({ t: Date.now(), kind: 'offer', from: hex(m.peer_id), to: hex(id) })
        peer.ws.send(JSON.stringify({ action: 'announce', offer: offers[i].offer, offer_id: offers[i].offer_id, peer_id: m.peer_id, info_hash: ih }))
      }
    })
    const gone = () => {
      for (const key of mine) {
        const [ih, id] = key.split('\n')
        this.swarms.get(ih)?.delete(id)
      }
    }
    ws.addEventListener('close', gone)
    ws.addEventListener('error', gone)
  }

  counts(ih) {
    const swarm = this.swarms.get(ih) || new Map()
    let complete = 0
    for (const p of swarm.values()) if (p.seeder) complete++
    return { complete, incomplete: swarm.size - complete }
  }

  // ── Route B: passed through memory ─────────────────────────────────────────
  // The host sends the pieces holding the index first (pinned), then the rest in order. A piece is accepted only when it
  // is within `windowPieces` of the slowest viewer, so memory holds about the window plus a few pieces behind; the
  // host's upload waits otherwise. A viewer's position is the last unpinned piece the service wrote to it.
  bMeta(meta) {
    for (const s of this.b?.streams || []) s.fail('restarted')
    this.b = {
      size: meta.size, ps: meta.pieceSize, n: Math.ceil(meta.size / meta.pieceSize),
      window: meta.windowPieces, pinned: new Set(meta.pinned || []),
      pieces: new Map(), evicted: new Set(), arrivals: new Map(), spaceWaiters: [],
      viewers: new Map(), streams: new Set(),
      received: 0, sent: 0, heldBytes: 0, peakHeldBytes: 0, peakHeldPieces: 0, aborted: 0, startedAt: Date.now(),
    }
    return json({ ok: true, n: this.b.n })
  }

  bLow() {
    const b = this.b
    let low = Infinity
    const now = Date.now()
    for (const [name, v] of b.viewers) {
      if (v.active === 0 && now - v.lastSeen > VIEWER_IDLE_MS) { b.viewers.delete(name); continue }
      low = Math.min(low, v.pos)
    }
    return low === Infinity ? 0 : low
  }

  bFits(i) {
    return this.b.pinned.has(i) || i < this.bLow() + this.b.window
  }

  bWake() {
    const waiters = this.b.spaceWaiters
    this.b.spaceWaiters = []
    for (const resolve of waiters) resolve()
  }

  bEvict() {
    const b = this.b
    const keepFrom = this.bLow() - BEHIND
    for (const [i, buf] of b.pieces) {
      if (i < keepFrom && !b.pinned.has(i)) {
        b.pieces.delete(i)
        b.evicted.add(i)
        b.heldBytes -= buf.length
      }
    }
  }

  async bPiece(i, request) {
    const b = this.b
    if (!b || !(i >= 0 && i < b.n)) return json({ error: 'no such piece' }, 400)
    const waitStart = Date.now()
    while (this.b === b && !this.bFits(i)) await new Promise((resolve) => b.spaceWaiters.push(resolve))
    const waitedMs = Date.now() - waitStart
    const buf = new Uint8Array(await request.arrayBuffer())
    if (this.b !== b) return json({ error: 'restarted' }, 409)
    b.pieces.set(i, buf)
    b.evicted.delete(i)
    b.received += buf.length
    b.heldBytes += buf.length
    b.peakHeldBytes = Math.max(b.peakHeldBytes, b.heldBytes)
    b.peakHeldPieces = Math.max(b.peakHeldPieces, b.pieces.size)
    for (const resolve of b.arrivals.get(i) || []) resolve()
    b.arrivals.delete(i)
    this.bEvict()
    return json({ ok: true, waitedMs })
  }

  bVideo(request, viewer) {
    const b = this.b
    if (!b) return json({ error: 'not started' }, 503)
    const range = parseRange(request.headers.get('range'), b.size) || { offset: 0, length: b.size }
    if (range.offset >= b.size) return new Response(null, { status: 416, headers: { 'content-range': `bytes */${b.size}` } })
    const end = range.offset + range.length - 1
    if (!b.viewers.has(viewer)) b.viewers.set(viewer, { pos: 0, active: 0, lastSeen: Date.now(), sent: 0 })
    const v = b.viewers.get(viewer)
    const { readable, writable } = new TransformStream(undefined, undefined, { highWaterMark: 4 })
    const writer = writable.getWriter()
    const stream = { fail: (why) => { b.aborted++; writer.abort(why).catch(() => {}) } }
    b.streams.add(stream)
    v.active++
    const pump = async () => {
      let off = range.offset
      while (off <= end) {
        const i = Math.floor(off / b.ps)
        if (!b.pinned.has(i) && i > v.pos) {
          v.pos = i
          this.bEvict()
          this.bWake()
        }
        if (!b.pieces.has(i)) {
          if (b.evicted.has(i)) throw new Error(`piece ${i} already left memory`)
          await new Promise((resolve) => {
            if (!b.arrivals.has(i)) b.arrivals.set(i, [])
            b.arrivals.get(i).push(resolve)
          })
          continue
        }
        const buf = b.pieces.get(i)
        const from = off - i * b.ps
        const to = Math.min(buf.length, end - i * b.ps + 1)
        for (let k = from; k < to; k += CHUNK) {
          const slice = buf.subarray(k, Math.min(k + CHUNK, to))
          await writer.ready
          await writer.write(slice)
          b.sent += slice.length
          v.sent += slice.length
        }
        off = i * b.ps + to
      }
      await writer.close()
    }
    pump()
      .catch(() => { b.aborted++; writer.abort('gone').catch(() => {}) })
      .finally(() => {
        b.streams.delete(stream)
        v.active--
        v.lastSeen = Date.now()
        this.bWake()
      })
    return new Response(readable, {
      status: request.headers.get('range') ? 206 : 200,
      headers: {
        'accept-ranges': 'bytes', 'content-type': 'video/mp4', 'cache-control': 'no-store',
        'content-length': String(range.length), 'content-range': `bytes ${range.offset}-${end}/${b.size}`,
      },
    })
  }

  bStats() {
    const b = this.b
    if (!b) return { started: false }
    const viewers = {}
    for (const [name, v] of b.viewers) viewers[name] = { pos: v.pos, active: v.active, sent: v.sent }
    return {
      started: true, n: b.n, pieceSize: b.ps, windowPieces: b.window, received: b.received, sent: b.sent,
      heldBytes: b.heldBytes, heldPieces: b.pieces.size, peakHeldBytes: b.peakHeldBytes, peakHeldPieces: b.peakHeldPieces,
      low: this.bLow(), aborted: b.aborted, viewers,
    }
  }
}

function hex(binary) {
  let out = ''
  for (let i = 0; i < binary.length; i++) out += binary.charCodeAt(i).toString(16).padStart(2, '0')
  return out
}
