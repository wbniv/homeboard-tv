/* End to end check of the TV's half of "a screen joins a running video" (docs/plans/2026-12-17-add-screen-while-streaming.md), on a real TV
   through the coordinator. This computer plays the part of the phone: it connects with the code on the TV's top row and serves the packaged
   10-minute test video (time on the picture, a beep every second).
   1. Asked to open the video 5 minutes in and muted, the TV does: its first answer while playing is at that place and already muted.
   2. Unmute brings the sound back to what it was; a video opened after that has its sound.
   3. It is timed, several times: from the request to the moment the video runs. StreamScreens.JOIN_LEAD_MS is set from that.
   Run:  node dev/stream-join-e2e.cjs   (E2E_DEVICE=..., JOB=J-... reuses an open remote session, ROUNDS=5) */
const {execFileSync,execFile}=require('child_process'),fs=require('fs'),http=require('http'),os=require('os'),path=require('path');
const ROOT=path.resolve(__dirname,'..');
const {PNG}=require(ROOT+'/artifacts/phone-browser/node_modules/pngjs'),jsQR=require(ROOT+'/artifacts/phone-browser/node_modules/jsqr');
const DEVICE=process.env.E2E_DEVICE||'chromecast-test-01',DEADLINE_MS=Number(process.env.DEADLINE_MS||40000),ROUNDS=Number(process.env.ROUNDS||5);
const QUIET=3;   // percent: the check may run at night
const VIDEO=process.env.VIDEO||path.join(ROOT,'launcher/app/src/debug/res/raw/stream_fixture.mp4');
const cleanEnv=()=>Object.fromEntries(Object.entries(process.env).filter(([k])=>!/^(TASK_|WF_CC_|DEVICE$|FEATURE$|CLI_|E2E_DEVICE$)/.test(k)));
const task=(...args)=>{try{return execFileSync('task',args,{cwd:ROOT,encoding:'utf8',stdio:['ignore','pipe','pipe'],env:cleanEnv()});}catch(e){return (e.stdout||'')+(e.stderr||'');}};
const taskAsync=(...a)=>new Promise(res=>execFile('task',a,{cwd:ROOT,encoding:'utf8',env:cleanEnv()},(e,out,err)=>res((out||'')+(err||''))));
const fail=m=>{console.error('FAIL: '+m);process.exitCode=1;throw new Error(m);},ok=m=>console.log('ok   '+m);
const cadence=ms=>new Promise(r=>setTimeout(r,ms));   // the interval of a poll, never a wait for success
const until=async(what,fn,every=300)=>{const end=Date.now()+DEADLINE_MS;for(;;){const r=await fn();if(r)return r;if(Date.now()>end)fail('timed out waiting for: '+what);await cadence(every);}};
let job=process.env.JOB,started=false,server,base,token;
const frame=async()=>{const out=await taskAsync('chromecast:remote-frame','JOB='+job),m=out.match(/"path": "([^"]+)"/);if(!m)fail('no frame: '+out.slice(-200));return {file:m[1],png:PNG.sync.read(fs.readFileSync(m[1]))};};
const code=({png})=>{const r=jsQR(new Uint8ClampedArray(png.data),png.width,png.height);return r&&r.location.bottomRightCorner.y<200?r.data:null;};
const tv=(p,body)=>new Promise((resolve,reject)=>{const data=JSON.stringify(body||{}),u=new URL(base);
  const req=http.request({host:u.hostname,port:u.port,path:p,method:'POST',headers:{'content-type':'application/json','content-length':Buffer.byteLength(data),origin:base,'x-homeboard-session':token||''}},res=>{let t='';res.on('data',d=>t+=d);res.on('end',()=>{let json={};try{json=JSON.parse(t);}catch(e){}resolve({status:res.statusCode,json});});});
  req.on('error',reject);req.end(data);});
const serve=()=>new Promise(resolve=>{const size=fs.statSync(VIDEO).size;
  server=http.createServer((req,res)=>{const m=/bytes=(\d*)-(\d*)/.exec(req.headers.range||'');let a=0,b=size-1;
    if(m){a=m[1]?+m[1]:size-+m[2];b=Math.min(m[1]&&m[2]?+m[2]:size-1,size-1);if(a>=size||b<a){res.writeHead(416,{'content-range':`bytes */${size}`});return res.end();}}
    res.writeHead(m?206:200,{'content-type':'video/mp4','accept-ranges':'bytes','content-length':b-a+1,...(m?{'content-range':`bytes ${a}-${b}/${size}`}:{})});
    if(req.method==='HEAD')return res.end();fs.createReadStream(VIDEO,{start:a,end:b}).on('error',()=>res.destroy()).pipe(res);});
  server.listen(0,'0.0.0.0',()=>resolve(server.address().port));});
