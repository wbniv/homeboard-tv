/* End to end check of the TV side of streaming control on a real TV through the coordinator
   (docs/plans/2026-12-13-scrubber-pending-target.md, docs/plans/2026-12-13-phone-page-redesign.md stage 1).
   This host plays the part of a phone: it reads the pairing code off the TV's top row, connects with it (no Allow press), serves a
   3-minute test video over the LAN with byte ranges, plays it on the TV, then seeks, skips and stops, and judges what the TV shows.
   1. Scanning the code connects at once, and the code on the TV is then a different one.
   2. The TV plays the served file and reports its position and length.
   3. A seek that stands for a forward skip puts the big ▶▶ mark on the right of the picture, and the TV reaches the target.
   4. A back skip puts the big ◀◀ mark on the left.
   5. A pause from the phone shows only a small mark in the corner (no overlay and menu), and play clears it.
   6. Stop closes the player: the top row is back and the TV reports nothing playing.
   Nothing waits a guessed time for success: each step polls the TV's own status or fetches frames until the expected change shows, and
   fails at a deadline. The only cadence is the poll interval itself.
   Run:  node dev/stream-vtr-e2e.cjs   (JOB=J-... reuses an open remote session; VIDEO=path.mp4 serves another file) */
const {execFileSync}=require('child_process'),fs=require('fs'),http=require('http'),os=require('os'),path=require('path');
const ROOT=path.resolve(__dirname,'..');
const {PNG}=require(ROOT+'/artifacts/phone-browser/node_modules/pngjs'),jsQR=require(ROOT+'/artifacts/phone-browser/node_modules/jsqr');
const DEVICE=process.env.E2E_DEVICE||'chromecast-test-01',DEADLINE_MS=Number(process.env.DEADLINE_MS||25000);
const VIDEO=process.env.VIDEO||path.join(os.homedir(),'tmp/e2e/e2e.mp4');
/** A task started from inside `task e2e` must not inherit the variables the outer task exported (TASK_*, WF_CC_*, DEVICE, FEATURE...): the nested one loses its own DEVICE. */
const cleanEnv=()=>Object.fromEntries(Object.entries(process.env).filter(([k])=>!/^(TASK_|WF_CC_|DEVICE$|FEATURE$|CLI_|E2E_DEVICE$)/.test(k)));
const task=(...args)=>{try{return execFileSync('task',args,{cwd:ROOT,encoding:'utf8',stdio:['ignore','pipe','pipe'],env:cleanEnv()});}catch(e){return (e.stdout||'')+(e.stderr||'');}};
const fail=m=>{console.error('FAIL: '+m);process.exitCode=1;throw new Error(m);};
const ok=m=>console.log('ok   '+m);
const cadence=ms=>new Promise(r=>setTimeout(r,ms));   // the interval of a poll, never a wait for success
let job=process.env.JOB,started=false,fileServer,lastRequestAt=0;const open=new Set();
const {execFile}=require('child_process');
const taskAsync=(...a)=>new Promise(res=>execFile('task',a,{cwd:ROOT,encoding:'utf8',env:cleanEnv()},(e,out,err)=>res((out||'')+(err||''))));
/** Asynchronous on purpose: a blocking fetch freezes the timers, and the skip train would fire only between frames. */
const frame=async()=>{const out=await taskAsync('chromecast:remote-frame','JOB='+job),m=out.match(/"path": "([^"]+)"/);if(!m)fail('no frame: '+out.slice(-200));const f=m[1],png=PNG.sync.read(fs.readFileSync(f));fs.unlinkSync(f);return png;};
const code=png=>{const r=jsQR(new Uint8ClampedArray(png.data),png.width,png.height);return r&&r.location.bottomRightCorner.y<200?r.data:null;};
/** Pixels in the box that are nearly white: the chevrons and the amount of the skip mark. */
const whites=(png,[x0,y0,x1,y1])=>{let n=0;for(let y=y0;y<y1;y++)for(let x=x0;x<x1;x++){const i=(y*png.width+x)*4;if(png.data[i]>238&&png.data[i+1]>238&&png.data[i+2]>238)n++;}return n;};
const RIGHT=[1290,360,1780,720],LEFT=[140,360,630,720];
const until=async(what,fn)=>{const end=Date.now()+DEADLINE_MS;for(;;){const r=await fn();if(r)return r;if(Date.now()>end)fail('timed out waiting for: '+what);await cadence(300);}};
let base,token;
const tv=(p,body)=>new Promise((resolve,reject)=>{const data=JSON.stringify(body||{}),u=new URL(base);
  const req=http.request({host:u.hostname,port:u.port,path:p,method:'POST',headers:{'content-type':'application/json','content-length':Buffer.byteLength(data),origin:base,'x-homeboard-session':token||''}},res=>{let s='';res.on('data',c=>s+=c);res.on('end',()=>{try{resolve({status:res.statusCode,json:JSON.parse(s||'{}')});}catch(e){resolve({status:res.statusCode,json:{}})}});});
  req.on('error',reject);req.end(data);});
