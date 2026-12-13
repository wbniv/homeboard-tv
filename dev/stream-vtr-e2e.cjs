/* End to end check of the TV side of streaming control on a real TV through the coordinator
   (docs/plans/2026-12-13-scrubber-pending-target.md, docs/plans/2026-12-13-phone-page-redesign.md stage 1).
   This host plays the part of a phone: it reads the pairing code off the TV's top row, connects with it (no Allow press), serves a
   3-minute test video over the LAN with byte ranges, plays it on the TV, then seeks, skips and stops, and judges what the TV shows.
   1. Scanning the code connects at once, and the code on the TV is then a different one.
   2. The TV plays the served file and reports its position and length.
   3. A seek that stands for a forward skip puts the big ▶▶ mark on the right of the picture, and the TV reaches the target.
   4. A back skip puts the big ◀◀ mark on the left.
   5. Stop closes the player: the top row is back and the TV reports nothing playing.
   Nothing waits a guessed time for success: each step polls the TV's own status or fetches frames until the expected change shows, and
   fails at a deadline. The only cadence is the poll interval itself.
   Run:  node dev/stream-vtr-e2e.cjs   (JOB=J-... reuses an open remote session; VIDEO=path.mp4 serves another file) */
const {execFileSync}=require('child_process'),fs=require('fs'),http=require('http'),os=require('os'),path=require('path');
const ROOT=path.resolve(__dirname,'..');
const {PNG}=require(ROOT+'/artifacts/phone-browser/node_modules/pngjs'),jsQR=require(ROOT+'/artifacts/phone-browser/node_modules/jsqr');
const DEVICE=process.env.DEVICE||'chromecast-test-01',DEADLINE_MS=Number(process.env.DEADLINE_MS||25000);
const VIDEO=process.env.VIDEO||path.join(os.homedir(),'tmp/e2e/e2e.mp4');
const task=(...a)=>{try{return execFileSync('task',a,{cwd:ROOT,encoding:'utf8',stdio:['ignore','pipe','pipe']});}catch(e){return (e.stdout||'')+(e.stderr||'');}};
const fail=m=>{console.error('FAIL: '+m);process.exitCode=1;throw new Error(m);};
const ok=m=>console.log('ok   '+m);
const cadence=ms=>new Promise(r=>setTimeout(r,ms));   // the interval of a poll, never a wait for success
let job=process.env.JOB,started=false,fileServer;
const frame=()=>{const out=task('chromecast:remote-frame','JOB='+job),m=out.match(/"path": "([^"]+)"/);if(!m)fail('no frame: '+out.slice(-200));const f=m[1],png=PNG.sync.read(fs.readFileSync(f));fs.unlinkSync(f);return png;};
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
  fileServer=http.createServer((req,res)=>{const m=/bytes=(\d*)-(\d*)/.exec(req.headers.range||'');let a=0,b=size-1;
    if(m){a=m[1]?+m[1]:size-+m[2];b=m[1]&&m[2]?+m[2]:size-1;res.writeHead(206,{'content-type':'video/mp4','accept-ranges':'bytes','content-range':`bytes ${a}-${b}/${size}`,'content-length':b-a+1});}
    else res.writeHead(200,{'content-type':'video/mp4','accept-ranges':'bytes','content-length':size});
    if(req.method==='HEAD')return res.end();fs.createReadStream(VIDEO,{start:a,end:b}).pipe(res);});
  fileServer.listen(0,'0.0.0.0',()=>resolve(fileServer.address().port));});
const lan=()=>{for(const l of Object.values(os.networkInterfaces()))for(const a of l)if(a.family==='IPv4'&&!a.internal&&/^(192\.168|10\.)/.test(a.address))return a.address;fail('no LAN address');};
(async()=>{try{
  if(!fs.existsSync(VIDEO))fail('no test video at '+VIDEO+' (ffmpeg -f lavfi -i testsrc=duration=180:size=640x360:rate=24 ...)');
  if(!job){const out=task('chromecast:remote-start','DEVICE='+DEVICE),m=out.match(/"id": "(J-[0-9a-f]+)"/);if(!m)fail('no remote session: '+out.slice(-200));job=m[1];started=true;}
  task('chromecast:remote-launch','JOB='+job,'APP=homeboard-tv');
  // 1. Connect by the code on the top row.
  const first=await until('the pairing code on the top row',async()=>code(frame()));
  base=first.split('/#')[0];const invitation=first.split('/#')[1];
  const pair=await tv('/api/pair',{invitation,name:'e2e phone'});
  if(pair.json.status!=='approved')fail('scanning the code did not connect at once: '+JSON.stringify(pair.json));
  token=pair.json.token;ok('scanning the code connected at once (no Allow), as "e2e phone"');
  await until('a new code on the TV after the connection',async()=>{const c=code(frame());return c&&c!==first?c:null;});
  ok('the code on the TV changed after the connection');
  // 2. Play the served file.
  const port=await serve(),url=`http://${lan()}:${port}/e2e.mp4`;
  const play=await tv('/api/video-play',{url});if(Math.floor(play.status/100)!==2)fail('video-play: '+play.status+' '+JSON.stringify(play.json));
  const playing=await until('the TV playing the file',async()=>{const s=await status();return s.active&&s.playing&&s.lengthMs>0?s:null;});
  if(!/e2e\.mp4/.test(playing.title))fail('the TV shows another title: '+playing.title);
  ok(`the TV plays ${playing.title}, ${Math.round(playing.lengthMs/1000)} s long`);
  // 3. A forward skip from the phone: the big mark on the right, and the TV reaches the target.
  const quiet=frame(),baseRight=whites(quiet,RIGHT),baseLeft=whites(quiet,LEFT);
  const skip=async(deltaMs)=>{const s=await status(),target=Math.max(0,Math.min(s.lengthMs-1000,s.positionMs+deltaMs));await tv('/api/video-control',{action:'seek',positionMs:target,skipMs:deltaMs});return target;};
  let target=await skip(30000);
  const train=setInterval(()=>skip(5000).then(t=>{target=t;}),400);   // taps keep the mark on screen long enough for a frame
  const withMark=await until('the big forward mark on the right',async()=>{const f=frame();return whites(f,RIGHT)-baseRight>3500?f:null;});
  clearInterval(train);
  ok(`the big forward mark is on the right (${whites(withMark,RIGHT)-baseRight} more white pixels there)`);
  if(whites(withMark,LEFT)-baseLeft>3500)fail('the forward mark also appeared on the left');
  await until('the TV at the target',async()=>{const s=await status();return Math.abs(s.positionMs-target)<2500?s:null;});
  ok('the TV reached the seek target');
  // 4. A back skip: the mark on the left.
  const back=setInterval(()=>skip(-5000).then(t=>{target=t;}),400);
  const backMark=await until('the big back mark on the left',async()=>{const f=frame();return whites(f,LEFT)-baseLeft>3500?f:null;});
  clearInterval(back);
  ok(`the big back mark is on the left (${whites(backMark,LEFT)-baseLeft} more white pixels there)`);
  // 5. Stop closes the player.
  const stop=await tv('/api/video-control',{action:'stop'});if(stop.json.active!==false)fail('stop left the player open: '+JSON.stringify(stop.json));
  await until('the TV back on Home with its code',async()=>code(frame()));
  ok('stop closed the player and Home is back with its code');
}catch(e){if(!process.exitCode)process.exitCode=1;console.error(e.message);}
finally{if(fileServer)fileServer.close();if(started)task('chromecast:remote-stop','JOB='+job);console.log(process.exitCode?'RESULT: FAIL':'RESULT: PASS');process.exit(process.exitCode||0);}
})();