const lan=()=>{for(const l of Object.values(os.networkInterfaces()))for(const a of l)if(a.family==='IPv4'&&!a.internal&&/^(192\.168|10\.)/.test(a.address))return a.address;fail('no LAN address');};
process.on('uncaughtException',e=>{console.error('FAIL: '+e.message);if(started&&job)task('chromecast:remote-stop','JOB='+job);process.exit(1);});   // a crash must not leave the TV reserved
(async()=>{try{
  if(!job){job=await until('a remote session on '+DEVICE,async()=>{const out=task('chromecast:remote-start','DEVICE='+DEVICE),m=out.match(/"id": "(J-[0-9a-f]+)"/);if(!m)console.log('  '+out.trim().split('\n').slice(-2)[0].slice(0,160));return m?m[1]:null;},3000);started=true;}
  task('chromecast:remote-launch','JOB='+job,'APP=homeboard-tv');
  let tvId;
  await until('a code on the top row that connects',async()=>{const c=code(await frame());if(!c)return false;
    base=c.split('/#')[0];const pair=await tv('/api/pair',{invitation:c.split('/#')[1],name:'join check'});if(pair.json.status!=='approved')return false;token=pair.json.token;return true;});
  tvId=(await tv('/api/status')).json.tvId;ok('connected with the code on the top row');
  const url=`http://${lan()}:${await serve()}/fixture.mp4`;
  let instance='';
  const open=async(more)=>{const sent=Date.now(),r=await tv('/api/video-play-conditional',{url,expectedInstanceId:instance,tvId,...more});if(r.status!==200)fail('play: '+r.status+' '+JSON.stringify(r.json));instance=r.json.instanceId;return sent;};
  const volume=async(action,level)=>(await tv('/api/video-volume-conditional',{action,instanceId:instance,...(level===undefined?{}:{level})})).json;
  let said='';const running=async()=>until('the video running',async()=>{const at=Date.now(),s=(await tv('/api/video-status')).json;const now=JSON.stringify({...s,instanceId:s.instanceId===instance?'ours':s.instanceId?'other':''});if(process.env.E2E_TRACE&&now!==said){said=now;console.log('  '+new Date().toISOString().slice(11,23)+' '+now);}return s.active&&s.instanceId===instance&&s.ready&&s.playing&&s.lengthMs>0?{...s,at:(at+Date.now())/2}:null;},50);
  const took=[];
  for(let n=1;n<=ROUNDS;n++){
    const from=240000+n*20000,sent=await open({positionMs:from,muted:true}),first=await running(),v=await volume('get');
    if(!v.available||!v.muted||v.level!==0)fail(`round ${n}: not muted when it began to play: ${JSON.stringify(v)}`);
    const moving=await until('the clock moving',async()=>{const at=Date.now(),s=(await tv('/api/video-status')).json;return s.positionMs>Math.max(first.positionMs,from)+700?{...s,at}:null;},50);
    if(Math.abs(moving.positionMs-from)>6000)fail(`round ${n}: asked for ${from}, at ${moving.positionMs}`);
    const loading=Math.round((moving.at-sent)-(moving.positionMs-from));took.push(loading);
    console.log(`  round ${n}: muted at its first answer; opened at ${(from/1000).toFixed(0)} s, running ${loading} ms after the request`);
  }
  ok(`${ROUNDS} times the TV opened the video at its place, and muted from its first answer`);
  const shot=await frame();fs.mkdirSync(path.join(ROOT,'artifacts/stream-join'),{recursive:true});fs.copyFileSync(shot.file,path.join(ROOT,'artifacts/stream-join',DEVICE+'.png'));
  await volume('set',QUIET);await volume('mute');const un=await volume('unmute');if(!un.available||un.muted||un.level!==QUIET)fail('unmute: '+JSON.stringify(un));ok(`unmute brought the sound back, at ${un.level}%`);await volume('mute');
  await open({});await running();const next=await volume('get');if(next.muted||next.level!==un.level)fail('the next video has no sound: '+JSON.stringify(next));await volume('mute');ok('a video opened without muted has its sound, though the one before was muted');
  const stop=await tv('/api/video-control-conditional',{action:'stop',instanceId:instance});if(stop.json.active!==false)fail('stop left the player open: '+JSON.stringify(stop.json));ok('stop closed the player');
  took.sort((a,b)=>a-b);console.log(`loading took ${took.join(', ')} ms; median ${took[took.length>>1]} ms`);
}catch(e){if(!process.exitCode)process.exitCode=1;console.error(e.message);}
finally{if(server)server.close();if(started)task('chromecast:remote-stop','JOB='+job);console.log(process.exitCode?'RESULT: FAIL':'RESULT: PASS');process.exit(process.exitCode||0);}
})();
