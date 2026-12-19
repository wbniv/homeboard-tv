/* TV cleanup on a real TV, end to end through the coordinator (docs/plans/2026-12-19-tv-cleanup-on-the-tv.md, verification
   steps 7 and 8; test only: the app itself never talks to the coordinator). Needs a debug build, the rehearsal app
   (org.example.rehearsal) installed, and the rehearsal profile matching the TV's build. Phases, in this order:
     setup     Home settings → TV cleanup → Set up, the helper, Wireless debugging, the keypad → the read-only report
     offon     switch the rehearsal app off and back on; Android's own page for it says so each time
     cutafter  the connection closes after the change: Check what happened → "is off", then back on
     cutbefore the connection closes before the change: Check what happened → "is on"
     settings  off in Homeboard, Enable in Settings → Apps: Homeboard no longer offers to turn it back on
     wireless  Wireless debugging off in Settings: Homeboard switches it on and reconnects with no new code
   Run:  node dev/tv-cleanup-e2e.cjs [phase…]   (all without arguments)   E2E_DEVICE, JOB, DEADLINE_MS as in tv-cleanup-remote.cjs
   Every check reads the screen; nothing waits a guessed time. */
const r=require('./tv-cleanup-remote.cjs');
const {DEVICE,task,fail,ok,launch,frame,look,ocr,title,keys,until,focusOn,keypadPresses}=r;
/* The profile's name for the app; Android shows its own label, "AAA Homeboard Test". */
const APP='Rehearsal app',PKG='org.example.rehearsal',HARNESS='com.gathin.tvhome.CleanupRehearsalActivity';
const shows=(what,re)=>until(what,f=>{const t=ocr(f);return re.test(t)&&t;});

/** Homeboard's focused control reads label: found by its thick edge, never by OCR of the whole screen. */
const focused=f=>look(f,'focus-box');
const focusBox=(label,move,n=10)=>{for(let i=0;i<=n;i++){if(label.test(focused(frame())))return;if(i<n)keys([move]);}fail('could not focus '+label+' (last frame '+r.last()+')');};
/** Focus a button, then OK. Buttons are in one row (Right); lists are above them (Down reaches the row). */
const press=(label,move='DPAD_RIGHT')=>{focusBox(label,move);keys(['DPAD_CENTER']);};

const RING={centre:'840,465,240,50',UP:'700,130,520,60',RIGHT:'1200,510,190,60',DOWN:'700,885,520,60',LEFT:'530,510,190,60'};
/** Homeboard's Home → Menu → Home settings → TV cleanup, as a person does it. */
const openCleanup=()=>{
  launch('com.gathin.tvhome.MainActivity');
  /* Setup left in Android's screens: coming back shows the same visit by itself. */
  if(/You do this once/i.test(ocr(frame())))return;
  /* Home settings is a ring: its name and page in the middle, OK turns the page, a direction opens that slice. */
  until('Home settings',f=>{if(/Home settings/i.test(look(f,RING.centre)))return true;keys(['MENU']);return false;});
  const way=until('TV cleanup on the ring',f=>{const at=['UP','RIGHT','DOWN','LEFT'].find(d=>/cleanup/i.test(look(f,RING[d])));if(at)return at;keys(['DPAD_CENTER']);return null;});
  keys(['DPAD_'+way]);
};
const REPORT=/reviewed list for this model and build: 1 app/i;
const report=()=>{const t=until('the read-only report',f=>{const t=ocr(f);if(/no reviewed list/i.test(t))fail('the rehearsal profile does not match this build: '+t);if(/Homeboard stopped/i.test(t))fail('the check stopped (logcat TvCleanup): '+t);return REPORT.test(t)&&t;});return t;};
const choosePage=()=>{press(/Choose apps/i);shows('the list',/Choose apps to switch off/i);focusBox(new RegExp(APP,'i'),'DPAD_DOWN');keys(['DPAD_CENTER']);shows('Review 1 app',/Review 1 app/i);keys(['DPAD_DOWN']);press(/Review 1 app/i);shows('the confirmation',/Switch off 1 app\?/i);};
const switchOff=()=>{choosePage();press(/Switch off 1 app/i);};
const turnOn=()=>{press(/Turn apps back on/i);shows('the list of apps to turn back on',/Turn all back on/i);press(new RegExp(APP,'i'),'DPAD_DOWN');};
const offered=()=>shows('Turn apps back on offered',/Turn apps back on/i);
const notOffered=()=>until('nothing left to turn back on',f=>{const t=ocr(f);return REPORT.test(t)&&!/Turn apps back on/i.test(t);});
/** Android's own page for the app: its button says Enable while the app is off and Disable or Uninstall otherwise. */
const androidSays=off=>{
  task('chromecast:remote-launch','JOB='+r.job(),'APP=homeboard-tv','ACTION=android.settings.APPLICATION_DETAILS_SETTINGS','DATA=package:'+PKG);
  until('Android\'s page for the rehearsal app, '+(off?'off':'on'),f=>{const t=ocr(f);return /Homeboard Test/i.test(t)&&(/\bEnable\b/.test(t)===off);});
};

