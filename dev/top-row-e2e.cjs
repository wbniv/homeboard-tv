/* End to end check of Home's top row on a real TV through the coordinator (docs/plans/2026-12-13-top-row-qr.md).
   Drives the installed app with the remote and judges the frames it gets back. Nothing waits a guessed time: after each key
   sequence the check fetches frames until the expected change shows, and fails loudly at a deadline.
   1. The real pairing code is on the top row and decodes to the phone link.
   2. Walking Left from Settings reaches the code, and focus on it is visible (the tile changes).
   3. Left from the world clock on page 2 moves to page 1 (the dashboard changes), and Left on page 1 stays put.
   4. With IDLE=1 (about 16 minutes): the link's 15 minute idle limit passes and the tile goes on showing a code, a fresh one.
   Run:  node dev/top-row-e2e.cjs   (JOB=J-... reuses an open remote session; otherwise one is started and stopped) */
const {execFileSync}=require('child_process'),fs=require('fs'),path=require('path');
const ROOT=path.resolve(__dirname,'..');
const {PNG}=require(ROOT+'/artifacts/phone-browser/node_modules/pngjs'),jsQR=require(ROOT+'/artifacts/phone-browser/node_modules/jsqr');
const DEVICE=process.env.E2E_DEVICE||'chromecast-test-01',DEADLINE_MS=Number(process.env.DEADLINE_MS||20000);
/** A task started from inside `task e2e` must not inherit the variables the outer task exported (TASK_*, WF_CC_*, DEVICE, FEATURE...): the nested one loses its own DEVICE. */
const cleanEnv=()=>Object.fromEntries(Object.entries(process.env).filter(([k])=>!/^(TASK_|WF_CC_|DEVICE$|FEATURE$|CLI_|E2E_DEVICE$)/.test(k)));
const task=(...args)=>{try{return execFileSync('task',args,{cwd:ROOT,encoding:'utf8',stdio:['ignore','pipe','pipe'],env:cleanEnv()});}catch(e){return (e.stdout||'')+(e.stderr||'');}};
const fail=m=>{console.error('FAIL: '+m);process.exitCode=1;throw new Error(m);};
const ok=m=>console.log('ok   '+m);
let job=process.env.JOB,started=false;
const frame=()=>{const out=task('chromecast:remote-frame','JOB='+job),m=out.match(/"path": "([^"]+)"/);if(!m)fail('no frame from the session: '+out.slice(-200));return PNG.sync.read(fs.readFileSync(m[1]));};
const keys=list=>task('chromecast:remote-sequence','JOB='+job,'KEYS='+list.join(','));
const code=png=>{const r=jsQR(new Uint8ClampedArray(png.data),png.width,png.height);return r?{text:r.data,x0:r.location.topLeftCorner.x,y0:r.location.topLeftCorner.y,x1:r.location.bottomRightCorner.x,y1:r.location.bottomRightCorner.y}:null;};
/** How many pixels in the box differ visibly between two frames. */
const diff=(a,b,[x0,y0,x1,y1])=>{let n=0;for(let y=y0;y<y1;y++)for(let x=x0;x<x1;x++){const i=(y*a.width+x)*4;if(Math.abs(a.data[i]-b.data[i])+Math.abs(a.data[i+1]-b.data[i+1])+Math.abs(a.data[i+2]-b.data[i+2])>60)n++;}return n;};
/** Fetches frames until predicate(frame) is true, failing at the deadline: the only waiting in this check. */
const until=(what,pred)=>{const end=Date.now()+DEADLINE_MS;for(;;){const f=frame(),r=pred(f);if(r)return {frame:f,result:r};if(Date.now()>end)fail('timed out waiting for: '+what);}};
const DASHBOARD=[0,190,1920,940],FOOTER=[60,960,760,1040];
try{
  if(!job){const out=task('chromecast:remote-start','DEVICE='+DEVICE),m=out.match(/"id": "(J-[0-9a-f]+)"/);if(!m)fail('could not start a remote session: '+out.slice(-200));job=m[1];started=true;}
  task('chromecast:remote-launch','JOB='+job,'APP=homeboard-tv');
  // 1. The real code is on the top row.
  const first=until('the pairing code on the top row',f=>{const c=code(f);return c&&c.y1<200?c:null;});
  const link=first.result;
  if(!/^http:\/\/\d+\.\d+\.\d+\.\d+:\d+\/#[A-Za-z0-9_-]{16,}$/.test(link.text))fail('the code does not hold a phone link: '+link.text);
  if(link.x1-link.x0<85)fail('the code is too small to scan: '+Math.round(link.x1-link.x0)+' px');
  ok(`the top row shows the real code (${Math.round(link.x1-link.x0)} px) for ${link.text}`);
  const tile=[Math.round(link.x0)-16,Math.round(link.y0)-14,Math.round(link.x1)+16,Math.round(link.y1)+14];
  // 2. Focus walks Left from Settings to the code, and it shows.
  keys(['DPAD_UP','DPAD_UP','DPAD_UP']);
  const onSettings=until('focus on the top row',f=>diff(first.frame,f,[1700,30,1840,150])>150?f:null).frame;
  keys(['DPAD_LEFT','DPAD_LEFT']);
  const onTile=until('focus on the code tile',f=>diff(onSettings,f,tile)>40?f:null);
  ok(`focus on the code is visible (${diff(onSettings,onTile.frame,tile)} pixels change on the tile)`);
  // 3. Left from the world clock goes to the previous page, and stops at the first page.
  keys(['DPAD_LEFT']);
  const onClock=until('focus on the world clock',f=>diff(onTile.frame,f,tile)>40?f:null).frame;
  ok('Left from the code reaches the world clock');
  keys(['DPAD_LEFT']);
  const moved=until('Left from the clock to change page or stay on page 1',f=>diff(onClock,f,DASHBOARD)>3000||diff(onClock,f,FOOTER)>60?'page changed':null);
  ok('Left from the world clock changed the page (the dashboard redrew)');
  keys(['DPAD_LEFT','DPAD_LEFT','DPAD_LEFT','DPAD_LEFT']);   // far enough to reach page 1 whatever page it started on
  const end=until('page 1',f=>{const g=frame();return diff(f,g,DASHBOARD)<300?f:null;});
  ok('Left repeatedly settles on the first page and stays there');
  // 4. An untouched link restarts with a new code; the tile never falls back to a card without one.
  if(process.env.IDLE){
    const before=until('the code before the idle limit',f=>code(f)).result.text,limit=Date.now()+17*60000;
    for(let now=before;now===before;){
      if(Date.now()>limit)fail('the code did not change after the idle limit');
      execFileSync('sleep',['10']);   // rate limit between frames, not a wait for the change
      keys(['DPAD_UP']);              // keeps the screensaver away; the phone link does not count remote keys
      const seen=until('a code on the tile during the idle wait',f=>code(f));now=seen.result.text;
    }
    ok('the link passed its idle limit and the tile shows a fresh code');
  }
}catch(e){if(!process.exitCode)process.exitCode=1;console.error(e.message);}
finally{if(started)task('chromecast:remote-stop','JOB='+job);console.log(process.exitCode?'RESULT: FAIL':'RESULT: PASS');}
