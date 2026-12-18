// Watch-together probe page (throwaway). Three ways to get the host's video to friends:
//   A  the host uploads it to storage (R2), then everyone plays byte ranges of the stored copy
//   B  the host sends pieces to the service, which keeps only a window in memory and streams them to viewers
//   C  browsers pass pieces to each other with WebTorrent over WebRTC; the service is the only tracker
// Everything measured is kept in `window.probe` and reported to the driver through `window.probeEvent` if present.
// No public trackers, ever: WebTorrent adds these to any torrent it does not yet know to be private.
globalThis.WEBTORRENT_ANNOUNCE = []

const q = new URLSearchParams(location.search)
const route = (q.get('route') || 'A').toUpperCase()
const role = q.get('role') || 'friend'
const room = q.get('room') || 'probe'
const name = q.get('name') || `${role}-${Math.random().toString(36).slice(2, 6)}`
const friendsExpected = Number(q.get('friends') || 3)
const share = role === 'host' || q.get('share') !== '0' // the host always passes the video on
const playing = q.get('play') !== '0' // play=0: a friend only downloads, rarest piece first, as when the file spreads before the evening
const windowSeconds = Number(q.get('windowSeconds') || 90)
const PIECE = 1024 * 1024 // route B piece size
const PART = 16 * 1024 * 1024 // route A multipart part size
const video = document.getElementById('video')
const wsBase = `${location.protocol === 'https:' ? 'wss' : 'ws'}://${location.host}`

const probe = (window.probe = {
  route, role, room, name, share, playing: q.get('play') !== '0', startedAt: Date.now(), events: [], stalls: [], peers: [],
  clock: { offsetMs: null, rttMs: null }, firstFrameAt: null, sourceAt: null, finished: false, error: null,
  bytes: {}, torrent: null, relay: null,
})

function log(kind, data = {}) {
  const event = { t: Date.now(), kind, ...data }
  probe.events.push(event)
  if (window.probeEvent) window.probeEvent(event)
  document.getElementById('status').textContent = `${kind} ${JSON.stringify(data).slice(0, 200)}`
}
window.addEventListener('error', (e) => { probe.error = String(e.message); log('page-error', { message: String(e.message) }) })
window.addEventListener('unhandledrejection', (e) => { probe.error = String(e.reason); log('page-error', { message: String(e.reason?.stack || e.reason) }) })

// ── Record every WebRTC connection, to tell direct from relayed ────────────────
const peerConnections = []
const NativePC = window.RTCPeerConnection
window.RTCPeerConnection = function (...args) {
  const pc = new NativePC(...args)
  peerConnections.push(pc)
  return pc
}
window.RTCPeerConnection.prototype = NativePC.prototype
Object.setPrototypeOf(window.RTCPeerConnection, NativePC)

async function peerStats() {
  const out = []
  for (const pc of peerConnections) {
    const report = await pc.getStats()
    const byId = new Map()
    report.forEach((s) => byId.set(s.id, s))
    let pair = null
    report.forEach((s) => {
      if (s.type === 'transport' && s.selectedCandidatePairId) pair = byId.get(s.selectedCandidatePairId)
    })
    if (!pair) report.forEach((s) => { if (s.type === 'candidate-pair' && s.nominated && s.state === 'succeeded') pair = s })
    const local = pair && byId.get(pair.localCandidateId)
    const remote = pair && byId.get(pair.remoteCandidateId)
    out.push({
      state: pc.connectionState,
      local: local ? `${local.candidateType}/${local.protocol} ${local.address}:${local.port}` : null,
      remote: remote ? `${remote.candidateType}/${remote.protocol} ${remote.address}:${remote.port}` : null,
      relayed: !!(local && remote && (local.candidateType === 'relay' || remote.candidateType === 'relay')),
      sent: pair?.bytesSent || 0, received: pair?.bytesReceived || 0,
    })
  }
  return out
}

