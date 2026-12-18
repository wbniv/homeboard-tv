// Drives one headless Chrome through the probe page and writes what it measures (throwaway).
// Environment: NAME, ROLE (host|friend), ROUTE (A|B|C), ROOM, FRIENDS, SHARE (0|1), PLAY (0|1), VIDEO (host's file), CAP_S (give up
// after this many seconds), SERVICE (origin, e.g. http://watch.test:8787), RESULTS (directory).
// Writes $RESULTS/$NAME-events.jsonl (page events), $NAME-samples.jsonl (one a second), $NAME-summary.json, and
// screenshots in $RESULTS/shots/. Exits 0 when the page finishes, 2 when CAP_S passes first, 1 on an error.
import puppeteer from 'puppeteer-core'
import fs from 'node:fs'
import path from 'node:path'

if (['-h', '--help'].includes(process.argv[2])) {
  console.log(fs.readFileSync(new URL(import.meta.url)).toString().split('\n').slice(0, 5).join('\n'))
  process.exit(0)
}
const env = (k, d) => process.env[k] ?? d
const NAME = env('NAME'), ROLE = env('ROLE'), ROUTE = env('ROUTE'), ROOM = env('ROOM', 'probe')
const SERVICE = env('SERVICE', 'http://watch.test:8787'), RESULTS = env('RESULTS', '/results')
const CAP_S = Number(env('CAP_S', 1800))
const stamp = () => new Date().toISOString()
fs.mkdirSync(path.join(RESULTS, 'shots'), { recursive: true })
const events = fs.createWriteStream(path.join(RESULTS, `${NAME}-events.jsonl`))
const samples = fs.createWriteStream(path.join(RESULTS, `${NAME}-samples.jsonl`))
const say = (...a) => console.log(stamp(), NAME, ...a)

const browser = await puppeteer.launch({
  executablePath: env('CHROME_PATH', '/usr/local/bin/chrome'),
  headless: true,
  args: [
    '--no-sandbox', '--disable-dev-shm-usage', '--autoplay-policy=no-user-gesture-required', '--mute-audio',
    `--unsafely-treat-insecure-origin-as-secure=${SERVICE}`,
    '--disable-background-networking', '--disable-component-update', '--disable-domain-reliability',
    '--disable-sync', '--no-pings', '--metrics-recording-only', '--disable-features=OptimizationHints,MediaRouter,Translate',
  ],
})
const page = await browser.newPage()
await page.setViewport({ width: 700, height: 900 })
page.on('console', (m) => { if (m.type() === 'error' || m.type() === 'warn') say('console', m.type(), m.text().slice(0, 300)) })

let firstFrameShot = null
await page.exposeFunction('probeEvent', (e) => {
  events.write(JSON.stringify(e) + '\n')
  if (!['wire'].includes(e.kind)) say('event', e.kind, JSON.stringify(e).slice(0, 240))
  if (e.kind === 'first-frame') firstFrameShot = shot('first-frame')
})

async function shot(label) {
  const file = path.join(RESULTS, 'shots', `${NAME}-${label}.png`)
  try {
    const el = await page.$('video')
    await el.screenshot({ path: file })
  } catch (e) { say('screenshot failed', String(e)) }
  return file
}

const query = new URLSearchParams({ route: ROUTE, role: ROLE, room: ROOM, name: NAME, friends: env('FRIENDS', '3'), share: env('SHARE', '1'), play: env('PLAY', '1'), windowSeconds: env('WINDOW_S', '90') })
await page.goto(`${SERVICE}/?${query}`)
if (ROLE === 'host') {
  const input = await page.$('#file')
  await input.uploadFile(env('VIDEO'))
}

const started = Date.now()
let lastShotMinute = -1
let outcome = 2
while (Date.now() - started < CAP_S * 1000) {
  await new Promise((r) => setTimeout(r, 1000)) // the sampling interval, not a readiness wait
  const p = await page.evaluate(() => ({ sample: window.probe.sample, finished: window.probe.finished, error: window.probe.error, torrent: window.probe.torrent, relay: window.probe.relay, peers: window.probe.peers.map((x) => ({ local: x.local, remote: x.remote, relayed: x.relayed, state: x.state })) }))
  samples.write(JSON.stringify({ t: Date.now(), ...p }) + '\n')
  const minute = p.sample ? Math.floor(p.sample.pos / 120) : -1
  if (minute > lastShotMinute && p.sample?.pos > 1) { lastShotMinute = minute; await shot(`pos-${String(Math.floor(p.sample.pos)).padStart(3, '0')}s`) }
  if (p.finished) { outcome = 0; break }
}
await firstFrameShot
await page.screenshot({ path: path.join(RESULTS, 'shots', `${NAME}-end-page.png`) }) // what the viewer sees at the end
const summary = await page.evaluate(() => window.probe)
summary.outcome = outcome === 0 ? 'finished' : 'cap reached'
summary.capS = CAP_S
fs.writeFileSync(path.join(RESULTS, `${NAME}-summary.json`), JSON.stringify(summary, null, 1))
say('done', summary.outcome)
await browser.close()
events.end()
samples.end()
process.exit(outcome)
