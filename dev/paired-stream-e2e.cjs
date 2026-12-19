/* End to end check of pairing a phone with a TV once (docs/plans/2026-12-19-prefer-homeboard-pairing.md, verification step 9), on a real TV
   through the coordinator. This computer plays the part of the Homeboard app: it scans the code on the TV's top row, pairs with a P-256 key
   of its own (made here, never sent), and renews its session with the TV's signed challenge, as ScreenApprovals does.
   1. Scan: a fresh invitation from the code gives a session; /api/pair-phone with it pairs, and the TV hands over its public key.
   2. Disconnect phones · new code (pressed on the TV with the remote) drops every session: the old token is refused and the code changes.
   3. Renew silently: the TV's signature over its id and both nonces checks out with the pinned key; the phone's signature gets a session.
   4. That session starts a fixture video, which plays, and stops it.
   5. Remove on the TV (Devices, Remove 1, Remove): the session ends at once and the next renewal answers 401, signed by the TV.
   Nothing waits a guessed time: each step polls the TV or its frames until the change shows, and fails at a deadline.
   Run:  node dev/paired-stream-e2e.cjs   (E2E_DEVICE=chromecast-test-01 by default; JOB=J-... reuses an open remote session;
         E2E_STEPS=pair stops after step 1's Keystore key check) */
const {execFileSync,execFile}=require('child_process'),crypto=require('crypto'),fs=require('fs'),http=require('http'),os=require('os'),path=require('path');
const ROOT=path.resolve(__dirname,'..');
const {PNG}=require(ROOT+'/artifacts/phone-browser/node_modules/pngjs'),jsQR=require(ROOT+'/artifacts/phone-browser/node_modules/jsqr');
const DEVICE=process.env.E2E_DEVICE||'chromecast-test-01',DEADLINE_MS=Number(process.env.DEADLINE_MS||40000);
const PAIR_ONLY=process.env.E2E_STEPS==='pair';   // E2E_STEPS=pair: scan, pair, check the TV's key, forget; nothing else on the TV
const VIDEO=process.env.VIDEO||path.join(ROOT,'launcher/app/src/debug/res/raw/stream_fixture.mp4');
const OUT=path.join(ROOT,'artifacts/paired-stream',DEVICE);
const cleanEnv=()=>Object.fromEntries(Object.entries(process.env).filter(([k])=>!/^(TASK_|WF_CC_|DEVICE$|FEATURE$|CLI_|E2E_DEVICE$)/.test(k)));
const task=(...args)=>{try{return execFileSync('task',args,{cwd:ROOT,encoding:'utf8',stdio:['ignore','pipe','pipe'],env:cleanEnv()});}catch(e){return (e.stdout||'')+(e.stderr||'');}};
const taskAsync=(...a)=>new Promise(res=>execFile('task',a,{cwd:ROOT,encoding:'utf8',env:cleanEnv()},(e,out,err)=>res((out||'')+(err||''))));
const stamp=()=>new Date().toISOString().replace(/\.\d+Z$/,'Z');
const fail=m=>{console.error(stamp()+' FAIL: '+m);process.exitCode=1;throw new Error(m);},ok=m=>console.log(stamp()+' ok   '+m);
const cadence=ms=>new Promise(r=>setTimeout(r,ms));   // the interval of a poll, never a wait for success
const until=async(what,fn,every=400)=>{const end=Date.now()+DEADLINE_MS;for(;;){const r=await fn();if(r)return r;if(Date.now()>end)fail('timed out waiting for: '+what);await cadence(every);}};
let job=process.env.JOB,started=false,server,base;
const frame=async()=>{const out=await taskAsync('chromecast:remote-frame','JOB='+job),m=out.match(/"path": "([^"]+)"/);if(!m)fail('no frame: '+out.slice(-200));return {file:m[1],png:PNG.sync.read(fs.readFileSync(m[1]))};};
const qr=({png})=>{const r=jsQR(new Uint8ClampedArray(png.data),png.width,png.height);return r?{text:r.data,top:r.location.bottomRightCorner.y<200}:null;};
/** The code inside an open panel: the top row's own code is still there, dimmed, so only what is below it is read. */
const panelQr=({png})=>{const y0=Math.round(png.height*.2),r=jsQR(new Uint8ClampedArray(png.data.buffer,png.data.byteOffset+y0*png.width*4,(png.height-y0)*png.width*4),png.width,png.height-y0);return r?r.data:null;};
/** A panel is open: its scrim dims the white of the top row's code tile (sampled on its border). */
const panelOpen=({png})=>{const k=png.width/1920,i=(Math.round(92*k)*png.width+Math.round(1466*k))*4;return png.data[i]+png.data[i+1]+png.data[i+2]<450;};
/** How many pixels differ visibly between two frames, in the middle of the screen where the panels are. */
const diff=(a,b)=>{let n=0;const w=Math.min(a.width,b.width),h=Math.min(a.height,b.height);for(let y=Math.round(h*.18);y<h*.82;y+=2)for(let x=Math.round(w*.16);x<w*.84;x+=2){const i=(y*a.width+x)*4;if(Math.abs(a.data[i]-b.data[i])+Math.abs(a.data[i+1]-b.data[i+1])+Math.abs(a.data[i+2]-b.data[i+2])>60)n++;}return n;};
const keep=(shot,name)=>{fs.mkdirSync(OUT,{recursive:true});fs.copyFileSync(shot.file,path.join(OUT,name+'.png'));};
const keys=list=>task('chromecast:remote-sequence','JOB='+job,'KEYS='+list.join(','));
const tv=(p,body,token)=>new Promise((resolve,reject)=>{const data=JSON.stringify(body||{}),u=new URL(base);
  const req=http.request({host:u.hostname,port:u.port,path:p,method:'POST',headers:{'content-type':'application/json','content-length':Buffer.byteLength(data),origin:base,'x-homeboard-session':token||''}},res=>{let t='';res.on('data',d=>t+=d);res.on('end',()=>{let json={};try{json=JSON.parse(t);}catch(e){}resolve({status:res.statusCode,json});});});
  req.on('error',reject);req.end(data);});
