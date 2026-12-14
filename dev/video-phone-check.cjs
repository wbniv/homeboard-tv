/* Play on the TV (assets/phone/videos.js) in Chromium and WebKit against a fake TV that speaks the real slice protocol:
   link errors and hand-off, a file sent in 8 MiB slices with a dropped slice, Continue sending, too big, the TV closing
   the session, Thai, and 320 px. docs/plans/2026-12-11-play-from-phone.md. No device and no TV are involved. */
// ROOT and CHROME let it run on a host without the Playwright image: ROOT=$PWD CHROME=/usr/bin/google-chrome (Chromium only).
const ROOT=process.env.ROOT||'/workspace',CHROME=process.env.CHROME;
const {chromium,webkit,devices}=require(ROOT+'/artifacts/phone-browser/node_modules/playwright');
const fs=require('fs'),http=require('http'),assert=require('assert'),crypto=require('crypto');
const root=ROOT+'/launcher/app/src/main/assets/phone',out=ROOT+'/artifacts/videos';fs.mkdirSync(out,{recursive:true});
// From PUT number dropAt (counted from 1) every slice loses its connection, as when the phone leaves Wi-Fi (browsers retry a
// reset PUT once, so a single drop is not enough); from PUT number expireAt the session is gone.
const tv={maxBytes:2_100_000_000,uploads:new Map(),played:[],dropAt:0,expireAt:0,expired:false,puts:0,now:null,statusPolls:0};
function reply(res,code,body){res.writeHead(code,{'Content-Type':'application/json'});res.end(JSON.stringify(body));}
function readBody(req){return new Promise(r=>{const parts=[];req.on('data',d=>parts.push(d));req.on('end',()=>r(Buffer.concat(parts)));});}
const server=http.createServer(async(req,res)=>{
 if(req.url==='/'){res.setHeader('Content-Type','text/html; charset=utf-8');res.end('<!doctype html><meta name="viewport" content="width=device-width,initial-scale=1"><link rel="stylesheet" href="/editor.css"><p id="announcement"></p><main id="editor"></main><script src="/strings.js"></script><script src="/videos.js"></script>');return;}
 if(!req.url.startsWith('/api/')){const p=root+req.url;if(fs.existsSync(p)){res.setHeader('Content-Type',req.url.endsWith('.js')?'text/javascript; charset=utf-8':'text/css');res.end(fs.readFileSync(p));}else res.writeHead(404).end();return;}
 if(req.method==='PUT'&&tv.puts+1===tv.expireAt){tv.puts++;tv.expired=true;}
 if(tv.expired||req.headers['x-homeboard-session']!=='token')return reply(res,403,{error:'Approval expired or revoked; reconnect on TV',field:'request'});
 if(req.method==='PUT'){
  tv.puts++;const id=decodeURIComponent(req.url.slice('/api/video-upload/'.length)),u=tv.uploads.get(id);
  if(req.headers['content-type']!=='application/octet-stream')return reply(res,403,{error:'raw',field:'request'});
  const m=/^bytes (\d+)-(\d+)\/(\d+)$/.exec(req.headers['content-range']||'');if(!u||!m)return reply(res,400,{error:'range',field:'videoRange'});
  const start=+m[1],end=+m[2];
  if(tv.dropAt&&tv.puts>=tv.dropAt){const chunk=await readBody(req);if(start===u.data.length)u.data=Buffer.concat([u.data,chunk.subarray(0,1000)]);req.socket.destroy();return;}
  const body=await readBody(req);
  if(start!==u.data.length)return reply(res,409,{error:'offset',field:'videoOffset',offset:u.data.length});
  assert.equal(body.length,end-start+1);assert(body.length<=8*1024*1024,'slices are at most 8 MiB');
  u.data=Buffer.concat([u.data,body]);return reply(res,200,{uploadId:id,offset:u.data.length,size:u.size,complete:u.data.length===u.size,fits:true,maxBytes:0,name:u.name});
 }
 const body=JSON.parse((await readBody(req)).toString()||'{}'),path=req.url.slice(5);
 if(path==='video-upload/space')return reply(res,200,{maxBytes:tv.maxBytes});
 if(path==='video-upload/start'){
  if(body.size>tv.maxBytes)return reply(res,200,{uploadId:'',fits:false,maxBytes:tv.maxBytes,offset:0,size:body.size,complete:false,name:body.name});
  let u=[...tv.uploads.values()].find(x=>x.name===body.name&&x.size===body.size);
  if(!u){u={id:crypto.randomBytes(8).toString('hex'),name:body.name,size:body.size,data:Buffer.alloc(0)};tv.uploads.set(u.id,u);}
  return reply(res,200,{uploadId:u.id,fits:true,maxBytes:tv.maxBytes,offset:u.data.length,size:u.size,complete:u.data.length===u.size,name:u.name});
 }
 if(path==='video-upload/cancel'){tv.uploads.delete(body.uploadId);return reply(res,200,{ok:true});}
 if(path==='video-status'){tv.statusPolls++;return reply(res,200,tv.now||{active:false});}
 if(path==='video-control'){if(!tv.now)return reply(res,200,{active:false});if(body.action==='stop'){tv.now=null;return reply(res,200,{active:false});}tv.now.playing=body.action==='play';return reply(res,200,tv.now);}
 if(path==='video-play'){
  if(body.url!==undefined){if(!/^(https?|rtsp|ftp):\/\/./.test(body.url.trim()))return reply(res,422,{error:'That is not a video address',field:'videoUrlScheme'});tv.played.push(body.url.trim());tv.now={active:true,title:body.url.trim().split('/').pop(),positionMs:12000,lengthMs:60000,playing:true};return reply(res,200,{ok:true});}
  const u=tv.uploads.get(body.uploadId);if(!u||u.data.length!==u.size)return reply(res,409,{error:'incomplete',field:'videoIncomplete'});tv.played.push(u);tv.now={active:true,title:u.name,positionMs:0,lengthMs:90000,playing:true};return reply(res,200,{ok:true});
 }
 reply(res,404,{error:'Unknown action',field:'request'});
});
(async()=>{await new Promise(r=>server.listen(0,'0.0.0.0',r));
const file=crypto.randomBytes(20*1024*1024);
for(const [engine,device,label]of (CHROME?[[chromium,devices['Pixel 7'],'chromium']]:[[chromium,devices['Pixel 7'],'chromium'],[webkit,devices['iPhone 13'],'webkit']])){
 tv.uploads.clear();tv.played=[];tv.expired=false;tv.maxBytes=2_100_000_000;
 const browser=await engine.launch(CHROME?{executablePath:CHROME}:{}),page=await browser.newPage({...device}),errors=[];page.on('pageerror',e=>errors.push(e.message));
 await page.goto('http://127.0.0.1:'+server.address().port);
 await page.evaluate(()=>{
  window.lang='en';window.disposers=[];window.token='token';window.announced=[];
  const el=(tag,text,cls)=>{const n=document.createElement(tag);if(text!==undefined)n.textContent=text;if(cls)n.className=cls;return n;};
  const t=(key,args={})=>(PhoneStrings[lang][key]??PhoneStrings.en[key]??key).replace(/\{(\w+)\}/g,(_,k)=>String(args[k]??''));
  const button=(label,fn,cls)=>{const b=el('button',label,cls);b.type='button';b.onclick=()=>Promise.resolve().then(fn).catch(e=>window.lastError=e.message);return b;};
  const field=(p,label,value,edit,type,limits)=>{const wrap=el('label'),input=el('input');wrap.append(el('span',label),input);input.type=type;input.value=value;Object.assign(input,limits);input.setAttribute('aria-label',label);input.oninput=()=>edit(input.value);p.append(wrap);return input;};
  const api=async(path,body)=>{const r=await fetch('/api/'+path,{method:'POST',headers:{'Content-Type':'application/json','X-Homeboard-Session':token},body:JSON.stringify(body)});const j=await r.json();if(!r.ok){const e=new Error(j.error||'');e.field=j.field;e.status=r.status;throw e;}return j;};
  window.draw=()=>{disposers.forEach(f=>f());disposers=[];const box=document.querySelector('#editor');box.replaceChildren();
   PhoneVideos.render(box,{state:{tvId:'living',tv:window.targetName||'Living room TV',appId:window.appId},el,button,note:(p,s)=>p.append(el('p',s,'muted')),field,t,api,announce:s=>announced.push(s),disposers,session:()=>token});};
  draw();
 });
 const text=()=>page.locator('#editor').innerText();
 await page.getByText('Up to 2.1 GB fits on this device right now',{exact:false}).waitFor();

 // Stream a video from this phone (the app serves it): the card appears only when the TV reports its app, and its intent link names that
 // package, so no other app can receive the session it carries.
 assert.equal(await page.locator('.video-stream').count(),0,'no app known: no stream card');
 if(label==='webkit'){await page.evaluate(()=>{window.appId='net.biohack.homeboard.debug';draw();});assert.equal(await page.locator('.video-stream').count(),0,'non-Android browsers do not offer the Android app');}
 await page.evaluate(()=>{Object.defineProperty(navigator,'userAgent',{value:'Mozilla/5.0 (Linux; Android 14)',configurable:true});window.appId='net.biohack.homeboard.debug';draw();});
 await page.getByRole('heading',{name:'Stream a video from this phone'}).waitFor();
 const link=await page.locator('.video-stream').getAttribute('data-link');
 assert(link.startsWith('intent://stream?tv=http%3A%2F%2F'),link);assert(link.includes('&token='+encodeURIComponent('fixture'))||/&token=[^&]+&/.test(link),link);assert(link.includes('&tvId=living'),link);assert(link.endsWith(';package=net.biohack.homeboard.debug;end'),link);
 await page.getByRole('button',{name:'Open Homeboard to choose a video'}).waitFor();
 await page.evaluate(()=>{window.appId=undefined;draw();});
 // A link that is not a video says why; a good one hands off to the TV.
 await page.getByLabel('Video address').fill('magnet:?xt=urn:btih:abc');await page.getByRole('button',{name:'Play link'}).click();
 await page.getByText('That is not a video address',{exact:false}).waitFor();assert.equal(tv.played.length,0);
 await page.getByLabel('Video address').fill(' https://example.invalid/clip.mkv ');await page.getByRole('button',{name:'Play link'}).click();
 await page.getByText('Send another link or video whenever you like',{exact:false}).waitFor();assert.equal(tv.played[0],'https://example.invalid/clip.mkv');
 // Decision 2 reversed: the session stays, the page shows what plays and controls it, and the cards stay ready.
 await page.getByRole('heading',{name:'Playing on Living room TV'}).waitFor();assert.match(await text(),/0:12 of 1:00/);
 await page.getByRole('button',{name:'Pause'}).click();await page.getByRole('heading',{name:'Paused on Living room TV'}).waitFor();assert.equal(tv.now.playing,false);
 await page.getByRole('button',{name:'Play',exact:true}).click();await page.getByRole('heading',{name:'Playing on Living room TV'}).waitFor();
 assert(await page.getByRole('button',{name:'Choose a video',exact:true}).isVisible(),'sending stays available while the TV plays');
 await page.screenshot({path:out+'/'+label+'-link-playing.png',fullPage:true});

 // A new session; a file goes in 8 MiB slices, one drops, Continue sending picks up where the TV is.
 await page.evaluate(()=>{token='token';PhoneVideos.jobs.clear();draw();});
 await page.getByText('Up to 2.1 GB',{exact:false}).waitFor();
 await page.screenshot({path:out+'/'+label+'-empty.png',fullPage:true});
 await page.locator('input[type=file]').setInputFiles({name:'holiday-krabi-2026.mp4',mimeType:'video/mp4',buffer:file});
 await page.getByText('Fits on this device',{exact:false}).waitFor();await page.screenshot({path:out+'/'+label+'-chosen.png',fullPage:true});
 tv.puts=0;tv.dropAt=2;
 await page.getByRole('button',{name:'Send and play'}).click();
 await page.getByRole('button',{name:'Continue sending'}).waitFor();tv.dropAt=0;
 assert.match(await text(),/Sending paused/);assert.match(await text(),/received part is kept/);
 await page.screenshot({path:out+'/'+label+'-paused.png',fullPage:true});
 await page.getByRole('button',{name:'Continue sending'}).click();
 await page.getByText('Sent holiday-krabi-2026.mp4. This device keeps it for 24 hours',{exact:false}).waitFor();
 await page.getByRole('heading',{name:'Playing on Living room TV'}).waitFor();
 const sent=tv.played.at(-1);assert.equal(sent.name,'holiday-krabi-2026.mp4');assert(Buffer.compare(sent.data,file)===0,'the TV has exactly the file');
 assert(await page.evaluate(()=>announced.some(a=>/100 percent sent|75 percent sent|50 percent sent/.test(a))),'progress announced in steps');
 await page.screenshot({path:out+'/'+label+'-file-playing.png',fullPage:true});

 // Too big: the figure, before any byte.
 tv.maxBytes=10*1024*1024;await page.evaluate(()=>{token='token';PhoneVideos.jobs.clear();draw();});
 await page.getByText('Up to 10 MB',{exact:false}).waitFor();
 await page.locator('input[type=file]').setInputFiles({name:'the-long-film-1080p.mkv',mimeType:'video/x-matroska',buffer:file});
 await page.getByText('so it can’t be copied there',{exact:false}).waitFor();
 assert.equal(await page.getByRole('button',{name:'Send and play'}).count(),0);
 await page.screenshot({path:out+'/'+label+'-too-big.png',fullPage:true});

 // The TV closes the session mid-way: the page explains, then continues after reconnecting.
 tv.maxBytes=2_100_000_000;tv.uploads.clear();await page.evaluate(()=>{token='token';PhoneVideos.jobs.clear();draw();});
 await page.getByText('Up to 2.1 GB',{exact:false}).waitFor();
 await page.locator('input[type=file]').setInputFiles({name:'clip.mp4',mimeType:'video/mp4',buffer:file});
 tv.puts=0;tv.expireAt=2;
 await page.getByRole('button',{name:'Send and play'}).click();
 await page.getByRole('heading',{name:'Connection ended'}).waitFor();
 await page.evaluate(()=>{token='';draw();});
 assert(await page.getByRole('button',{name:'Continue sending (waiting for device)'}).isDisabled());
 await page.screenshot({path:out+'/'+label+'-closed.png',fullPage:true});
 tv.expired=false;tv.expireAt=0;await page.evaluate(()=>{token='token';draw();});
 await page.getByRole('button',{name:'Continue sending'}).click();
 await page.getByText('Sent clip.mp4.',{exact:false}).waitFor();assert(Buffer.compare(tv.played.at(-1).data,file)===0);
 await page.getByRole('button',{name:'Stop playback'}).click();await page.getByRole('heading',{name:/on Living room TV/}).waitFor({state:'hidden'});assert.equal(tv.now,null);

 // The tablet uses the same three entry points and names the selected destination.
 await page.evaluate(()=>{window.targetName='Kitchen tablet';window.appId='net.biohack.homeboard.debug';PhoneVideos.jobs.clear();draw();});
 await page.getByRole('heading',{name:'Stream a video from this phone'}).waitFor();
 assert((await page.locator('.video-stream').getAttribute('data-link')).includes('Kitchen%20tablet'));
 await page.getByLabel('Video address').fill('https://example.invalid/tablet.mkv');
 await page.getByRole('button',{name:'Play link'}).click();
 await page.getByRole('heading',{name:'Playing on Kitchen tablet'}).waitFor();
 assert(await page.getByRole('button',{name:'Choose a video',exact:true}).isVisible());
 await page.evaluate(()=>{window.targetName='Living room TV';window.appId=undefined;});
 // Thai and 320 px.
 await page.evaluate(()=>{lang='th';token='token';PhoneVideos.jobs.clear();draw();});
 await page.getByText('ส่งวิดีโอจากโทรศัพท์เครื่องนี้').waitFor();
 await page.screenshot({path:out+'/'+label+'-th.png',fullPage:true});
 await page.setViewportSize({width:320,height:640});await page.evaluate(()=>{lang='en';draw();});
 await page.locator('input[type=file]').setInputFiles({name:'holiday-krabi-2026-family-edit-final-final.mp4',mimeType:'video/mp4',buffer:file.subarray(0,1024)});
 await page.getByText('Fits on this device',{exact:false}).waitFor();
 assert(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),'no horizontal overflow at 320 px');
 await page.screenshot({path:out+'/'+label+'-320.png',fullPage:true});
 assert.deepEqual(errors,[]);await browser.close();
 console.log(label+': link errors, now playing with pause, play and stop, a send after a play, sliced send with a dropped slice and Continue, too big, session closed and resumed, Thai and 320 px passed');
}
server.closeAllConnections();server.close();})().catch(e=>{console.error(e);server.closeAllConnections();server.close();process.exitCode=1;});