// ── Clock and coordination ─────────────────────────────────────────────────────
const announcements = {}
const waiters = []
let members = []
function waitFor(predicate) {
  return new Promise((resolve) => {
    const check = () => { const v = predicate(); if (v) { resolve(v); return true } return false }
    if (!check()) waiters.push(check)
  })
}
function wake() {
  for (let i = waiters.length - 1; i >= 0; i--) if (waiters[i]()) waiters.splice(i, 1)
}

const ws = new WebSocket(`${wsBase}/room/${encodeURIComponent(room)}/ws`)
const send = (m) => ws.send(JSON.stringify(m))
ws.addEventListener('open', () => {
  send({ type: 'hello', name, role })
  setInterval(() => send({ type: 'ping', c: Date.now() }), 1000)
})
ws.addEventListener('message', (event) => {
  const m = JSON.parse(event.data)
  if (m.type === 'pong') {
    const now = Date.now()
    const rtt = now - m.c
    if (probe.clock.rttMs === null || rtt <= probe.clock.rttMs * 1.5) {
      probe.clock.rttMs = rtt
      probe.clock.offsetMs = m.s - (m.c + rtt / 2)
    }
  } else if (m.type === 'announcements') Object.assign(announcements, m.value)
  else if (m.type === 'announce') announcements[m.key] = m.value
  else if (m.type === 'members') members = m.value
  wake()
})
ws.addEventListener('close', () => log('room-closed'))
const announce = (key, value) => send({ type: 'announce', key, value })

// ── Playback measurement ───────────────────────────────────────────────────────
let stallStart = null
video.addEventListener('waiting', () => {
  if (probe.firstFrameAt && stallStart === null) { stallStart = Date.now(); log('stall-start', { pos: video.currentTime }) }
})
video.addEventListener('playing', () => {
  if (stallStart !== null) {
    const ms = Date.now() - stallStart
    probe.stalls.push({ at: stallStart, ms, pos: video.currentTime })
    log('stall-end', { ms, pos: video.currentTime })
    stallStart = null
  }
})
for (const kind of ['loadedmetadata', 'canplay', 'ended', 'seeking', 'seeked'])
  video.addEventListener(kind, () => log(`video-${kind}`, { pos: video.currentTime }))
video.addEventListener('error', () => log('video-error', { code: video.error?.code, message: video.error?.message }))

function play(src, label) {
  probe.sourceAt = Date.now()
  log('source', { label, src: src.startsWith('blob:') ? 'blob' : src })
  video.src = src
  video.requestVideoFrameCallback((now, meta) => {
    probe.firstFrameAt = Date.now()
    log('first-frame', { ms: probe.firstFrameAt - probe.sourceAt, mediaTime: meta.mediaTime })
  })
  video.play().catch((e) => log('play-rejected', { message: String(e) }))
}

const ended = new Promise((resolve) => video.addEventListener('ended', resolve, { once: true }))

// ── Host's file and its index ────────────────────────────────────────────────────
function hostFile() {
  const input = document.getElementById('file')
  return input.files[0] || new Promise((resolve) => input.addEventListener('change', () => resolve(input.files[0]), { once: true }))
}

// Top-level MP4 boxes, to find which pieces hold the index (moov) so route B can send and keep them first.
async function boxes(file) {
  const out = []
  let off = 0
  while (off + 8 <= file.size) {
    const head = new DataView(await file.slice(off, off + 16).arrayBuffer())
    let size = head.getUint32(0)
    const type = String.fromCharCode(head.getUint8(4), head.getUint8(5), head.getUint8(6), head.getUint8(7))
    if (size === 1) size = Number(head.getBigUint64(8))
    if (size === 0) size = file.size - off
    out.push({ type, off, size })
    off += size
  }
  return out
}