const serve=()=>new Promise(resolve=>{const size=fs.statSync(VIDEO).size;
  server=http.createServer((req,res)=>{const m=/bytes=(\d*)-(\d*)/.exec(req.headers.range||'');let a=0,b=size-1;
    if(m){a=m[1]?+m[1]:size-+m[2];b=Math.min(m[1]&&m[2]?+m[2]:size-1,size-1);if(a>=size||b<a){res.writeHead(416,{'content-range':`bytes */${size}`});return res.end();}}
    res.writeHead(m?206:200,{'content-type':'video/mp4','accept-ranges':'bytes','content-length':b-a+1,...(m?{'content-range':`bytes ${a}-${b}/${size}`}:{})});
    if(req.method==='HEAD')return res.end();fs.createReadStream(VIDEO,{start:a,end:b}).on('error',()=>res.destroy()).pipe(res);});
  server.listen(0,'0.0.0.0',()=>resolve(server.address().port));});
const lan=()=>{for(const l of Object.values(os.networkInterfaces()))for(const a of l)if(a.family==='IPv4'&&!a.internal&&/^(192\.168|10\.)/.test(a.address))return a.address;fail('no LAN address');};

// What ScreenApprovals and PairedPhones sign (PairingCrypto): role-tagged context strings, ECDSA P-256 with SHA-256, DER signatures.
const context=(role,...fields)=>Buffer.from(['hb-pair-v1',role,...fields].join('|'),'utf8');
const nonce=()=>crypto.randomBytes(24).toString('base64url');
const phoneKey=crypto.generateKeyPairSync('ec',{namedCurve:'P-256'});   // stays in this process, like a Keystore key
const publicKey=phoneKey.publicKey.export({type:'spki',format:'der'}).toString('base64url');
const checks=(tvKey,data,signature)=>{try{return crypto.verify('sha256',data,{key:Buffer.from(tvKey,'base64url'),format:'der',type:'spki'},Buffer.from(signature||'','base64url'));}catch(e){return false;}};

