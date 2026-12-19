/* End to end check of typing with only the remote (docs/plans/2026-12-19-tv-text-entry.md), on a real TV through the coordinator.
   TextEntryProbeActivity (debug builds) draws the dashboard through the embedded 4K path on a 1080p TV, with its own layout.
   Podcasts there is the real list, so this only types a search and never subscribes.
   1. An ordinary EditText there gets no keyboard from OK (the reported bug).
   2. A TextEntry field opens the typing window and Android's keyboard; a letter typed there comes back after Done.
   3. Back closes only the keyboard; Back again cancels and keeps the old text.
   Nothing waits a guessed time: each step fetches frames until the text it expects is on the screen, and fails at a deadline.
   Run:  node dev/tv-text-entry-e2e.cjs   (E2E_DEVICE=..., JOB=J-... reuses an open remote session) */
const {execFileSync}=require('child_process'),fs=require('fs'),path=require('path');
const ROOT=path.resolve(__dirname,'..'),DEVICE=process.env.E2E_DEVICE||'chromecast-test-01',DEADLINE_MS=Number(process.env.DEADLINE_MS||40000);
const OUT=path.join(ROOT,'artifacts/tv-text-entry');
const cleanEnv=()=>Object.fromEntries(Object.entries(process.env).filter(([k])=>!/^(TASK_|WF_CC_|DEVICE$|FEATURE$|CLI_|E2E_DEVICE$)/.test(k)));
const task=(...args)=>{try{return execFileSync('task',args,{cwd:ROOT,encoding:'utf8',stdio:['ignore','pipe','pipe'],env:cleanEnv()});}catch(e){return (e.stdout||'')+(e.stderr||'');}};
const fail=m=>{throw new Error(m);},ok=m=>console.log('ok   '+m);
let job=process.env.JOB,started=false,shots=0;
// One area of the frame, light text made dark: read whole, the typing window, the keyboard and the screen behind get mixed up.
const area=(file,crop,mode)=>execFileSync('tesseract',['-','stdout','--psm',mode],{input:execFileSync('ffmpeg',['-v','error','-i',file,'-vf',`crop=${crop},negate`,'-f','image2pipe','-c:v','png','-'],{maxBuffer:1<<26}),encoding:'utf8',stdio:['pipe','pipe','ignore']}).replace(/\s+/g,' ');
const frame=()=>{const out=task('chromecast:remote-frame','JOB='+job),m=out.match(/"path": "([^"]+)"/);if(!m)fail('no frame from the session: '+out.slice(-200));
  const top=area(m[1],'iw*11/16:ih*3/10:iw*5/32:ih*3/100','11'),bottom=area(m[1],'iw*7/16:ih*35/100:iw*9/32:ih*65/100','6'),page=area(m[1],'iw:ih*57/100:0:0','6');
  const window=/fter: TextEntry/.test(top)&&!/Before/.test(top),typed=(window?top:page).match(/fter: TextEntry\s+\S?fter(q*)/);   // the cursor may hide the a
  return {file:m[1],text:page,window,keyboard:/z ?x ?c ?v/i.test(bottom),typed:typed?'after'+typed[1]:null};};
const keys=list=>{const out=task('chromecast:remote-sequence','JOB='+job,'KEYS='+list);if(!/"state": "applied"/.test(out))fail('keys not applied: '+out.slice(-200));};
const until=(what,pred)=>{const end=Date.now()+DEADLINE_MS;for(;;){const f=frame();if(pred(f)){fs.mkdirSync(OUT,{recursive:true});fs.copyFileSync(f.file,path.join(OUT,`${++shots}-${what.replace(/[^a-z0-9]+/gi,'-')}.png`));return f;}if(Date.now()>end)fail(`timed out waiting for: ${what}; the screen says: ${f.text.slice(0,400)}`);}};
try{
  if(!job){const out=task('chromecast:remote-start','DEVICE='+DEVICE),m=out.match(/"id": "(J-[0-9a-f]+)"/);if(!m)fail('could not start a remote session: '+out.slice(-200));job=m[1];started=true;}
  const launch=task('chromecast:remote-launch','JOB='+job,'APP=homeboard-tv','ACTIVITY=com.gathin.tvhome.TextEntryProbeActivity');if(!/✓/.test(launch))fail('probe not opened: '+launch.slice(-300));
  until('probe',f=>/3840, ?2160/.test(f.text)&&/Before: EditText/.test(f.text)&&!f.window);ok('the dashboard is drawn through the embedded 3840×2160 surface');
  keys('DPAD_CENTER');const before=until('plain field after OK',f=>/key 23/.test(f.text));
  if(before.keyboard||!/focus false/.test(before.text))fail('the plain field behaved differently: '+before.text.slice(0,300));ok('an ordinary EditText there gets no keyboard: its window has no focus');
  keys('DPAD_DOWN');keys('DPAD_CENTER');until('typing window',f=>f.keyboard&&f.window&&f.typed==='after');ok('OK on a TextEntry field opens the typing window and Android\'s keyboard');
  keys('DPAD_CENTER');until('letter typed',f=>f.window&&f.typed==='afterq');
  keys('BACK');until('keyboard closed by Back',f=>!f.keyboard&&f.window);ok('Back closes only the keyboard');
  keys('DPAD_CENTER');until('text returned',f=>!f.window&&f.typed==='afterq');ok('OK on Done puts the text in the field');
  keys('DPAD_UP');keys('DPAD_CENTER');until('typing window again',f=>f.keyboard&&f.window);keys('DPAD_CENTER');until('second letter',f=>f.window&&f.typed==='afterqq');
  keys('BACK');until('keyboard closed again',f=>!f.keyboard&&f.window);keys('BACK');until('cancelled',f=>!f.window&&f.typed==='afterq');ok('Back again cancels and keeps the old text');
}catch(e){console.error('FAIL: '+e.message);process.exitCode=1;}
finally{if(started&&job){task('chromecast:remote-tap','JOB='+job,'KEY=HOME');task('chromecast:remote-stop','JOB='+job);}console.log('job '+job+', frames in '+OUT);}