const status=async()=>(await tv('/api/video-status')).json;
const serve=()=>new Promise(resolve=>{const size=fs.statSync(VIDEO).size;
  fileServer=http.createServer((req,res)=>{lastRequestAt=Date.now();const m=/bytes=(\d*)-(\d*)/.exec(req.headers.range||'');let a=0,b=size-1;
    if(m){a=m[1]?+m[1]:size-+m[2];b=m[1]&&m[2]?+m[2]:size-1;b=Math.min(b,size-1);
      if(a>=size||b<a){res.writeHead(416,{'content-range':`bytes */${size}`});return res.end();}   // a range at or past the end, as a player's probe asks
      res.writeHead(206,{'content-type':'video/mp4','accept-ranges':'bytes','content-range':`bytes ${a}-${b}/${size}`,'content-length':b-a+1});}
    else res.writeHead(200,{'content-type':'video/mp4','accept-ranges':'bytes','content-length':size});
    if(req.method==='HEAD')return res.end();fs.createReadStream(VIDEO,{start:a,end:b}).on('error',()=>res.destroy()).pipe(res);});
  fileServer.on('connection',s=>{open.add(s);s.on('close',()=>open.delete(s));});
  fileServer.listen(0,'0.0.0.0',()=>resolve(fileServer.address().port));});