/** One silent renewal; {token} or {status, json} when the TV refused. */
const renew=async(pairId,tvId,tvKey)=>{
  const phoneNonce=nonce(),first=await tv('/api/paired-session',{pairId,phoneNonce});
  if(first.status!==200)return {...first,phoneNonce};
  const {tvNonce,signature}=first.json;
  if(first.json.tvId!==tvId||!checks(tvKey,context('tv',tvId,phoneNonce,tvNonce),signature))fail('the TV signature does not check out with the pinned key');
  const second=await tv('/api/paired-session',{pairId,tvNonce,signature:crypto.sign('sha256',context('phone',tvId,pairId,tvNonce),phoneKey.privateKey).toString('base64url')});
  return second.status===200?{token:second.json.token,remaining:second.json.remaining}:{...second,tvNonce};
};
/** The code on the top row, scanned: a fresh invitation. */
const scan=async(other)=>until('a code on the top row'+(other?' other than '+other.slice(-6):''),async()=>{const f=await frame(),c=panelOpen(f)?null:qr(f);return c&&c.top&&c.text!==other?c.text:null;});
/** Pixels that differ visibly inside one box, in 1920 × 1080 coordinates. */
const changed=(a,b,[x0,y0,x1,y1])=>{let n=0;const k=a.png.width/1920;for(let y=Math.round(y0*k);y<y1*k;y++)for(let x=Math.round(x0*k);x<x1*k;x++){const i=(y*a.png.width+x)*4;if(Math.abs(a.png.data[i]-b.png.data[i])+Math.abs(a.png.data[i+1]-b.png.data[i+1])+Math.abs(a.png.data[i+2]-b.png.data[i+2])>60)n++;}return n;};
const TILE=[1450,22,1590,162],SLEEP=[1592,30,1706,154],SETTINGS=[1712,30,1826,154],CLOCK=[55,22,1440,162];
/** Focus on the code tile, seen in the frames: a dashboard can start with focus anywhere, so a fixed key path is not enough. */
const toCodeTile=async()=>{
  keys(['DPAD_DOWN','DPAD_DOWN']);const below=await frame();   // focus below the top row
  keys(['DPAD_UP','DPAD_UP','DPAD_UP','DPAD_UP','DPAD_UP']);   // Up on the top row stays there
  const at=await until('focus on the top row',async()=>{const f=await frame();return changed(below,f,TILE)>40?'tile':changed(below,f,SETTINGS)>150?'settings':changed(below,f,SLEEP)>150?'sleep':changed(below,f,CLOCK)>1500?'clock':null;});
  const path={tile:[],settings:['DPAD_LEFT','DPAD_LEFT'],sleep:['DPAD_LEFT'],clock:['DPAD_RIGHT']}[at];
  if(path.length)keys(path);
  await until('focus on the code tile (from '+at+')',async()=>changed(below,await frame(),TILE)>40);
};