const phases={
  setup(){
    openCleanup();
    shows('TV cleanup, not set up yet',/You do this once/i);
    press(/Set up/i);
    const at=until('Accessibility or Developer options',f=>/Accessibility/i.test(title(f))?'helper':/Developer options/i.test(title(f))&&'developer');
    if(at==='helper'){
      focusOn('Home button',30,'focus-full');keys(['DPAD_CENTER']);
      until('the helper\'s page',f=>/Home button/i.test(title(f)));
      focusOn('Enable',3,'focus-full');keys(['DPAD_CENTER']);
      /* "Use Home button · Homeboard TV?", OK focused: the bright card at the top right. */
      until('Android asks whether to use the helper',f=>/Use Home button/i.test(look(f,'430,360,600,260'))&&/yes/.test(look(f,'bright,1700,420')));
      keys(['DPAD_CENTER']);
      until('Developer options, opened by Homeboard once its helper runs',f=>/Developer options/i.test(title(f)));
      ok('the helper was turned on by hand and Homeboard opened the next screen by itself');
    }
    shows('Homeboard\'s hint',/Homeboard/i);
    focusOn('Wireless debugging',30);keys(['DPAD_CENTER']);
    until('the Wireless debugging page',f=>/Wireless debugging/i.test(title(f)));
    focusOn('Pair device',4);keys(['DPAD_CENTER']);
    const code=until('a pairing code and Homeboard\'s keypad',f=>{const t=ocr(f);if(!/Type the code/i.test(t))return null;const m=look(f,'digits,1225,490,400,75').match(/^(\d{6})\s*$/);return m&&m[1];});
    keys(keypadPresses(code));
    report();
    ok('paired with one code; Homeboard came back by itself with the read-only report');
  },
  offon(){
    openCleanup();report();notOffered();
    switchOff();offered();ok('Homeboard switched the app off and checked it');
    androidSays(true);ok('Android\'s own page offers Enable');
    openCleanup();report();turnOn();notOffered();
    androidSays(false);ok('and is as it was after Homeboard turned it back on');
  },
  cutafter(){cut('after',/is off\. You can turn it back on/i);turnOn();notOffered();ok('turned back on after the cut');},
  cutbefore(){cut('before',/is on, as it was before/i);notOffered();},
  settings(){
    openCleanup();report();switchOff();offered();
    androidSays(true);
    focusOn('Enable',8,'focus-full');keys(['DPAD_CENTER']);
    until('Android\'s page after Enable',f=>!/\bEnable\b/.test(ocr(f)));
    openCleanup();report();notOffered();
    ok('turned on in Settings → Apps; Homeboard no longer offers it');
  },
  wireless(){
    launch(HARNESS,{watch:'true'});shows('the rehearsal watching',/watching Wireless debugging/i);
    task('chromecast:remote-launch','JOB='+r.job(),'APP=homeboard-tv','ACTION=android.settings.APPLICATION_DEVELOPMENT_SETTINGS');
    until('Developer options',f=>/Developer options/i.test(title(f)));
    focusOn('Wireless debugging',30,'focus-full');keys(['DPAD_CENTER']);
    until('the Wireless debugging page',f=>/Wireless debugging/i.test(title(f)));
    focusOn('Enabled',3,'focus-full');
    try{keys(['DPAD_CENTER']);}catch(e){/* the reply goes with the connection */}
    r.drop();
    ok('Wireless debugging switched off in Settings; this test\'s own remote ended with it');
    r.reconnect();
    const t=report();
    if(!/off again when you leave/i.test(t))fail('Homeboard did not say it will switch it off again: '+t);
    ok('Homeboard switched it back on and reconnected with no new code');
    /* Leaving switches it off again, as found; the rehearsal then puts it back on for the test TV. */
    try{keys(['BACK']);}catch(e){/* as above */}
    r.drop();r.reconnect();
    launch(HARNESS);
    const log=shows('the rehearsal\'s record',/put it back on[\s\S]*now: on/i);
    if((log.match(/went off/gi)||[]).length!==2)fail('unexpected record: '+log);
    ok('leaving put it back off, as found; the test TV has it on again');
  },
};
/** Arms the rehearsal's one real cut, switches off, and checks what Homeboard says happened. */
function cut(when,says){
  launch(HARNESS,{cut:when});shows('the cut armed',new RegExp('armed: cut '+when,'i'));
  openCleanup();report();switchOff();
  shows('The connection was lost',/connection was lost/i);
  press(/Check what happened/i);
  shows('what happened',says);
  ok('cut '+when+' the change: Check what happened gives the right answer');
}

let result='FAIL';
try{
  const run=process.argv.slice(2).length?process.argv.slice(2):Object.keys(phases);
  for(const p of run)if(!phases[p])fail('no such phase: '+p);
  r.start();
  for(const p of run){console.log('— '+p);phases[p]();}
  result='PASS';
}catch(e){console.error('FAIL: '+e.message);process.exitCode=1;}
finally{r.stop();console.log('RESULT: '+result);}
