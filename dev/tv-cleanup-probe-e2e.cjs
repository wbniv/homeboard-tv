/* Step 3 of docs/plans/2026-12-19-tv-cleanup-on-the-tv.md, the gate, on a real TV through the coordinator (test only: the
   app itself never talks to the coordinator). The remote does what a person would:
   1. Opens Homeboard's debug ADB self-probe, which opens Developer options with a hint over it.
   2. Walks to Wireless debugging → Pair device with pairing code (OCR of the focused row, never OK on "Disabled").
   3. Reads the 6-digit code off the screen (OCR) and types it with Left, Right and OK on Homeboard's keypad.
   4. Waits for the probe's verdict on screen: RESULT: PASS · uid=2000(shell).
   5. Forgets "Homeboard" under Paired devices (Android lists only the first word of the key's name).
   Nothing waits a guessed time: each step fetches frames until the expected text shows, and fails loudly at a deadline.
   Run:  node dev/tv-cleanup-probe-e2e.cjs
         E2E_DEVICE=...  JOB=J-... reuses an open remote session  KEEP_PAIRING=1 skips 5
         FORGET_ONLY=1 does only 5, for a pairing an earlier run left
         NO_LAUNCH=1 starts from the probe already showing Developer options
   The coordinator's keys are `input keyevent` injections, which skip accessibility key filtering: they reach the keypad
   because its window takes focus, as a physical remote's do. */
const {fail,ok,start,stop,launch,look,ocr,title,keys,until,focusOn,keypadPresses}=require('./tv-cleanup-remote.cjs');
const PROBE='com.gathin.tvhome.AdbSelfProbeActivity';
let result='FAIL';
try{
  start();
  if(!process.env.FORGET_ONLY){
  if(!process.env.NO_LAUNCH)launch(PROBE);
  until('Developer options with Homeboard\'s hint',f=>{const t=ocr(f);if(/RESULT: FAIL/.test(t))fail('the probe stopped: '+t.trim());return /Developer options/i.test(title(f))&&/Homeboard/i.test(t);});
  ok('Developer options opened with Homeboard\'s hint over it');
  focusOn('Wireless debugging',30);
  keys(['DPAD_CENTER']);
  until('the Wireless debugging page',f=>/Wireless debugging/i.test(title(f)));
  focusOn('Pair device',4);
  keys(['DPAD_CENTER']);
  const code=until('a pairing code and Homeboard\'s keypad',f=>{const t=ocr(f);if(!/Type the code/i.test(t))return null;const m=look(f,'digits,1225,490,400,75').match(/^(\d{6})\s*$/);return m&&m[1];});
  ok('the pairing screen shows a code and Homeboard\'s keypad over it');
  keys(keypadPresses(code));
  const verdict=until('the probe\'s verdict',f=>{const t=ocr(f);if(/didn.t work/i.test(t))fail('the keypad reports the code was refused: '+code);const m=t.match(/RESULT: (PASS|FAIL)[^\n]*/);return m&&m[0];});
  console.log(verdict);
  if(!/RESULT: PASS/.test(verdict)||!/uid=2000\(shell\)/.test(verdict))fail('the probe did not get a shell: '+verdict);
  ok('Homeboard paired with its own TV and ran id as uid=2000(shell)');
  }
  if(!process.env.KEEP_PAIRING){
    /* A launch reuses a probe that is still open, and then its extra is never read: Back closes it first. */
    const open=()=>launch(PROBE,{open_settings_only:true});
    if(!process.env.FORGET_ONLY)keys(['BACK']);
    open();
    until('Developer options',f=>{if(/Developer options/i.test(title(f)))return true;if(/self-probe/i.test(ocr(f))){keys(['BACK']);open();}return false;});
    focusOn('Wireless debugging',30);
    keys(['DPAD_CENTER']);
    until('the Wireless debugging page',f=>/Wireless debugging/i.test(title(f)));
    focusOn('Homeboard',12,'focus-full');
    keys(['DPAD_CENTER']);
    /* The coordinator's own pairing is in the same list: OK is pressed only on the confirmation that names Homeboard
       ("Homeboard / Forget / Device fingerprint", OK focused). */
    until('Homeboard\'s Forget confirmation',f=>{const t=look(f,'420,290,750,280');return /Homeboard/i.test(t)&&/Device fingerprint/i.test(t)&&/yes/.test(look(f,'bright,1700,420'))&&/no/.test(look(f,'bright,1700,530'));});
    keys(['DPAD_CENTER']);
    until('Homeboard gone from Paired devices',f=>{if(!/Wireless debugging/i.test(title(f)))return false;const t=look(f,'200,680,900,400');return /Paired devices/i.test(t)&&!/Homeboard/i.test(t);});
    ok('the pairing "Homeboard" is forgotten on the TV');
  }
  result='PASS';
}catch(e){console.error('FAIL: '+e.message);process.exitCode=1;}
finally{stop();console.log('RESULT: '+result);}