process.on('uncaughtException',e=>{console.error('FAIL: '+e.message);if(started&&job)task('chromecast:remote-stop','JOB='+job);process.exit(1);});   // a crash must not leave the TV reserved
(async()=>{let pairId,tvId,tvKey;try{
  if(!job){job=await until('a remote session on '+DEVICE,async()=>{const out=task('chromecast:remote-start','DEVICE='+DEVICE),m=out.match(/"id": "(J-[0-9a-f]+)"/);if(!m)console.log('  '+out.trim().split('\n').slice(-2)[0].slice(0,160));return m?m[1]:null;},3000);started=true;}
  console.log(stamp()+' remote session '+job+' on '+DEVICE);
  task('chromecast:remote-launch','JOB='+job,'APP=homeboard-tv');
  {const c=qr(await frame());if(!c||!c.top)keys(['BACK']);}   // a widget left open full screen

  // 1. Scan, then pair.
  const code=await scan();base=code.split('/#')[0];
  const scanned=await tv('/api/pair',{invitation:code.split('/#')[1],name:'Pairing e2e'});
  if(scanned.json.status!=='approved')fail('the scan did not connect: '+JSON.stringify(scanned.json));
  tvId=scanned.json.tvId;
  const paired=await tv('/api/pair-phone',{publicKey,name:'Pairing e2e'},scanned.json.token);
  if(paired.status!==200)fail('pairing refused: '+paired.status+' '+JSON.stringify(paired.json));
  ({pairId,tvKey}=paired.json);
  if(paired.json.tvId!==tvId||!tvKey)fail('pairing answer incomplete: '+JSON.stringify(paired.json));
  const curve=crypto.createPublicKey({key:Buffer.from(tvKey,'base64url'),format:'der',type:'spki'}).asymmetricKeyDetails.namedCurve;
  if(curve!=='prime256v1')fail('the TV key is not EC P-256: '+curve);
  ok(`scanned ${base} and paired (TV ${tvId}); the TV's Keystore key is EC P-256 (${curve}) and is pinned`);
  if(PAIR_ONLY)return;   // the Keystore check alone: the finally block forgets the test pairing
  const again=await tv('/api/pair-phone',{publicKey,name:'Pairing e2e'},scanned.json.token);
  if(again.status!==403)fail('the same scan paired twice: '+again.status);
  ok('the same scan cannot pair a second time (403)');

  // 2. Disconnect phones · new code, pressed on the TV.
  await toCodeTile();keys(['DPAD_CENTER']);
  const panel=await until('the phone panel with its code',async()=>{const f=await frame();return panelOpen(f)&&panelQr(f)?f:null;});keep(panel,'1-phone-panel');
  keys(['DPAD_RIGHT','DPAD_RIGHT','DPAD_CENTER']);   // Return to dashboard, Devices, Disconnect phones · new code
  await until('the old session to be refused',async()=>{try{return (await tv('/api/status',{},scanned.json.token)).json.status==='expired';}catch(e){return false;}});
  const fresh=await scan(code);
  ok('Disconnect phones · new code ended the session and changed the code');

  // 3. Renew silently.
  const renewed=await until('a renewed session',async()=>{try{const r=await renew(pairId,tvId,tvKey);return r.token?r:null;}catch(e){return null;}});
  const status=(await tv('/api/status',{},renewed.token)).json;
  if(status.status!=='approved'||status.tvId!==tvId)fail('the renewed session is not approved: '+JSON.stringify(status));
  ok(`renewed with no scan: the TV's signature checked out, the session is approved for ${Math.round(renewed.remaining/60000)} minutes, as "${status.who}"`);
  if(fresh!==(await scan()))fail('a renewal changed the code on the top row');
  ok('a renewal leaves the code on the top row as it was');

  // 4. The renewed session streams a fixture video.
  const url=`http://${lan()}:${await serve()}/fixture.mp4`;
  const play=await tv('/api/video-play-conditional',{url,expectedInstanceId:'',tvId},renewed.token);
  if(play.status!==200)fail('play: '+play.status+' '+JSON.stringify(play.json));
  const instance=play.json.instanceId;
  await until('the fixture video playing',async()=>{const s=(await tv('/api/video-status',{keepAlive:true},renewed.token)).json;return s.active&&s.instanceId===instance&&s.playing&&s.positionMs>1000;});
  keep(await frame(),'2-playing');
  ok('the renewed session started the fixture video, and it plays');
  const stop=await tv('/api/video-control-conditional',{action:'stop',instanceId:instance},renewed.token);
  if(stop.json.active!==false)fail('stop left the player open: '+JSON.stringify(stop.json));
  await scan();   // Home is back, with its code
  ok('stopped; Home is back');

  // 5. Remove on the TV.
  await toCodeTile();keys(['DPAD_CENTER']);
  await until('the phone panel',async()=>{const f=await frame();return panelOpen(f)&&panelQr(f);});
  keys(['DPAD_RIGHT','DPAD_CENTER']);   // Devices
  const devices=await until('the Devices panel',async()=>{const f=await frame();return panelOpen(f)&&!panelQr(f)?f:null;});keep(devices,'3-devices');
  keys(['DPAD_CENTER']);   // Remove 1: the paired phones come first
  const confirm=await until('the Remove confirmation',async()=>{const f=await frame();return diff(devices.png,f.png)>2000?f:null;});keep(confirm,'4-remove-confirm');
  keys(['DPAD_CENTER']);   // Remove
  await until('the session to end at once',async()=>(await tv('/api/status',{},renewed.token)).json.status==='expired');
  ok('Remove ended the paired session at once');
  const refused=await renew(pairId,tvId,tvKey);
  if(refused.status!==401)fail('a removed phone renewed: '+refused.status+' '+JSON.stringify(refused.json));
  if(refused.json.tvId!==tvId||refused.json.nonce!==refused.phoneNonce||!checks(tvKey,context('unpaired',tvId,refused.phoneNonce),refused.json.signature))fail('the 401 is not signed by the TV');
  ok('the next renewal answers 401, signed by the TV');
  pairId=null;
  keys(['BACK']);keep(await frame(),'5-after');
}catch(e){if(!process.exitCode)process.exitCode=1;console.error(e.message);}
finally{
  if(pairId&&base){   // leave no test pairing behind: forget it through a session of its own
    try{const r=await renew(pairId,tvId,tvKey);if(r.token){const f=await tv('/api/paired-forget',{},r.token);console.log(stamp()+' test pairing forgotten on the TV: '+f.status);}else console.log(stamp()+' WARN: test pairing left on the TV; remove "Pairing e2e" under Devices');}catch(e){console.log(stamp()+' WARN: test pairing left on the TV: '+e.message);}
  }
  if(server)server.close();if(started)task('chromecast:remote-stop','JOB='+job);console.log(process.exitCode?'RESULT: FAIL':'RESULT: PASS');process.exit(process.exitCode||0);}
})();