// ── Route A: storage ─────────────────────────────────────────────────────────────
async function hostA(file) {
  const key = `${room}.mp4`
  log('upload-start', { size: file.size })
  const { uploadId } = await (await fetch(`/a/${key}/mpu`, { method: 'POST' })).json()
  const parts = []
  for (let i = 0, n = 1; i < file.size; i += PART, n++) {
    const res = await fetch(`/a/${key}/mpu/${uploadId}/${n}`, { method: 'PUT', body: file.slice(i, i + PART) })
    parts.push(await res.json())
    probe.bytes.uploaded = Math.min(file.size, i + PART)
  }
  await fetch(`/a/${key}/mpu/${uploadId}/complete`, { method: 'POST', body: JSON.stringify(parts) })
  log('upload-done', { ms: Date.now() - probe.events.find((e) => e.kind === 'upload-start').t })
  announce('A', { key, size: file.size })
  play(`/a/${key}`, 'storage')
}

// ── Route B: passed through memory ──────────────────────────────────────────────
async function hostB(file) {
  const list = await boxes(file)
  const moov = list.find((b) => b.type === 'moov')
  const pinned = new Set([0])
  for (let i = Math.floor(moov.off / PIECE); i <= Math.floor((moov.off + moov.size - 1) / PIECE); i++) pinned.add(i)
  const duration = await new Promise((resolve) => {
    const probeVideo = document.createElement('video')
    probeVideo.preload = 'metadata'
    probeVideo.onloadedmetadata = () => resolve(probeVideo.duration)
    probeVideo.src = URL.createObjectURL(file)
  })
  const windowPieces = Math.ceil((windowSeconds * file.size) / duration / PIECE)
  play(URL.createObjectURL(file), 'local')
  log('relay-plan', { boxes: list.map((b) => `${b.type}@${b.off}`).join(' '), pinned: [...pinned], windowPieces })
  await waitFor(() => members.filter((m) => m.role === 'friend').length >= friendsExpected)
  await fetch(`/b/${room}/meta`, { method: 'POST', body: JSON.stringify({ size: file.size, pieceSize: PIECE, windowPieces, pinned: [...pinned] }) })
  const n = Math.ceil(file.size / PIECE)
  const order = [...[...pinned].sort((a, b) => b - a), ...Array.from({ length: n }, (_, i) => i).filter((i) => !pinned.has(i))]
  probe.relay = { sent: 0, waitedMs: 0, startedAt: Date.now(), n }
  let next = 0
  let announced = false
  const worker = async () => {
    while (next < order.length) {
      const i = order[next++]
      const res = await fetch(`/b/${room}/piece/${i}`, { method: 'PUT', body: file.slice(i * PIECE, (i + 1) * PIECE) })
      const r = await res.json()
      probe.relay.sent += Math.min(PIECE, file.size - i * PIECE)
      probe.relay.waitedMs += r.waitedMs || 0
      if (!announced && !pinned.has(i)) { announced = true; announce('B', { size: file.size }) }
    }
  }
  await Promise.all([worker(), worker()])
  probe.relay.doneAt = Date.now()
  log('relay-sent', { ms: probe.relay.doneAt - probe.relay.startedAt, waitedMs: probe.relay.waitedMs })
}

// ── Route C: friends pass it on ──────────────────────────────────────────────────
const trackerUrl = `${wsBase}/room/${encodeURIComponent(room)}/tracker`
async function torrentClient() {
  // Imported only now, after the RTCPeerConnection wrapper above is in place: a static import is hoisted and would run first.
  const { default: WebTorrent } = await import('./webtorrent.min.js')
  const config = await (await fetch('/config')).json()
  probe.iceServers = config.iceServers.map((s) => s.urls)
  return new WebTorrent({ dht: false, lsd: false, utPex: false, natUpnp: false, natPmp: false, tracker: { rtcConfig: { iceServers: config.iceServers } } })
}

