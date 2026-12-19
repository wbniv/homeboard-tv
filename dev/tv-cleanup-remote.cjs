/* The remote and the screen of a test TV through the coordinator, for the TV cleanup e2e scripts (test only: the app itself
   never talks to the coordinator). Nothing here waits a guessed time: until() fetches frames until the expected text
   shows, and fails loudly at DEADLINE_MS. A remote session ends by itself after 120 s without a command. */
const {execFileSync,spawn}=require('child_process'),fs=require('fs'),os=require('os'),path=require('path');
const ROOT=path.resolve(__dirname,'..');
const DEVICE=process.env.E2E_DEVICE||'chromecast-test-01',DEADLINE_MS=Number(process.env.DEADLINE_MS||60000);
const cleanEnv=()=>Object.fromEntries(Object.entries(process.env).filter(([k])=>!/^(TASK_|WF_CC_|DEVICE$|FEATURE$|CLI_|E2E_DEVICE$|JOB$)/.test(k)));
const task=(...args)=>{try{return execFileSync('task',args,{cwd:ROOT,encoding:'utf8',stdio:['ignore','pipe','pipe'],env:cleanEnv()});}catch(e){return (e.stdout||'')+(e.stderr||'');}};
const fail=m=>{throw new Error(m);};
const ok=m=>console.log(new Date().toISOString().slice(0,19)+'Z ok   '+m);
let job=process.env.JOB,started=false,lastFrame='';
/** The job before may still be closing ("Device is busy"): asks again until the TV is free or the deadline passes. */
const start=()=>{if(job)return;const end=Date.now()+DEADLINE_MS;for(;;){const out=task('chromecast:remote-start','DEVICE='+DEVICE),m=out.match(/"id": "(J-[0-9a-f]+)"/);if(m){job=m[1];started=true;return;}if(!/Device is busy/.test(out)||Date.now()>end)fail('could not start a remote session: '+out.slice(-300));}};
const stop=()=>{if(started)task('chromecast:remote-stop','JOB='+job);};
/** Follows the TV's own Wireless debugging announcements, without its connection. saw(word) waits for that line. */
const announcements=()=>{const file=path.join(fs.mkdtempSync(path.join(os.tmpdir(),'tvc-')),'mdns.log'),out=fs.openSync(file,'w');const p=spawn('/usr/bin/python3',[path.join(__dirname,'tv-wireless-watch.py'),'180'],{stdio:['ignore',out,out]});
  return {saw:word=>{try{execFileSync('bash',['-c','tail -n +1 -f --pid="$1" "$2" | grep -q -m1 -x "$3"','_',String(p.pid),file,word],{timeout:200000});}catch(e){fail('the TV never announced "'+word+'": '+fs.readFileSync(file,'utf8').trim().replace(/\n/g,', '));}}};};
