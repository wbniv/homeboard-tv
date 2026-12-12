/* A fake TV for the live phone editor (docs/plans/2026-12-12-live-sync-multi-client.md): operations, a held event
   request, per-device undo and history, built on the page's own PhoneModel so the phone and the fake agree on paths.
   The Java side has its own tests (PhoneLiveSyncTest). Knobs for the browser check: busyNext (Undo and Redo answered "busy" this many times), refuseNext, dropNext (answers to replace with 503 after the change was committed: the phone cannot tell it applied), calls. */
global.window=global.window||{};
require('../launcher/app/src/main/assets/phone/model.js');
const M=window.PhoneModel,http=require('http'),fs=require('fs'),path=require('path');
const initial=require('./phone-fixture.cjs');
const root=path.join(__dirname,'../launcher/app/src/main/assets/phone');

function createTV({hold=1500}={}){
  const tv={state:{...structuredClone(initial),tvId:'live-tv',instances:{'widget:rain':1}},events:[],history:[],redo:[],operations:new Map(),clients:new Map(),extra:{},
    refuseNext:null,dropNext:0,busyNext:0,calls:{state:0,ops:0,events:0},waiters:[],served:new Map(),servedWaiters:[]};
  /** A new TV for the next scenario: its state, no history, no paired phones. */
  tv.reset=next=>{tv.state=next;tv.events.length=0;tv.history.length=0;tv.redo.length=0;tv.operations.clear();tv.clients.clear();tv.served.clear();tv.refuseNext=null;tv.dropNext=0;tv.busyNext=0;};
  const wake=()=>{for(const w of tv.waiters.splice(0))w();};
  function commit(kind,who,label,operation,ops){tv.state.revision++;tv.events.push({revision:tv.state.revision,kind,who,label,operation,ops,at:Date.now()});if(tv.events.length>200)tv.events.shift();wake();}
  /** A change made on the TV itself: nobody gets operations, everybody reloads. */
  tv.tvChange=fn=>{fn(tv.state.draft);tv.state.revision++;tv.events.push({revision:tv.state.revision,kind:'tv',who:'TV',label:'Changed on the TV',at:Date.now()});wake();};
  const get=(draft,p)=>{let n=p[0]==='widgets'?draft.widgets.find(w=>w.key===p[1]):draft[p[0]];for(const k of p.slice(p[0]==='widgets'?2:1))n=Array.isArray(n)?n.find(r=>r&&r.id===k):n?.[k];return n;};
  function applyChecked(ops,checked){
    const inverse=[],applied=[],skipped=[];
    for(const op of ops){
      const before=get(tv.state.draft,op.path),existed=before!==undefined;
      if(checked&&(op.expect!==undefined||op.expectAbsent)&&!(op.expectAbsent?!existed:existed&&M.same(before,op.expect))){skipped.push(op.path.join('/'));continue;}
      tv.state.draft=M.applyOps(tv.state.draft,[op]);
      inverse.unshift({op:existed?'set':'remove',path:op.path,...(existed?{value:structuredClone(before)}:{}),...(op.op==='set'?{expect:op.value}:{expectAbsent:true})});
      applied.push({op:op.op,path:op.path,...(op.op==='set'?{value:op.value}:{})});
    }
    return {inverse,applied,skipped};
  }
  const state_ref=()=>tv.state.draft;
  tv.handle=async(req,res,url,body,token)=>{
    const who=tv.clients.get(token)||'';
    switch(url){
      case '/api/pair':{if(body.tvId&&body.tvId!==tv.state.tvId){res.writeHead(422).end(JSON.stringify({field:'tvId',error:'This shortcut belongs to another TV.'}));return null;}const n=tv.clients.size,name=['Pixel','Tablet','Phone C'][n]||'Phone '+n;tv.clients.set('t'+n,name);return {token:'t'+n,code:'123456',tv:tv.state.tv};}
      case '/api/status':return {status:'approved',remaining:800000,revision:tv.state.revision,tvId:tv.state.tvId,who};
      case '/api/state':tv.calls.state++;return tv.state;
      case '/api/icon':case '/api/touch':case '/api/stop':return {ok:true};
      case '/api/lookup':return {places:[{name:'Bangkok',latitude:13.75,longitude:100.5}]};
      case '/api/podcast-preview':return {token:'preview',title:'Phone feed',url:body.url,count:1,episodes:['Latest episode']};
      case '/api/podcast-subscribe':return {subscribed:true,title:'Phone feed',url:'https://example.com/feed'};
      case '/api/ops':{
        tv.calls.ops++;
        if(tv.refuseNext){const r=tv.refuseNext;tv.refuseNext=null;res.writeHead(422).end(JSON.stringify({field:r.field||'gone',error:r.error||'That item is no longer on the TV'}));return null;}
        const duplicate=tv.operations.get(body.operation);
        if(!duplicate){
          // What the real TV's validation refuses that the fake would otherwise let through: a widget without an appearance.
          const preview=body.ops.reduce((d,op)=>M.applyOps(d,[op]),state_ref());
          const bare=preview.widgets.find(w=>!w.appearance||typeof w.appearance!=='object');
          if(bare){res.writeHead(422).end(JSON.stringify({field:'appearance',error:'No value for appearance'}));return null;}
        }
        if(!duplicate){const {inverse,applied}=applyChecked(body.ops,false);commit('ops',who,body.label,body.operation,applied);tv.history.push({who,label:body.label,inverse,at:Date.now()});tv.redo=tv.redo.filter(e=>e.who!==who);tv.operations.set(body.operation,tv.state.revision);}
        if(tv.dropNext>0){tv.dropNext--;res.writeHead(503).end(JSON.stringify({error:'TV unavailable or busy; keep your draft and retry'}));return null;}
        return {revision:tv.operations.get(body.operation),changed:!duplicate,duplicate:!!duplicate,who,label:body.label,kind:'ops'};
      }
      case '/api/live-undo':case '/api/live-redo':{
        if(tv.busyNext>0){tv.busyNext--;res.writeHead(422).end(JSON.stringify({field:'busy',error:'Finish the current TV action first, then retry.'}));return null;}
        const redo=url.endsWith('redo'),list=redo?tv.redo:tv.history;
        let at=-1;for(let i=list.length-1;i>=0;i--)if(list[i].who===who){at=i;break;}
        if(at<0){res.writeHead(422).end(JSON.stringify({field:redo?'redo':'undo',error:'Nothing to '+(redo?'redo':'undo')}));return null;}
        const entry=list.splice(at,1)[0],{inverse,applied,skipped}=applyChecked(entry.inverse,true);
        if(!applied.length){res.writeHead(422).end(JSON.stringify({field:redo?'redo':'undo',error:'Nothing left to undo: it was changed since'}));return null;}
        commit(redo?'redo':'undo',who,(redo?'Redo: ':'Undo: ')+entry.label,body.operation,applied);
        (redo?tv.history:tv.redo).push({who,label:entry.label,inverse,at:Date.now()});
        return {revision:tv.state.revision,changed:true,who,label:(redo?'Redo: ':'Undo: ')+entry.label,applied,skipped,kind:redo?'redo':'undo'};
      }
      case '/api/live-history':return {undo:[...tv.history].reverse(),redo:[...tv.redo].reverse()};
      case '/api/events':{
        tv.calls.events++;
        const since=body.since,deadline=Date.now()+Math.min(hold,body.wait||hold);
        while(tv.state.revision<=since&&Date.now()<deadline)await new Promise(r=>{const t=setTimeout(r,deadline-Date.now());tv.waiters.push(()=>{clearTimeout(t);r();});});
        const after=tv.events.filter(e=>e.revision>since),whole=after.length===tv.state.revision-since&&after.every((e,i)=>e.revision===since+1+i);
        const reply=tv.state.revision<=since?{events:[],revision:tv.state.revision,snapshot:false}:whole?{events:after,revision:tv.state.revision,snapshot:false}:{events:[],revision:tv.state.revision,snapshot:true};
        if(process.env.TV_DEBUG)console.log('events since',since,'->',JSON.stringify({rev:reply.revision,snap:reply.snapshot,kinds:reply.events.map(e=>e.kind+e.revision)}));
        res.on('finish',()=>{tv.served.set(token,Math.max(tv.served.get(token)||0,reply.revision));for(const w of tv.servedWaiters.splice(0))w();});
        return reply;
      }
    }
    res.writeHead(404);return null;
  };
  /** Resolves when {@code test()} holds, rechecked at every commit. */
  tv.until=async(test,limit=8000)=>{
    const stop=Date.now()+limit;   // a failure guard, never the way a wait succeeds
    while(!test()){
      if(Date.now()>stop)throw new Error('The TV did not reach the expected state: '+test);
      await new Promise(r=>{const t=setTimeout(r,Math.max(1,stop-Date.now()));tv.waiters.push(()=>{clearTimeout(t);r();});});
    }
  };
  /** Resolves once this device's event request has been answered up to {@code revision}: the signal that it has been told. */
  tv.told=async(token,revision,limit=8000)=>{
    const stop=Date.now()+limit;   // a failure guard, never the way a wait succeeds
    const told=()=>token==='*'?Math.max(0,...tv.served.values()):tv.served.get(token)||0;   // '*': whichever device paired last, for pages that reload
    while(told()<revision){
      if(Date.now()>stop)throw new Error('Device '+token+' was not told about revision '+revision+' (told up to '+told()+')');
      await new Promise(r=>{const t=setTimeout(r,Math.max(1,stop-Date.now()));tv.servedWaiters.push(()=>{clearTimeout(t);r();});});
    }
  };
  tv.server=http.createServer(async(req,res)=>{
    if(req.method==='GET'){const p=new URL(req.url,'http://x').pathname,file=p==='/'?'index.html':p.slice(1);
      if(!/^[a-z.]+$/.test(file)||!fs.existsSync(root+'/'+file)){res.writeHead(404).end();return;}
      res.setHeader('Content-Type',file.endsWith('.html')?'text/html':file.endsWith('.js')?'text/javascript':'text/css');res.end(fs.readFileSync(root+'/'+file));return;}
    let data='';for await(const c of req)data+=c;res.setHeader('Content-Type','application/json');
    const result=await tv.handle(req,res,req.url,JSON.parse(data||'{}'),req.headers['x-homeboard-session']||'');
    if(result!==null&&!res.writableEnded)res.end(JSON.stringify(result));
    else if(!res.writableEnded&&!res.headersSent&&!req.socket.destroyed)res.end('{}');
  });
  tv.listen=()=>new Promise(r=>tv.server.listen(0,'127.0.0.1',()=>r('http://127.0.0.1:'+tv.server.address().port)));
  return tv;
}
/** Shared by the browser checks: where Playwright lives, and Chrome on the host (no WebKit there; the container has both). */
const ROOT=process.env.ROOT||'/workspace',CHROME=process.env.CHROME;
const playwright=()=>require(ROOT+'/artifacts/phone-browser/node_modules/playwright');
const launch=engine=>engine.launch(CHROME&&engine===playwright().chromium?{executablePath:CHROME}:{});
const only=list=>list.filter(([engine])=>!CHROME||engine===playwright().chromium);
module.exports={createTV,ROOT,CHROME,playwright,launch,only};