const lan=()=>{for(const l of Object.values(os.networkInterfaces()))for(const a of l)if(a.family==='IPv4'&&!a.internal&&/^(192\.168|10\.)/.test(a.address))return a.address;fail('no LAN address');};
process.on('uncaughtException',e=>{console.error('FAIL: '+e.message);process.exitCode=1;if(started&&job)task('chromecast:remote-stop','JOB='+job);process.exit(1);});   // a crash must not leave Cast1 reserved
(async()=>{try{
  if(!fs.existsSync(VIDEO))fail('no test video at '+VIDEO+' (ffmpeg -f lavfi -i color=c=0x1b2a3a:s=640x360:r=24:d=180 -f lavfi -i sine=frequency=440:duration=180 -c:v libx264 -preset ultrafast -pix_fmt yuv420p -g 24 -c:a aac -movflags +faststart: a plain dark picture, so nothing in it is white)');
  if(!job){   // the device may still be winding down a previous session: ask again until it is free (the success signal), within the deadline
    job=await until('a remote session on '+DEVICE,async()=>{const out=task('chromecast:remote-start','DEVICE='+DEVICE),m=out.match(/"id": "(J-[0-9a-f]+)"/);return m?m[1]:null;});started=true;}
  task('chromecast:remote-launch','JOB='+job,'APP=homeboard-tv');
  // 1. Connect by the code on the top row.
  // A frame can be a moment old, so a code read from it may belong to a session the app has since replaced: read a fresh frame and try
  // again until a code is accepted. That is the success signal, not a delay.
  let first,pair;
  await until('a code from the top row that connects',async()=>{
    const c=code(await frame());if(!c)return false;
    base=c.split('/#')[0];pair=await tv('/api/pair',{invitation:c.split('/#')[1],name:'e2e phone'});
    if(pair.json.status==='approved'){first=c;return true;}
    return false;});
  token=pair.json.token;ok('scanning the code connected at once (no Allow), as "e2e phone"');
  await until('a new code on the TV after the connection',async()=>{const c=code(await frame());return c&&c!==first?c:null;});
  ok('the code on the TV changed after the connection');
  // 2. Play the served file.
  const port=await serve(),url=`http://${lan()}:${port}/e2e.mp4`;
  const play=await tv('/api/video-play',{url});if(Math.floor(play.status/100)!==2)fail('video-play: '+play.status+' '+JSON.stringify(play.json));
  const playing=await until('the TV playing the file',async()=>{const s=await status();return s.active&&s.playing&&s.lengthMs>0?s:null;});
  if(!/e2e\.mp4/.test(playing.title))fail('the TV shows another title: '+playing.title);
  ok(`the TV plays ${playing.title}, ${Math.round(playing.lengthMs/1000)} s long`);
  // 3. A forward skip from the phone: the big mark on the right, and the TV reaches the target.
  const quiet=await frame(),baseRight=whites(quiet,RIGHT),baseLeft=whites(quiet,LEFT);
  // The phone's way: the target accumulates from the previous target (a lagging TV clock cannot make quick taps land short), the TV is sent the
  // absolute target, and the step rides along as the hint the mark shows. Kept inside the video so the clip never ends under the test.
  let target=null;const LENGTH=playing.lengthMs;
  const skipTo=async(deltaMs)=>{target=Math.max(5000,Math.min(LENGTH-40000,target+deltaMs));const r=await tv('/api/video-control',{action:'seek',positionMs:target,skipMs:deltaMs});if(process.env.E2E_TRACE)console.log('  seek',target,deltaMs,'->',r.status,JSON.stringify(r.json));};
  const arrive=async()=>{let last;try{return await until('the TV at the target',async()=>{last=await status();return last.active&&Math.abs(last.positionMs-target)<2500?last:null;});}
    catch(e){console.error('last status from the TV: '+JSON.stringify(last)+', target '+target);throw e;}};
  target=(await status()).positionMs;await skipTo(30000);
  let train=setInterval(()=>skipTo(2000),400);   // taps keep the mark on screen long enough for a frame
  let lastRight;
  const withMark=await until('the big forward mark on the right',async()=>{const f=await frame();lastRight=f;return whites(f,RIGHT)-baseRight>3500?f:null;}).catch(e=>{
    fs.writeFileSync(path.join(os.homedir(),'tmp/e2e/last-right.png'),PNG.sync.write(lastRight));console.error(`whites on the right now ${whites(lastRight,RIGHT)}, at the start ${baseRight}; frame saved to ~/tmp/e2e/last-right.png`);throw e;});
  clearInterval(train);
  ok(`the big forward mark is on the right (${whites(withMark,RIGHT)-baseRight} more white pixels there)`);
  if(whites(withMark,LEFT)-baseLeft>3500)fail('the forward mark also appeared on the left');
  // The train is over and the video has played on while frames were fetched, so seek once to the final target and check at once.
  await tv('/api/video-control',{action:'seek',positionMs:target});await arrive();ok(`the TV reached the seek target (${Math.round(target/1000)} s)`);
  // 4. A back skip: the mark on the left.
  train=setInterval(()=>skipTo(-2000),400);
  let lastLeft;
  const backMark=await until('the big back mark on the left',async()=>{const f=await frame();lastLeft=f;return whites(f,LEFT)-baseLeft>3500?f:null;}).catch(e=>{
    fs.writeFileSync(path.join(os.homedir(),'tmp/e2e/last-left.png'),PNG.sync.write(lastLeft));console.error(`whites on the left now ${whites(lastLeft,LEFT)}, at the start ${baseLeft}; frame saved to ~/tmp/e2e/last-left.png`);throw e;});
  clearInterval(train);
  ok(`the big back mark is on the left (${whites(backMark,LEFT)-baseLeft} more white pixels there)`);
  await tv('/api/video-control',{action:'seek',positionMs:target});await arrive();ok('the TV reached the back target too');
  // 5. A pause from the phone leaves the picture alone: a small mark in the corner, no overlay and menu.
  const CORNER=[1700,20,1900,130],BOTTOM=[200,900,1700,1060];
  await tv('/api/video-control',{action:'pause'});
  if(process.env.E2E_SKIP_CORNER){await until('the TV paused',async()=>{const x=await status();return x.active&&!x.playing?x:null;});console.log('skip the corner-mark check (the build under test predates it)');}
  else{
  const paused=await until('the small pause mark in the corner',async()=>{const f=await frame();return whites(f,CORNER)>250?f:null;});
  if(whites(paused,BOTTOM)>300)fail('the pause opened the overlay over the picture ('+whites(paused,BOTTOM)+' white pixels at the bottom)');
  ok(`a pause from the phone shows only the corner mark (${whites(paused,CORNER)} white pixels there, ${whites(paused,BOTTOM)} at the bottom)`);}
  // 5b. A long pause (SOAK_MIN minutes, default 0 = skipped): the stream must still be there at the end. Each minute: what the TV shows, how many
  //     connections its player holds open to the file, and how long since it last asked for bytes. That is the evidence for the phone app's idle rule.
  const SOAK=Number(process.env.SOAK_MIN||0);
  if(SOAK>0){const held=(await status()).positionMs;
    for(let m=1;m<=SOAK;m++){
      for(let i=0;i<4;i++){   // the app's own poll, every 15 s here
        let r;try{r=await tv('/api/video-status',{keepAlive:true});}catch(e){fail(`the phone link was gone after about ${m-1} min: ${e.message}`);}
        if(r.status!==200)fail(`the phone link was dropped after about ${m-1} min (the TV answered ${r.status}: ${JSON.stringify(r.json)})`);
        if(i%2===1)await frame();   // a remote session that sees no frame for a couple of minutes expires, and its cleanup closes the player: a frame every 30 s keeps it
        await cadence(15000);}
      const s=await status(),quiet=lastRequestAt?Math.round((Date.now()-lastRequestAt)/1000):-1;
      console.log(`  soak ${m} min: active=${s.active} playing=${s.playing} position=${Math.round(s.positionMs/1000)} s, ${open.size} connection(s) held open, last request ${quiet} s ago`);
      if(!s.active)fail(`the TV dropped the paused video after ${m} min`);
      if(s.playing)fail(`the paused video started playing by itself after ${m} min`);
      if(Math.abs(s.positionMs-held)>1500)fail(`the paused position moved from ${held} to ${s.positionMs}`);}
    ok(`paused for ${SOAK} min: the TV kept the video and the phone link, paused at the same place`);}
  await tv('/api/video-control',{action:'play'});
  if(SOAK>0){const at=(await status()).positionMs;await until('the video playing on after the long pause',async()=>{const s=await status();return s.active&&s.playing&&s.positionMs>at+1500?s:null;});ok('after the long pause it played on');}
  if(!process.env.E2E_SKIP_CORNER){await until('the corner mark gone after play',async()=>{const f=await frame();return whites(f,CORNER)<60?f:null;});
  ok('playing again cleared the mark');}
  // 6. Stop closes the player.
  const stop=await tv('/api/video-control',{action:'stop'});if(stop.json.active!==false)fail('stop left the player open: '+JSON.stringify(stop.json));
  await until('the TV back on Home with its code',async()=>code(await frame()));
  ok('stop closed the player and Home is back with its code');
}catch(e){if(!process.exitCode)process.exitCode=1;console.error(e.message);}
finally{if(fileServer)fileServer.close();if(started)task('chromecast:remote-stop','JOB='+job);console.log(process.exitCode?'RESULT: FAIL':'RESULT: PASS');process.exit(process.exitCode||0);}
})();