/** The connection went with Wireless debugging: waits until the coordinator has closed the lost session, and forgets it. */
const ended=()=>{const end=Date.now()+DEADLINE_MS*5;for(;;){const out=task('chromecast:status','JOB='+job);if(/^  "state": "(recovery-required|cancelled|failed|completed)"/m.test(out)&&/"cleanup_complete": true/.test(out))break;if(Date.now()>end)fail('the lost session never ended: '+out.slice(0,300));}job=undefined;started=false;};
/** Brings the TV back and starts another session. */
const reconnect=()=>{const end=Date.now()+DEADLINE_MS*5;for(;;){const out=task('chromecast:readd','DEVICE='+DEVICE);if(/"health": "ready"/.test(out))break;if(Date.now()>end)fail('the TV did not come back: '+out.slice(-300));}start();};
const launch=(activity,extras)=>{const out=task('chromecast:remote-launch','JOB='+job,'APP=homeboard-tv','ACTIVITY='+activity,...(extras?['EXTRAS='+JSON.stringify(extras)]:[]));if(/Not opened/.test(out))fail(activity+' did not open: '+out.slice(0,300));return out;};
const frame=()=>{const out=task('chromecast:remote-frame','JOB='+job),m=out.match(/"path": "([^"]+)"/);if(!m)fail('no frame from the session: '+out.slice(-200));lastFrame=m[1];return m[1];};
/** OCR of the whole frame, or of a box [x,y,w,h]; tesseract is on the host (dev/verify-device-evidence.py uses it too). */
const PY=`
import sys,subprocess,tempfile
from PIL import Image
im=Image.open(sys.argv[1]).convert('RGB'); mode=sys.argv[2]
if mode.startswith('bright,'):
    _,x,y=mode.split(','); print('yes' if sum(im.getpixel((int(x),int(y))))>600 else 'no'); sys.exit()
if mode.startswith('digits,'):
    # Digits of a large light number on dark: black on white, at two sizes, and only an answer both sizes give.
    x,y,w,h=map(int,mode.split(',')[1:]); seen=[]
    for scale in (1,2):
        b=im.crop((x,y,x+w,y+h)).convert('L').point(lambda v:0 if v>128 else 255).resize((w*scale,h*scale))
        f=tempfile.NamedTemporaryFile(suffix='.png',delete=False); b.save(f.name)
        seen.append(subprocess.run(['tesseract',f.name,'stdout','--psm','7','-c','tessedit_char_whitelist=0123456789'],capture_output=True,text=True).stdout.strip())
    print(seen[0] if seen[0]==seen[1] else ''); sys.exit()
if mode=='panel':
    # Homeboard's own panel: its text is light, the dashboard dimmed behind it is not and only confuses tesseract.
    f=tempfile.NamedTemporaryFile(suffix='.png',delete=False); im.convert('L').point(lambda v:0 if v>125 else 255).save(f.name)
    print(subprocess.run(['tesseract',f.name,'stdout','--psm','6'],capture_output=True,text=True).stdout); sys.exit()
if mode=='focus-box':
    # Homeboard's own screens: the focused control has a 3 dp edge (6 px), every other one 1 dp. Find the two horizontal
    # edges, 5 to 8 rows of one colour over at least 100 px, with another colour above and below.
    import numpy as np
    a=np.asarray(im).astype(int); d=lambda p,q:np.abs(p-q).sum(axis=2)
    edges=[]
    for y in range(4,1080-12):
        same=(d(a[y:y+1],a[y+1:y+2])<9)&(d(a[y:y+1],a[y+2:y+3])<9)&(d(a[y:y+1],a[y+4:y+5])<9)&(d(a[y:y+1],a[y-2:y-1])>24)&(d(a[y:y+1],a[y+8:y+9])>24)
        row=same[0]; x=0
        while x<1920:
            if row[x]:
                e=x
                while e<1920 and row[e]: e+=1
                if e-x>=100: edges.append((x,e,y))
                x=e
            else: x+=1
    best=None
    for (x,e,y) in edges:
        for (x2,e2,y2) in edges:
            if 50<y2-y<260 and abs(x-x2)<8 and abs(e-e2)<8 and (best is None or y2-y<best[3]-best[1]): best=(x,y,e,y2)
    if not best: print(''); sys.exit()
    box=im.crop((max(0,best[0]-20),best[1]+8,best[2]+20,best[3]-2))
elif mode.startswith('focus'):
    # Google TV Settings draws the focused row as a light card: the rows of column x=230 that are bright.
    # 'focus' looks only above Homeboard's hint (its text crosses x=230 near y=1000); 'focus-full' when no hint is up; and only a card-sized run of bright rows.
    run=[];best=None
    for y in range(0,930 if mode=='focus' else 1080):
        if sum(im.getpixel((230,y)))>600: run.append(y)
        else:
            if len(run)>=60: best=(run[0],run[-1])
            run=[]
    if len(run)>=60: best=(run[0],run[-1])
    if not best: print(''); sys.exit()
    box=im.crop((200,best[0],1000,best[1]))
else:
    x,y,w,h=map(int,mode.split(',')); box=im.crop((x,y,x+w,y+h))
f=tempfile.NamedTemporaryFile(suffix='.png',delete=False); box.save(f.name)
print(subprocess.run(['tesseract',f.name,'stdout','--psm','6'],capture_output=True,text=True).stdout)
`;
/* One tesseract thread: on a loaded host its OpenMP threads spin, and one frame took 86 s instead of 2 s, past the remote
   session's 120 s idle limit (2026-12-19). */
const look=(file,mode)=>{try{return execFileSync('python3',['-c',PY,file,mode],{encoding:'utf8',env:{...process.env,OMP_THREAD_LIMIT:'1'},stdio:['ignore','pipe','ignore']});}catch(e){return '';}};
const ocr=file=>look(file,'0,0,1920,1080');
/** The light text of Homeboard's own screens, without the dimmed dashboard behind them. */
const panel=file=>look(file,'panel');
/** The page title, top left, where Google TV Settings writes it. */
const title=file=>look(file,'200,100,1000,130');
const keys=list=>{const out=task('chromecast:remote-sequence','JOB='+job,'KEYS='+list.join(','));if(!/"state": "applied"/.test(out))fail('keys not applied: '+out.slice(-300));};
const until=(what,pred)=>{const end=Date.now()+DEADLINE_MS;for(;;){const f=frame(),r=pred(f);if(r)return r;if(Date.now()>end)fail('timed out waiting for: '+what+' (last frame '+lastFrame+')');}};
/** Down until the focused row reads label, at most n presses. */
const focusOn=(label,n,mode='focus')=>{for(let i=0;i<=n;i++){const t=look(frame(),mode);if(new RegExp(label,'i').test(t))return;if(i<n)keys(['DPAD_DOWN']);}fail('could not focus '+label+' (last frame '+lastFrame+')');};
/** The keypad's keys are 1…9, 0, ⌫ in a row, focus starting on 1: Left/Right to each digit, then OK. */
const keypadPresses=code=>{const presses=[];let at=0;for(const d of code){const to=d==='0'?9:Number(d)-1;if(to>at)presses.push('DPAD_RIGHT*'+(to-at));if(to<at)presses.push('DPAD_LEFT*'+(at-to));presses.push('DPAD_CENTER');at=to;}return presses.map(p=>p.endsWith('*1')?p.slice(0,-2):p);};
module.exports={DEVICE,announcements,ended,reconnect,job:()=>job,task,fail,ok,start,stop,launch,frame,look,ocr,panel,title,keys,until,focusOn,keypadPresses,last:()=>lastFrame};