function watchTorrent(torrent) {
  const update = () => {
    probe.torrent = {
      infoHash: torrent.infoHash, private: torrent.private, announce: torrent.announce, progress: torrent.progress,
      downloaded: torrent.downloaded, uploaded: torrent.uploaded, numPeers: torrent.numPeers, done: torrent.done,
      wires: torrent.wires.map((w) => ({ amChoking: w.amChoking, amInterested: w.amInterested, peerChoking: w.peerChoking, peerInterested: w.peerInterested, down: w.downloaded, up: w.uploaded, requests: w.requests.length })),
    }
  }
  setInterval(update, 1000)
  update()
  torrent.on('done', () => { update(); probe.torrentDoneAt = Date.now(); log('torrent-done', { downloaded: torrent.downloaded }) })
  torrent.on('wire', (wire, addr) => {
    log('wire', { addr, peerId: wire.peerId })
    if (!share) {
      // This friend passes nothing on: never let any peer download from us.
      wire.unchoke = () => {}
      wire.choke()
    }
  })
}

async function hostC(file) {
  const client = await torrentClient()
  log('seed-start', { size: file.size })
  const torrent = await new Promise((resolve) =>
    client.seed(file, { name: 'watch.mp4', private: true, pieceLength: 512 * 1024, announceList: [[trackerUrl]], announce: [trackerUrl] }, resolve))
  log('seed-ready', { infoHash: torrent.infoHash, pieceLength: torrent.pieceLength, pieces: torrent.pieces.length, private: torrent.private })
  watchTorrent(torrent)
  announce('C', { magnet: torrent.magnetURI })
  play(URL.createObjectURL(file), 'local')
}

async function friendC() {
  const registration = await navigator.serviceWorker.register('/sw.min.js', { scope: '/' })
  await navigator.serviceWorker.ready
  const client = await torrentClient()
  client.createServer({ controller: registration })
  const { magnet } = await waitFor(() => announcements.C)
  log('magnet', { magnet })
  const torrent = await new Promise((resolve) => {
    const t = client.add(magnet, { announce: [trackerUrl], strategy: playing ? 'sequential' : 'rarest' })
    watchTorrent(t)
    t.on('metadata', () => resolve(t))
  })
  log('metadata', { private: torrent.private, announce: torrent.announce, pieceLength: torrent.pieceLength })
  if (playing) play(torrent.files[0].streamURL, 'torrent')
  else probe.sourceAt = Date.now()
}

// ── Sampling, every second ─────────────────────────────────────────────────────────
setInterval(async () => {
  if (peerConnections.length) probe.peers = await peerStats()
  const b = video.buffered
  probe.sample = {
    t: Date.now(), pos: video.currentTime, paused: video.paused, readyState: video.readyState,
    bufferedTo: b.length ? b.end(b.length - 1) : 0, serviceNow: probe.clock.offsetMs === null ? null : Date.now() + probe.clock.offsetMs,
  }
  document.getElementById('numbers').textContent = JSON.stringify(
    { route, role, name, clock: probe.clock, sample: probe.sample, stalls: probe.stalls.length, torrent: probe.torrent, relay: probe.relay, peers: probe.peers, members }, null, 1)
}, 1000)

// ── Main ─────────────────────────────────────────────────────────────────────────
async function main() {
  await new Promise((resolve) => ws.addEventListener('open', resolve, { once: true }))
  log('joined', { route, role, name, share })
  if (role === 'host') {
    const file = await hostFile()
    log('file', { name: file.name, size: file.size })
    await { A: hostA, B: hostB, C: hostC }[route](file)
    await waitFor(() => Object.keys(announcements).filter((k) => k.startsWith('done:')).length >= friendsExpected)
    announce('end', { at: Date.now() })
  } else {
    if (route === 'A') { const a = await waitFor(() => announcements.A); play(`/a/${a.key}`, 'storage') }
    if (route === 'B') { await waitFor(() => announcements.B); play(`/b/${room}/video?v=${encodeURIComponent(name)}`, 'relay') }
    if (route === 'C') await friendC()
    if (route !== 'C' || playing) await ended
    if (route === 'C') await waitFor(() => probe.torrent?.done)
    log('friend-done')
    announce(`done:${name}`, { at: Date.now() })
    await waitFor(() => announcements.end)
  }
  if (peerConnections.length) probe.peers = await peerStats()
  probe.finished = true
  log('finished')
}
main().catch((e) => { probe.error = String(e?.stack || e); log('page-error', { message: probe.error }) })
