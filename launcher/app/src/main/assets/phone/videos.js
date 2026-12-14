'use strict';
// Play on the TV (docs/plans/2026-12-11-play-from-phone.md): a link (Phase 0) or a file sent in resumable slices
// (layer 1). The chosen file and its progress live here, outside the dashboard draft, so a reconnect can continue it.
// Playing no longer ends the session (Decision 2 reversed, Will: "disconnected after playing once"): the page shows what
// the TV plays, with pause, play and stop, and the cards stay ready for the next video.
window.PhoneVideos={SLICE:8*1024*1024,jobs:new Map(),render(parent,c){
 const {state,el,button,note,field,t,api,announce,session,disposers}=c,PV=this;
 let job=PV.jobs.get(state.tvId);if(!job){job={url:'',file:null,phase:'empty',offset:0,maxBytes:null,id:'',error:'',sent:'',now:null};PV.jobs.set(state.tvId,job);}
 let closed=false,pollTimer=0;disposers.push(()=>{closed=true;clearTimeout(pollTimer);});
 const size=b=>b>=1e9?t('pvGB',{n:(b/1e9).toFixed(1)}):t('pvMB',{n:Math.max(1,Math.round(b/1e6))});
 const percent=()=>job.file?Math.floor(job.offset*100/job.file.size):0;
 const status=el('p');status.setAttribute('role','status');status.className='video-status';
 const draw=()=>{if(!closed){parent.replaceChildren();view();}};job.draw=draw;
 const fail=e=>t(e.field)!==e.field?t(e.field):(e.message&&e.status?e.message:t('pvError'));

 const nowBox=el('section','', 'video-now');nowBox.setAttribute('aria-live','polite');
 const clock=ms=>{const s=Math.floor(Math.max(0,ms)/1000),h=Math.floor(s/3600),m=Math.floor(s%3600/60),r=String(s%60).padStart(2,'0');return h?h+':'+String(m).padStart(2,'0')+':'+r:m+':'+r;};
 function view(){
  if(!session()){const off=el('p',t('pvDisconnected',{tv:state.tv}),'video-error');off.setAttribute('role','status');parent.append(off);}
  parent.append(nowBox);paintNow();streamCard();
  if(job.phase!=='sending'&&job.phase!=='paused'&&job.phase!=='closed')linkCard();
  fileCard();parent.append(status);status.textContent=job.error;
 }
 /* Stream a video from this phone (docs/plans/2026-12-13-stream-from-phone.md): on Android, open the Homeboard app with this TV's address
    and this page's session in an explicit-package intent, so no other app can receive the session. The app serves the file; the phone can sleep. */
 function streamCard(){
  if(!/Android/i.test(navigator.userAgent)||!state.appId||!session())return;
  const link='intent://stream?tv='+encodeURIComponent(location.origin)+'&token='+encodeURIComponent(session())+'&name='+encodeURIComponent(state.tv)+'&tvId='+encodeURIComponent(state.tvId)+'#Intent;scheme=homeboard;package='+String(state.appId).replace(/[^A-Za-z0-9_.]/g,'')+';end';
  const box=el('section','', 'video-stream');box.dataset.link=link;box.append(el('h3',t('pvStreamTitle')),el('p',t('pvStreamHint'),'muted'),button(t('pvStreamOpen'),()=>{location.href=link;},'primary'),el('p',t('pvStreamNeed'),'muted'));parent.append(box);
 }
 // What the TV plays, read every 2 s while this page is open; reading does not count as activity on the TV.
 function paintNow(){
  nowBox.replaceChildren();const n=job.now;nowBox.hidden=!(n&&n.active);if(nowBox.hidden)return;
  nowBox.append(el('h3',t(n.playing?'pvNowPlaying':'pvNowPaused',{tv:state.tv})),el('p',n.title,'video-name'));
  const bar=el('progress');bar.max=Math.max(1,n.lengthMs);bar.value=Math.min(n.positionMs,bar.max);
  const at=n.lengthMs?t('pvTime',{at:clock(n.positionMs),length:clock(n.lengthMs)}):clock(n.positionMs);
  bar.setAttribute('aria-valuetext',at);nowBox.append(bar,el('p',at,'muted'));
  const row=el('div','', 'actions');
  row.append(button(t(n.playing?'pvPause':'pvPlay'),()=>control(n.playing?'pause':'play'),'primary'),button(t('pvStopTv'),()=>control('stop')));
  nowBox.append(row);
 }
 async function control(action){try{job.now=await api('video-control',{action});}catch(e){job.error=fail(e);status.textContent=job.error;}if(!closed)paintNow();}
 let polling=false;
 async function poll(){
  clearTimeout(pollTimer);if(closed||!session()||polling)return;polling=true;
  try{job.now=await api('video-status',{});if(!closed)paintNow();}
  catch(e){if(e.status===403){polling=false;job.now=null;draw();return;}}
  polling=false;if(!closed)pollTimer=setTimeout(poll,2000);
 }
 function linkCard(){
  const box=el('section');box.append(el('h3',t('pvLinkTitle')));
  const url=field(box,t('pvLinkField'),job.url,v=>job.url=v,'url',{maxLength:2048,placeholder:'https://…',autocomplete:'off'});
  note(box,t('pvLinkHint'));
  const go=button(t('pvLinkPlay'),async()=>{job.error='';status.textContent='';
   try{await api('video-play',{url:url.value});job.url='';job.error='';status.textContent=t('pvLinkStarted',{tv:state.tv});url.value='';poll();}
   catch(e){job.error=fail(e);status.textContent=job.error;url.focus();}},'primary');
  url.addEventListener('keydown',e=>{if(e.key==='Enter'){e.preventDefault();go.click();}});
  box.append(go);parent.append(box);
 }
 function fileCard(){
  const box=el('section');parent.append(box);
  const input=el('input');input.type='file';input.accept='video/*,audio/*';input.hidden=true;input.setAttribute('aria-hidden','true');
  input.addEventListener('change',()=>{const f=input.files&&input.files[0];if(!f)return;job.file=f;job.offset=0;job.id='';job.error='';job.phase='chosen';draw();});
  const choose=label=>{const b=button(label,()=>input.click(),job.phase==='empty'?'primary':'quiet');return b;};
  if(job.phase==='sending'){box.append(el('h3',t('pvSending',{tv:state.tv})));fileRow(box);progress(box);
   note(box,t('pvPlaysWhenArrived'));box.append(button(t('pvCancel'),cancel));keepOpen(box);return;}
  if(job.phase==='paused'){box.append(el('h3',t('pvPausedTitle')));fileRow(box);progress(box,true);
   note(box,t('pvPausedWhy'));box.append(button(t('pvContinue'),send,'primary'),button(t('pvCancelDelete'),cancel));note(box,t('pvKeepsPart'));return;}
  if(job.phase==='closed'){box.append(el('h3',t('pvClosedTitle')));note(box,t('pvClosed',{percent:percent(),name:job.file.name}));progress(box,true);
   const steps=el('ol','', 'muted');for(const k of ['pvClosedStep1','pvClosedStep2','pvClosedStep3'])steps.append(el('li',t(k)));box.append(steps);
   const again=button(session()?t('pvContinue'):t('pvWaitingTv'),send,'primary');again.disabled=!session();box.append(again);return;}
  box.append(el('h3',t('pvFileTitle')),input);
  if(job.phase==='empty'||!job.file){
   if(job.sent)box.append(el('p',t('pvSentKept',{name:job.sent}),'video-ok'));
   note(box,job.maxBytes==null?t('pvFitsUnknown'):t('pvFits',{size:size(job.maxBytes)}));box.append(choose(t('pvChoose')));return;}
  fileRow(box);
  const fits=job.maxBytes==null||job.file.size<=job.maxBytes;
  if(!fits){const err=el('p',t('pvTooBig',{size:size(job.file.size),tv:state.tv,free:size(job.maxBytes)}),'video-error');err.setAttribute('role','alert');box.append(err,choose(t('pvChooseOther')));return;}
  if(job.maxBytes!=null)box.append(el('p',t('pvFitsOk',{size:size(job.maxBytes)}),'video-ok'));
  box.append(button(t('pvSendPlay'),send,'primary'),choose(t('pvChooseAnother')));keepOpen(box);
 }
 function fileRow(box){const row=el('div',undefined,'video-file');row.append(el('span','▶','video-thumb'));const copy=el('div');copy.append(el('strong',job.file.name,'video-name'),el('span',size(job.file.size),'muted'));row.append(copy);box.append(row);}
 function keepOpen(box){box.append(el('p',t('pvKeepOpen'),'video-note'));}
 function progress(box,paused){
  const bar=el('progress');bar.max=100;bar.value=percent();bar.setAttribute('aria-valuetext',t('pvAnnounce',{percent:percent()}));
  const line=el('p');line.append(el('strong',percent()+'%','video-percent'),document.createTextNode(' '));
  const detail=el('span',paused?t('pvPaused',{percent:percent()}):'', 'muted');line.append(detail);box.append(bar,line);
  job.paint=()=>{bar.value=percent();bar.setAttribute('aria-valuetext',t('pvAnnounce',{percent:percent()}));line.firstChild.textContent=percent()+'%';
   if(!paused&&job.rate)detail.textContent=t('pvProgress',{sent:size(job.offset),size:size(job.file.size),rate:size(job.rate),left:remaining()});};
  job.paint();
 }
 function remaining(){const s=Math.ceil((job.file.size-job.offset)/Math.max(1,job.rate));return s>=60?t('pvMin',{n:Math.round(s/60)}):t('pvSec',{n:Math.max(1,s)});}
 function slice(offset){return new Promise((resolve,reject)=>{
  const end=Math.min(job.file.size,offset+PV.SLICE),xhr=new XMLHttpRequest(),began=performance.now();
  xhr.open('PUT','/api/video-upload/'+encodeURIComponent(job.id));xhr.timeout=120000;
  xhr.setRequestHeader('Content-Type','application/octet-stream');xhr.setRequestHeader('X-Homeboard-Session',session());
  xhr.setRequestHeader('Content-Range','bytes '+offset+'-'+(end-1)+'/'+job.file.size);
  xhr.upload.onprogress=e=>{job.offset=offset+e.loaded;const secs=(performance.now()-began)/1000;if(secs>0.5)job.rate=e.loaded/secs;job.paint?.();};
  xhr.onload=()=>{let body={};try{body=JSON.parse(xhr.responseText);}catch(_){}
   if(xhr.status===200)resolve(body);else reject(Object.assign(new Error(body.error||''),{status:xhr.status,field:body.field,offset:body.offset}));};
  xhr.onerror=xhr.ontimeout=()=>reject(Object.assign(new Error(''),{status:0}));
  job.xhr=xhr;xhr.send(job.file.slice(offset,end));});}
 async function send(){
  job.error='';const run={};job.run=run;
  try{
   const start=await api('video-upload/start',{name:job.file.name,size:job.file.size,type:job.file.type||'',lastModified:job.file.lastModified||0});
   job.maxBytes=start.maxBytes;if(!start.fits){job.phase='chosen';job.draw();return;}
   job.id=start.uploadId;job.offset=start.offset;job.phase='sending';job.rate=0;job.draw();
   let complete=start.complete,step=25;
   while(!complete){
    if(job.run!==run)return;
    try{const r=await slice(job.offset);job.offset=r.offset;complete=r.complete;}
    catch(e){if(e.status===409&&e.field==='videoOffset'){job.offset=e.offset;continue;}throw e;}
    if(percent()>=step){announce(t('pvAnnounce',{percent:percent()}));step=Math.floor(percent()/25)*25+25;}
   }
   if(job.run!==run)return;
   await api('video-play',{uploadId:job.id});job.sent=job.file.name;job.file=null;job.phase='empty';job.maxBytes=null;job.draw();space();poll();
  }catch(e){
   if(job.run!==run)return;
   if(e.status===403){job.phase='closed';}
   else if(e.status===404){job.phase='chosen';job.offset=0;job.error=t('pvGone');}
   else if(e.status===409&&e.field==='videoBusy'){job.phase='chosen';job.error=t('pvBusy');}
   else if(job.phase==='sending'||e.status===0||e.status>=500){job.phase='paused';}
   else job.error=fail(e);
   job.draw();
  }
 }
 async function cancel(){const id=job.id;job.run=null;job.xhr?.abort();try{if(id)await api('video-upload/cancel',{uploadId:id});}catch(_){}
  Object.assign(job,{file:null,phase:'empty',offset:0,maxBytes:null,id:'',error:'',sent:'',rate:0});space();}
 async function space(){try{const r=await api('video-upload/space',{});job.maxBytes=r.maxBytes;}catch(_){}draw();}
 if(job.phase==='closed'&&session())job.phase='paused';
 view();if(job.maxBytes==null&&session())space();poll();
}};
