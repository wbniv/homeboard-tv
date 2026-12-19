'use strict';
(() => {
  const M=window.PhoneModel,$=id=>document.getElementById(id);
  let language=navigator.language.startsWith('th')?'th':'en',state=null,draft=null,token='',invitation=location.hash.slice(1),connected=false;
  let route={name:'overview'},pollTimer=0,lastTouch=0,lookups=0,sessionEnded=false,fromApp=false;
  /* Opened by the Homeboard app for a paired TV (docs/plans/2026-12-19-prefer-homeboard-pairing.md, part 4): the session comes in the fragment.
     It is kept in memory only; the replaceState below clears it from the address bar and the history. */
  if(invitation.startsWith('session=')){token=invitation.slice(8).replace(/[^A-Za-z0-9_-]/g,'');invitation='';fromApp=token!=='';}
  let reorderUndo=null,disposers=[],expiry=0,iconCache=new Map();
  let touchEdit=null,touchEditBase=null;
  /* Live changes (docs/plans/2026-12-12-live-sync-multi-client.md): state.draft is what the TV holds as far as this page knows;
     draft is that plus edits not sent yet. Every edit is sent on its own as path operations, and what other devices and the TV
     change arrives through /api/events. status: saved | saving | waiting (invalid or TV busy) | offline | reverted. */
  const live={resync:false,resyncTimer:0,ids:new Set(),status:'saved',timer:0,sending:false,retry:null,failures:0,run:0,me:'',canUndo:false,canRedo:false,mine:new Map(),stale:false};
  const sleep=ms=>new Promise(resolve=>setTimeout(resolve,ms));
  const scrolls=new Map(),queries=new Map();
  let shortcutTV=new URLSearchParams(location.search).get('tv')||'',shortcutLabel=new URLSearchParams(location.search).get('name')||'';
  const entryURL=()=>location.pathname+location.search;
  history.replaceState({route},'',entryURL());
  const t=(key,values={})=>(PhoneStrings[language][key]??PhoneStrings.en[key]??key).replace(/\{(\w+)\}/g,(_,name)=>String(values[name]??''));
  function el(tag,text,cls){const node=document.createElement(tag);if(text!==undefined)node.textContent=text;if(cls)node.className=cls;return node;}
  function button(label,action,cls){const node=el('button',label,cls);node.type='button';node.onclick=()=>Promise.resolve().then(action).catch(showError);return node;}
  function note(parent,text){parent.append(el('p',text,'muted'));}
  function section(parent,title){const node=el('section');if(title)node.append(el('h2',title));parent.append(node);return node;}
  function details(parent,label,open=false){const node=el('details');node.open=open;node.append(el('summary',label));parent.append(node);return node;}
  function announce(text){$('announcement').textContent='';requestAnimationFrame(()=>$('announcement').textContent=text);}
  function message(text,kind='info',action){const region=$('message');region.replaceChildren();region.className=kind;if(text)region.append(el('p',text));if(action)region.append(button(action.label,action.run));}
  function uid(){const data=new Uint8Array(24);crypto.getRandomValues(data);return [...data].map(x=>x.toString(16).padStart(2,'0')).join('');}
  async function api(path,body={},limit=15000){
    const controller=new AbortController(),timeout=setTimeout(()=>controller.abort(),limit);
    try{const r=await fetch('/api/'+path,{method:'POST',headers:{'Content-Type':'application/json','X-Homeboard-Session':token},body:JSON.stringify(body),signal:controller.signal});
      const result=await r.json();if(!r.ok){const e=new Error(result.error||'Request failed');e.field=result.field;e.status=r.status;throw e;}return result;
    }finally{clearTimeout(timeout);}
  }
  function showError(error){
    if(error.status===403){disconnect('expired');return;}
    if(error.field==='tvId'){message(t('shortcutWrongTV'),'warning');return;}
    if(error.field==='busy'){message(t('busy',{tv:tvName()}),'warning');return;}
    if(error.message==='noRoom'){message(t('noRoom'),'warning');return;}
    message(error.status===422?t('invalid'):t('failed',{tv:tvName()}),'warning');
    const more=details($('message'),t('errorHelp'));more.append(el('p',error.message));
  }
  const tvName=()=>state?.tv||t('yourTV');
  function touch(){if(connected&&Date.now()-lastTouch>60000){lastTouch=Date.now();api('touch').catch(()=>{});}}
  function changed(){touch();schedule();updateActions();}
  function routeKey(value=route){return value.name+':'+(value.key||'')+':'+(value.page||0);}
  function navigate(next,replace=false){if(state&&route.name==='widget'&&next.key!==route.key)PhoneGrocery.leave(state,draft);scrolls.set(routeKey(),window.scrollY);route=next;history[replace?'replaceState':'pushState']({route},'',entryURL());render();window.scrollTo(0,scrolls.get(routeKey())||0);}
  window.addEventListener('popstate',event=>{if(state)PhoneGrocery.leave(state,draft);scrolls.set(routeKey(),window.scrollY);route=event.state?.route||{name:'overview'};render();window.scrollTo(0,scrolls.get(routeKey())||0);});
  function back(){const w=currentWidget();if(route.name==='widget'&&w?.type==='grocery'&&PhoneGrocery.back(state,draft,w)){changed();render();return;}if(route.name==='widget'||route.name==='arrange'||route.name==='add'||route.name==='recommended')navigate({name:'overview'});else if(route.name==='apps'||route.name==='favoriteActions')navigate({name:'favorites'});else navigate({name:'overview'});}
  function currentWidget(){return route.key===M.HEADER&&draft?M.headerWidget(draft):draft?.widgets.find(w=>w.key===route.key);}
  const widgetType=w=>w.type==='android'?(w.presentation?.label||t('androidWidget')):w.type==='unsupported'?t('unsupportedWidget'):['temperature','spectrum','scope','notice','rain','calendar','air','favorites','world_clock','grocery','timer','podcast','trello'].includes(w.type)?t(w.type):w.type==='app'?t('appShortcut'):w.type;
  const appName=key=>state.apps.find(app=>app.key===key)?.name||t('unavailable');
  function locationName(w){const s=w.settings;if(w.type==='notice')return draft.noticeboards?.[s.boardId]?.title||'';if(w.type==='grocery')return draft.groceries?.[s.listId]?.title||'';if(w.type==='rain')return s.label|| (s.locationSource==='device'?t('automatic'):s.name||t('unnamed'));
    if(w.type==='grocery')return draft.groceries?.[s.listId]?.title||'';
    if(w.type==='world_clock')return s.title;
    if(w.type==='air')return s.source==='airbkk'?(state.stations.find(x=>x.id===s.station)?.name||t('station')):s['location-mode']==='auto'?t('automatic'):s['location-name']||t('unnamed');return '';}
  function title(w){let name=widgetType(w),where=locationName(w);if(where)name+=' · '+where;
    const duplicates=draft.widgets.filter(x=>x.type===w.type&&locationName(x)===where);if(!w.fixed&&duplicates.length>1)name+=' '+(duplicates.findIndex(x=>x.key===w.key)+1);return name;}
  function summary(w){const s=w.settings;if(w.type==='notice')return t('nMessages',{count:draft.noticeboards?.[s.boardId]?.notes.filter(n=>!n.archived).length||0});if(w.type==='grocery')return t('gCount',{count:draft.groceries?.[s.listId]?.items.length||0});if(w.type==='rain')return t('nextHours',{hours:s.hours})+' · '+t('followingDays',{days:s.days});
    if(w.type==='world_clock')return t('clockCount',{count:s.places.length})+' · '+PhoneClock.summary(s,t);
    if(w.type==='calendar')return t('holidays',{days:s.holidayLookaheadDays})+' · '+t(s.flowerWeeks);
    if(w.type==='air')return t(s.source==='airbkk'?'airbkk':'model')+' · '+t('trends');
    if(w.type==='favorites')return t('appsCount',{count:draft.favorites.length})+' · '+(w.height===1?t('bottomRow'):t('favorites'));return widgetType(w);}
  const icon=w=>w.appearance?.icon==='none'?'':({pin:'⌖',home:'⌂',cup:'☕',star:'★',list:'☷'}[w.appearance?.icon]||({scope:'∿',notice:'⌖',android:'▣',unsupported:'▣',rain:'☂',calendar:'▦',air:'∿',favorites:'★',grocery:'▤',podcast:'♫',timer:'⏱',trello:'▤',app:'▣'}[w.type]||'◷'));
  function field(parent,label,value,onEdit,type='text',limits={}){
    const wrap=el('label'),caption=el('span',label),input=el('input');input.type=type;input.setAttribute('aria-label',label);
    if(type==='checkbox'){input.checked=!!value;wrap.className='check';}else input.value=value??'';
    for(const [key,v]of Object.entries(limits))input[key]=v;
    input.addEventListener(type==='checkbox'?'change':'input',()=>{onEdit(type==='checkbox'?input.checked:type==='number'?input.valueAsNumber:input.value);changed();});
    wrap.append(caption,input);parent.append(wrap);return input;
  }
  function select(parent,label,value,choices,onEdit){const wrap=el('label'),input=el('select');input.setAttribute('aria-label',label);wrap.append(el('span',label));
    for(const [id,name]of choices){const option=el('option',name);option.value=id;option.selected=String(value)===String(id);input.append(option);}
    input.onchange=()=>{onEdit(input.value);changed();};wrap.append(input);parent.append(wrap);return input;
  }
  function choices(parent,label,current,values,onEdit){const group=el('fieldset',undefined,'segments');group.append(el('legend',label));
    for(const value of values){const control=button(String(value),()=>{onEdit(value);for(const b of group.querySelectorAll('button'))b.setAttribute('aria-pressed',String(b===control));changed();});control.setAttribute('aria-pressed',String(value===current));group.append(control);}parent.append(group);}
  function header(){const root=$('heading');root.replaceChildren();if(state&&route.name!=='overview')root.append(button('‹ '+t('back'),back,'back'));
    const name=route.name==='overview'?t('overview'):route.name==='play'?t('pvTitle'):route.name==='widget'&&currentWidget()?title(currentWidget()):t(route.name==='favoriteActions'?'favorites':route.name==='apps'?'addApps':route.name==='recommended'?'recommended':route.name==='add'?'add':route.name==='arrange'?'arrange':route.name==='favorites'?'favorites':route.name==='shortcut'?'addTVIcon':route.name==='providers'?'providers':route.name==='history'?'liveHistoryTitle':'overview');root.append(el('h1',route.name==='add'&&route.page!==undefined?name+' · '+t('page',{page:route.page+1}):name));
    const target=$('target');target.replaceChildren();if(!state)return;
    const menu=details(target,state.tv);menu.className='target-menu';
    menu.append(button(t('providers'),()=>navigate({name:'providers'})),button(t("addTVIcon"),()=>navigate({name:"shortcut"})),button(t('changeTV'),()=>message(t('changeTVHelp'))),button(t('help'),()=>message(t('helpText'))),button(t('done'),finish));
  }
  function diagram(parent,{arrange=false,page=0}={}){
    const grid=el('div',undefined,'dashboard-diagram'+(arrange?' arranging':''));grid.style.setProperty('--columns',draft.columns);grid.style.setProperty('--rows',draft.rows);grid.setAttribute('aria-label',t('page',{page:page+1}));parent.append(grid);
    for(const w of draft.widgets.filter(x=>x.page===page)){
      const tile=el('div',undefined,'dashboard-card '+w.type+(route.key===w.key?' selected':''));tile.dataset.widgetKey=w.key;const appearance=w.appearance||{};if(appearance.color||appearance.opacity!==undefined){const color=appearance.color||state.appearanceDefaults?.color||'#233141',alpha=(appearance.opacity??state.appearanceDefaults?.opacity??100)/100;tile.style.background=`rgba(${parseInt(color.slice(1,3),16)},${parseInt(color.slice(3,5),16)},${parseInt(color.slice(5,7),16)},${alpha})`;const luma=(parseInt(color.slice(1,3),16)*.2126+parseInt(color.slice(3,5),16)*.7152+parseInt(color.slice(5,7),16)*.0722)/255;tile.style.color=luma>.48?'#181a1c':'#edf3f8';}
      const paint=(position,valid=true)=>{tile.style.gridColumn=(position.column+1)+' / span '+position.width;tile.style.gridRow=(position.row+1)+' / span '+position.height;tile.classList.toggle('blocked',!valid);};paint(w);
      const edit=button(icon(w)+' '+widgetType(w),()=>navigate(arrange?{name:'arrange',key:w.key,page}:{name:w.type==='favorites'?'favorites':'widget',key:w.key}),'card-label');tile.append(edit);
      if(arrange&&route.key===w.key){
        const wire=(mode)=>{const handle=button(mode==='move'?'⠿':'↘',()=>{},'spatial-handle '+mode);handle.setAttribute('aria-label',t(mode==='move'?'dragCard':'resizeCard',{name:title(w)}));tile.append(handle);
          disposers.push(PhoneDrag.spatial(handle,grid,{initial:()=>M.clone(w),candidate:(original,dx,dy,rect)=>mode==='move'?{...original,column:original.column+Math.round(dx/(rect.width/draft.columns)),row:original.row+Math.round(dy/(rect.height/draft.rows))}:{...original,width:original.width+Math.round(dx/(rect.width/draft.columns)),height:original.height+Math.round(dy/(rect.height/draft.rows))},
            valid:candidate=>M.validPosition(draft,candidate),paint,commit:candidate=>{Object.assign(w,candidate);changed();render();announce(t(mode==='move'?'movedCard':'resizedCard'));},cancel:(original,active)=>{paint(original);if(active)announce(t('blocked'));}}));};wire('move');wire('resize');
      }
      grid.append(tile);
    }
    return grid;
  }
  function topBar(parent,locked=false){
    const box=section(parent,t('topBar')),w=M.headerWidget(draft);
    box.append(button('◷ '+title(w)+' · '+t('fixedSlot'),()=>navigate({name:'widget',key:M.HEADER}),'widget-row'));
    note(box,locked?t('fixedHelp'):summary(w));
  }
  function overview(parent){
    topBar(parent);
    const intro=section(parent,t('dashboard'));
    // Every page of the dashboard, stacked; a single page looks as before, with no caption (Will: "only shows 1 page").
    const pages=Math.max(1,...draft.widgets.map(w=>w.page+1));
    if(draft.touchLayout){
      note(intro,t('touchLayoutHelp'));
      for(const key of draft.touchLayout.order){const w=draft.widgets.find(w=>w.key===key);if(w)intro.append(button(icon(w)+' '+title(w)+' · '+t('page',{page:(draft.touchLayout.pages[key]||0)+1}),()=>navigate({name:w.type==='favorites'?'favorites':'widget',key:w.key}),'widget-row'));}
    } else {
    for(let page=0;page<pages;page++){
      if(pages>1){const head=el('div',undefined,'page-head'),add=button('+',()=>navigate({name:'add',page}),'page-add');add.setAttribute('aria-label',t('addToPage',{page:page+1}));head.append(el('h3',t('pageOf',{page:page+1,pages}),'diagram-page'),add);intro.append(head);}
      diagram(intro,{page});
    }
    if(pages>1&&pages<16)intro.append(button(t('newPage'),()=>navigate({name:'add',page:pages}),'wide-action secondary'));
    }
    note(intro,t('tap'));
    const list=el('div',undefined,'widget-list');intro.append(list);
    for(const w of draft.touchLayout?[]:draft.widgets){const row=button('',()=>navigate({name:w.type==='favorites'?'favorites':'widget',key:w.key}),'widget-row');row.append(el('span',icon(w),'widget-icon'),el('span',undefined,'widget-copy'));
      row.lastChild.append(el('strong',title(w)),el('span',summary(w),'muted'));row.append(el('span','›','chevron'));list.append(row);}
    if(!draft.widgets.length)note(intro,t('empty'));
    parent.append(button('▶ '+t('pvTitle'),()=>navigate({name:'play'}),'wide-action'),button(t('arrange'),()=>navigate({name:'arrange',page:0}),'wide-action'),button('+ '+t('add'),()=>navigate({name:'add'}),'wide-action secondary'),button(t('providers'),()=>navigate({name:'providers'}),'wide-action secondary'));
  }
  function providerDirectory(parent){
    note(parent,t('providerFor',{tv:tvName()}));
    note(parent,t('providerHelp'));
    for(const entry of state.providers||[]){
      const card=section(parent,entry.name);card.className='provider-card';card.dataset.provider=entry.id;
      note(card,entry.route);card.append(el('p',entry.detail));
      note(card,entry.installed?t('providerInstalled',{version:entry.version}):t('providerMissing'));
      // Read-only directory links never enter the shared dashboard draft.
      if(!entry.excluded&&!entry.installed&&typeof entry.url==='string'){
        let url;try{url=new URL(entry.url);}catch(_){continue;}
        if(url.protocol!=='https:'||!(entry.play?url.hostname==='play.google.com'&&url.pathname==='/store/apps/details':url.hostname==='github.com'))continue;
        const link=el('a',t(entry.play?'providerPlay':'providerPublisher'),'wide-action');
        link.href=url.href;link.target='_blank';link.rel='noopener noreferrer';card.append(link);
      }
      if(entry.installed&&!entry.excluded)note(card,t('providerOnTV'));
    }
  }
  function locationForm(parent,w){
    const s=w.settings,air=w.type==='air',key=air?'location-mode':'locationSource',automatic=air?'auto':'device',fixed=air?'manual':'fixed';
    if(w.type!=='temperature')select(parent,t('location'),s[key],[[automatic,t('automatic')],[fixed,t('fixed')]],value=>{s[key]=value;if(value===automatic){delete s.latitude;delete s.longitude;}render();});
    if(s[key]===automatic)return;
    if(s.latitude!==undefined&&s.longitude!==undefined)note(parent,(air?s['location-name']:s.name||t('unnamed'))+' · '+s.latitude+', '+s.longitude);
    const searchBox=section(parent,t('choosePlace')),query=field(searchBox,t('query'),queries.get(w.key)||'',value=>{queries.set(w.key,value);},'search',{maxLength:240});
    // A query belongs to UI state, never to a widget's serialized configuration.
    const result=el('div',undefined,'places');const run=async()=>{
      const generation=++lookups,text=query.value.trim();if(!text)return;query.blur();result.replaceChildren(el('p',t('searching')));
      try{let response=await api('lookup',{query:text,address:false});if(!response.places.length)response=await api('lookup',{query:text,address:true});if(generation!==lookups)return;
        result.replaceChildren();if(!response.places.length)note(result,t('noPlaces'));
        for(const place of response.places)result.append(button(place.name+' · '+place.latitude+', '+place.longitude,()=>{s.latitude=place.latitude;s.longitude=place.longitude;s[air?'location-name':'name']=place.name;changed();render();},'place-result'));
      }catch(_){if(generation===lookups)result.replaceChildren(el('p',t('lookupFailed')));}
    };
    query.addEventListener('keydown',event=>{if(event.key==='Enter'){event.preventDefault();run();}});searchBox.append(button(t('search'),run),result);
    const exact=details(parent,t('coordinates'));field(exact,t('placeName'),s[air?'location-name':'name'],value=>s[air?'location-name':'name']=value,'text',{maxLength:240});
    const row=el('div',undefined,'two-fields');field(row,t('latitude'),s.latitude,value=>s.latitude=value,'number',{min:-90,max:90,step:'any',required:true});field(row,t('longitude'),s.longitude,value=>s.longitude=value,'number',{min:-180,max:180,step:'any',required:true});exact.append(row);
  }
  const appearanceOpen=new Map();
  function appearanceForm(parent,w){
    const box=details(parent,t('nAppearance'),appearanceOpen.get(w.key)||false);box.dataset.appearanceKey=w.key;const a=w.appearance||{icon:'auto'},write=(key,value)=>{w.appearance??={icon:'auto'};if(value===undefined)delete w.appearance[key];else w.appearance[key]=value;if(w.fixed)draft.headerAppearance=w.appearance;};
    select(box,t('nIcon'),a.icon||'auto',['auto','none','pin','home','cup','star','list'].map(k=>[k,t('nIcon_'+k)]),v=>write('icon',v));
    field(box,t('nInheritColor'),a.color===undefined,on=>{write('color',on?undefined:state.appearanceDefaults?.color||'#233141');render();},'checkbox');
    if(a.color!==undefined)field(box,t('nColor'),a.color,v=>write('color',v.toUpperCase()),'text',{maxLength:7,pattern:'#[0-9a-fA-F]{6}',required:true});
    field(box,t('nInheritOpacity'),a.opacity===undefined,on=>{write('opacity',on?undefined:state.appearanceDefaults?.opacity??85);render();},'checkbox');
    if(a.opacity!==undefined)field(box,t('nOpacity'),a.opacity,v=>write('opacity',v),'number',{min:0,max:100,step:1,required:true});
    if(w.type==='android')note(box,t('nProviderLimit'));
    box.append(button(t('nDefaults'),()=>{w.appearance={icon:'auto'};if(w.fixed)draft.headerAppearance=w.appearance;changed();render();},'secondary'));note(box,t('nAppearanceDraft'));
  }
  function noticeForm(parent,w){
    const boards=draft.noticeboards??={},s=w.settings;
    select(parent,t('nBoards'),s.boardId,Object.entries(boards).map(([id,b])=>[id,b.title]),id=>{s.boardId=id;render();});
    const create=button(t('nNewBoard'),()=>{const id=uid();boards[id]={title:t('notice'),notes:[]};s.boardId=id;changed();render();});create.disabled=Object.keys(boards).length>=64;parent.append(create);
    const board=boards[s.boardId];if(!board){note(parent,t('unavailable'));return;}note(parent,t('nLocal'));
    field(parent,t('nBoardName'),board.title,v=>board.title=v,'text',{maxLength:120,required:true});
    const add=button(t('nAdd'),()=>{const now=Date.now();board.notes.push({id:uid(),body:'',pinned:false,archived:false,created:now,edited:now});changed();render();});add.disabled=board.notes.length>=100;parent.append(add);
    for(const archived of [false,true]){const list=archived?details(parent,t('nArchived')):parent;const notes=board.notes.filter(n=>n.archived===archived).sort((a,b)=>Number(b.pinned)-Number(a.pinned));
      for(const n of notes){const box=section(list),wrap=el('label'),area=el('textarea');wrap.append(el('span',t('nMessage')));area.value=n.body;area.rows=3;area.maxLength=4000;area.required=true;area.setAttribute('aria-label',t('nMessage'));area.oninput=()=>{n.body=area.value;n.edited=Date.now();changed();};wrap.append(area);box.append(wrap);if(!state.draft.noticeboards?.[s.boardId]?.notes.some(old=>old.id===n.id))box.append(button(t('cancel'),()=>{board.notes=board.notes.filter(old=>old.id!==n.id);changed();render();},'quiet'));
        field(box,t('nPinned'),n.pinned,v=>{n.pinned=v;n.edited=Date.now();render();},'checkbox');
        for(const [label,delta]of [['up',-1],['down',1]]){const i=notes.indexOf(n),other=notes[i+delta],b=button(t(label),()=>{const from=board.notes.indexOf(n),to=board.notes.indexOf(other);[board.notes[from],board.notes[to]]=[board.notes[to],board.notes[from]];changed();render();});b.disabled=!other||other.pinned!==n.pinned;box.append(b);}
        box.append(button(t(archived?'nRestore':'nArchive'),()=>{n.archived=!archived;n.edited=Date.now();changed();render();},'secondary'));
      }
    }
  }
  function widgetForm(parent,w){
    if(!w){navigate({name:'overview'},true);return;}
    const box=section(parent),s=w.settings;note(box,summary(w));
    if(w.type==='android'||w.type==='unsupported'){
      note(box,t(w.type==='android'?'androidSetup':'unsupportedWidget'));
      if(w.type==='android'&&w.presentation?.available===false)note(box,t('unavailable'));
    } else if(w.type==='trello'){
      note(box,t('trelloSetupHint'));select(box,t('nTrelloView'),s.listId||'', [['',t('nAllLists')],...(state.trelloLists||[]).map(l=>[l.id,l.name]),...((s.listId&&!(state.trelloLists||[]).some(l=>l.id===s.listId))?[[s.listId,t('nListMissing')]]:[])],value=>s.listId=value);
    } else if(w.type==='temperature'){
      locationForm(box,w);
      select(box,t('units'),String(s.fahrenheit),[['false','°C'],['true','°F']],v=>s.fahrenheit=v==='true');
      field(box,t('temperatureUv'),s.uv,v=>s.uv=v,'checkbox');
    } else if(w.type==='scope'){
      select(box,t('scopeTime'),s.millis,[[20,'20 ms'],[50,'50 ms'],[100,'100 ms']],value=>s.millis=Number(value));
      select(box,t('scopeGain'),s.gain,[[1,'×1'],[2,'×2'],[4,'×4']],value=>s.gain=Number(value));note(box,t('scopeSource'));
    } else if(w.type==='podcast'){
      PhonePodcasts.render(box,{state,el,button,note,field,t,api,disposers});
    } else if(w.type==='timer'){
      PhoneTimers.render(box,{state,el,button,note,field,t,api,uid,disposers});
    } else if(w.type==='notice'){
      noticeForm(box,w);
    } else if(w.type==='grocery'){
      PhoneGrocery.form(box,w,{draft,state,el,button,field,select,details,note,t,changed,render,uid,disposers,announce});
    } else if(w.type==='world_clock'){
      PhoneClock.form(box,w,{state,el,button,field,select,details,note,t,changed,render,uid,language,disposers,announce});
    } else if(w.type==='rain'){
      locationForm(box,w);choices(box,t('hours'),s.hours,[6,12,24,48],value=>s.hours=value);
      select(box,t('days'),s.days,Array.from({length:7},(_,i)=>[i,t('followingDays',{days:i})]),value=>s.days=Number(value));
      const more=details(box,t('more'));select(more,t('units'),String(s.inches),[['false',t('millimetres')],['true',t('inches')]],value=>s.inches=value==='true');field(more,t('animation'),s.animation,value=>s.animation=value,'checkbox');field(more,t('label'),s.label,value=>s.label=value,'text',{maxLength:120});note(more,t('renameHint'));
    } else if(w.type==='calendar'){
      for(const source of ['thai','flowers','buddhist','spain','usa','china']){
        field(box,t('source_'+source),s.enabled.includes(source),enabled=>{s.enabled=s.enabled.filter(x=>x!==source);if(enabled)s.enabled.push(source);render();},'checkbox');
        if(!s.enabled.includes(source))continue;
        if(source==='flowers'||source==='buddhist'){const key=source==='flowers'?'flowerWeeks':'buddhistWeeks';select(box,t(key),s[key],['THIS','NEXT','BOTH'].map(v=>[v,t(v)]),value=>s[key]=value);}
        if(source==='spain'){const more=details(box,t('more'));for(const key of ['spanishNational','catalunya','tarragona','tivissa'])field(more,t(key),s[key],value=>s[key]=value,'checkbox');}
        if(source==='china'){const more=details(box,t('more'));field(more,t('chinaWorkingDays'),s.chinaWorkingDays,value=>s.chinaWorkingDays=value,'checkbox');}
      }
      field(box,t('lookahead'),s.holidayLookaheadDays,value=>s.holidayLookaheadDays=value,'number',{min:1,max:2147483647,step:1,required:true});
      const more=details(box,t('more'));for(const key of ['bangkok','thaiNames'])field(more,t(key),s[key],value=>s[key]=value,'checkbox');
    } else if(w.type==='air'){
      select(box,t('source'),s.source,[['model',t('model')],['airbkk',t('airbkk')]],value=>{s.source=value;render();});
      if(s.source==='model')locationForm(box,w);else select(box,t('station'),s.station,state.stations.map(station=>[station.id,station.name]),value=>s.station=value);
      note(box,t('sourceHelp'));
    }
    if(w.type!=='app'&&w.type!=='unsupported')appearanceForm(box,w);
    if(w.fixed){note(box,t("positionFixed"));note(box,t("fixedHelp"));return;}
    box.append(button(t('arrange'),()=>navigate({name:'arrange',key:w.key,page:w.page}),'secondary'));
    parent.append(button(t('removeWidget'),()=>{if(PhoneGrocery.proposal(state,draft).issue?.key===w.key){showValidation();return;}draft.widgets=draft.widgets.filter(x=>x.key!==w.key);changed();navigate({name:'overview'});},'danger quiet'));
  }
  function appArt(key){
    const art=el('span',Array.from(appName(key))[0]||'▣','app-art'),image=el('img');image.alt='';image.hidden=true;art.append(image);
    const load=()=>{if(!connected)return;if(!iconCache.has(key))iconCache.set(key,api('icon',{key}).catch(()=>({})));
      iconCache.get(key).then(result=>{if(!art.isConnected||!/^data:image\/png;base64,[A-Za-z0-9+/=]+$/.test(result.icon||''))return;art.firstChild.textContent='';image.src=result.icon;image.hidden=false;});};
    if('IntersectionObserver'in window){const observer=new IntersectionObserver(entries=>{if(entries.some(e=>e.isIntersecting)){observer.disconnect();load();}});observer.observe(art);disposers.push(()=>observer.disconnect());}else load();return art;
  }
  function focusGrip(key){requestAnimationFrame(()=>{const row=[...document.querySelectorAll('[data-order-key]')].find(row=>row.dataset.orderKey===key);row?.querySelector('[data-reorder]')?.focus({preventScroll:true});});}
  function reorder(from,to,key){
    const before=[...draft.favorites],after=M.move(before,from,to);if(M.same(before,after))return;
    draft.favorites=after;reorderUndo={before,after};changed();render();focusGrip(key);announce(t('moved',{name:appName(key),position:to+1,count:after.length}));
  }
  function favoriteList(parent){
    const box=section(parent);note(box,t('appsCount',{count:draft.favorites.length})+' · '+t('drag'));
    const list=el('ol',undefined,'favorite-list');list.setAttribute('aria-label',t('selectedApps'));box.append(list);
    for(const key of draft.favorites){
      const row=el('li',undefined,'favorite-row');row.dataset.orderKey=key;
      const handle=button('⠿',()=>{},'reorder-grip');handle.dataset.reorder='true';handle.setAttribute('aria-label',t('dragApp',{name:appName(key)}));
      row.append(handle,appArt(key),el('span',appName(key),'app-name'));
      const actions=button(t('more'),()=>navigate({name:'favoriteActions',key}),'row-actions');actions.setAttribute('aria-label',t('rowActions',{name:appName(key)}));row.append(actions);list.append(row);
    }
    disposers.push(PhoneDrag.orderedList(list,{drop:reorder,actions:key=>navigate({name:'favoriteActions',key}),announce:(kind,key)=>announce(t(kind==='start'?'dragStart':'dragCancel',{name:appName(key)}))}));
    if(reorderUndo&&M.same(reorderUndo.after,draft.favorites))box.append(button(t('undoReorder'),()=>{draft.favorites=[...reorderUndo.before];reorderUndo=null;changed();render();},'secondary'));
    box.append(button('+ '+t('addApps'),()=>navigate({name:'apps'}),'wide-action'));note(box,t('keyboardReorder'));
    select(box,t('artwork'),draft.artwork,[['small',t('small')],['banner',t('banner')]],value=>draft.artwork=value);
  }
  function favoriteActions(parent){
    const key=route.key,index=draft.favorites.indexOf(key);if(index<0){navigate({name:'favorites'},true);return;}
    const box=section(parent,appName(key));
    for(const [label,to]of [['up',index-1],['down',index+1],['first',0],['last',draft.favorites.length-1]]){
      const control=button(t(label),()=>{reorder(index,to,key);navigate({name:'favorites'},true);focusGrip(key);},'wide-action');control.disabled=to<0||to>=draft.favorites.length||to===index;box.append(control);
    }
    box.append(button(t('removeFavorite'),()=>{draft.favorites=draft.favorites.filter(x=>x!==key);reorderUndo=null;changed();navigate({name:'favorites'},true);},'danger wide-action'));
  }
  function appPicker(parent){
    const picked=new Set(),box=section(parent),list=el('div',undefined,'app-picker'),count=el('p',t('picked',{count:0}),'muted');
    const query=field(box,t('findApps'),'',()=>filter(),'search');box.append(list,count);
    const add=button(t('addSelected'),()=>{draft.favorites.push(...picked);reorderUndo=null;changed();navigate({name:'favorites'},true);},'primary wide-action');add.disabled=true;
    const filter=()=>{list.replaceChildren();for(const app of state.apps.filter(a=>a.name.toLocaleLowerCase().includes(query.value.toLocaleLowerCase()))){
      const row=el('label',undefined,'picker-row'),input=el('input');input.type='checkbox';input.setAttribute('aria-label',app.name);input.checked=draft.favorites.includes(app.key)||picked.has(app.key);input.disabled=draft.favorites.includes(app.key);
      input.onchange=()=>{if(input.checked)picked.add(app.key);else picked.delete(app.key);count.textContent=t('picked',{count:picked.size});add.disabled=!picked.size;};
      row.append(input,appArt(app.key),el('span',app.name));list.append(row);
    }};
    box.append(add);filter();
  }
  function placementFields(parent,w){
    const fields=el('div',undefined,'two-fields');
    for(const [key,min,max]of [['page',1,16],['column',1,draft.columns],['row',1,draft.rows],['width',w.type==='calendar'?2:1,draft.columns],['height',1,draft.rows]]){
      const oneBased=['page','column','row'].includes(key);
      const bounds={min,max,step:1,required:true},p=w.presentation;
      if(w.type==='android'&&p&&(key==='width'||key==='height')){
        bounds.disabled=key==='width'?!p.horizontal:!p.vertical;
        const minimum=key==='width'?p.minWidth:p.minHeight;
        if(draft.columns===p.columns&&draft.rows===p.rows&&w[key]>=minimum)bounds.min=minimum;
      }
      field(fields,t(key==='page'?'pageLabel':key),w[key]+(oneBased?1:0),value=>{w[key]=value-(oneBased?1:0);},'number',bounds);
    }
    parent.append(fields);
  }
  function placementAction(w,change){const next={...w,...change};if(!M.validPosition(draft,next)){message(t('blocked'),'warning');return;}Object.assign(w,change);changed();render();}
  function arrange(parent){
    if(draft.touchLayout){touchArrange(parent);return;}
    topBar(parent,true);
    const page=route.page||0,box=section(parent);select(box,t('pageLabel'),page,Array.from({length:Math.max(1,...draft.widgets.map(w=>w.page+1))},(_,i)=>[i,t('page',{page:i+1})]),value=>navigate({name:'arrange',page:Number(value)},true));
    diagram(box,{arrange:true,page});note(box,t('schematic'));
    const selected=currentWidget();
    if(selected&&!selected.fixed){
      const controls=section(parent,title(selected));
      const presets=el('div',undefined,'size-choices'),columns=draft.columns;
      const compact=selected.type==='air'?[Math.min(3,columns),2]:selected.type==='calendar'?[2,1]:selected.type==='favorites'?[Math.min(4,columns),1]:[Math.min(4,columns),1];
      const shapes=[['compact',...compact],['wide',Math.min(columns,selected.type==='calendar'?5:4),2],['tall',Math.min(3,columns),Math.min(3,draft.rows)],['full',columns,selected.type==='favorites'||selected.type==='rain'?1:2]];
      for(const [label,width,height]of shapes){const control=button(t(label),()=>placementAction(selected,{width,height}));control.disabled=!M.validPosition(draft,{...selected,width,height});control.setAttribute('aria-pressed',String(selected.width===width&&selected.height===height));presets.append(control);}controls.append(el('h3',t('size')),presets);
      const move=details(controls,t('move')+' / '+t('resize')),buttons=el('div',undefined,'placement-actions');
      for(const [label,change]of [['left',{column:selected.column-1}],['right',{column:selected.column+1}],['moveUp',{row:selected.row-1}],['moveDown',{row:selected.row+1}],['smallerWidth',{width:selected.width-1}],['largerWidth',{width:selected.width+1}],['smallerHeight',{height:selected.height-1}],['largerHeight',{height:selected.height+1}]]){
        const control=button(t(label),()=>placementAction(selected,change));control.disabled=!M.validPosition(draft,{...selected,...change});buttons.append(control);
      }move.append(buttons);
      const advanced=details(controls,t('advanced'));placementFields(advanced,selected);
    }else note(parent,t('selectCard'));
    const cardList=section(parent,t('selectCard'));
    for(const w of draft.widgets)cardList.append(button(title(w)+' · '+t('page',{page:w.page+1}),()=>navigate({name:'arrange',key:w.key,page:w.page},true),'wide-action'));
    parent.append(button(t('recommended'),()=>navigate({name:'recommended'}),'wide-action secondary'));
    const advanced=details(parent,t('advanced')),row=el('div',undefined,'two-fields');field(row,t('columns'),draft.columns,value=>draft.columns=value,'number',{min:4,max:24,step:1,required:true});field(row,t('rows'),draft.rows,value=>draft.rows=value,'number',{min:2,max:24,step:1,required:true});advanced.append(row);
  }
  function touchArrange(parent){
    topBar(parent,true);note(parent,t('touchLayoutHelp'));
    if(!touchEdit){touchEdit=M.clone(draft.touchLayout);touchEditBase=M.clone(state.draft.touchLayout);}
    const layout=touchEdit, box=section(parent,t('arrange'));
    for(const [index,key] of layout.order.entries()){
      const w=draft.widgets.find(w=>w.key===key);if(!w)continue;
      const card=section(box,title(w));
      const controls=el('div',undefined,'placement-actions');
      const move=(delta)=>{const next=index+delta;if(next<0||next>=layout.order.length)return;[layout.order[index],layout.order[next]]=[layout.order[next],layout.order[index]];render();};
      const up=button(t('moveUp'),()=>move(-1)),down=button(t('moveDown'),()=>move(1));up.disabled=index===0;down.disabled=index===layout.order.length-1;controls.append(up,down);card.append(controls);
      select(card,t('pageLabel'),layout.pages[key]||0,Array.from({length:Math.min(16,Math.max(2,...Object.values(layout.pages).map(p=>p+2)))},(_,i)=>[i,t('page',{page:i+1})]),v=>{layout.pages[key]=Number(v);render();});
      select(card,t('size'),layout.sizes[key]??1,[[0,t('touchSmall')],[1,t('touchRegular')],[2,t('touchWide')]],v=>{layout.sizes[key]=Number(v);render();});
    }
    const apply=button(t('touchUpdate'),()=>{
      if(!M.same(touchEditBase,state.draft.touchLayout)){message(t('touchConflict'),'warning');return;}
      draft.touchLayout=M.clone(touchEdit);touchEdit=null;touchEditBase=null;changed();navigate({name:'overview'});
    },'primary wide-action');apply.disabled=M.same(touchEditBase,touchEdit);parent.append(apply);
    parent.append(button(t('touchDiscard'),()=>{touchEdit=null;touchEditBase=null;navigate({name:'overview'});},'wide-action secondary'));
  }
  function addWidgets(parent){
    const box=section(parent),page=route.page;note(box,t('androidSetup'));
    for(const type of ['temperature','spectrum','scope','notice','rain','calendar','air','favorites','grocery','timer','podcast'])box.append(button('+ '+t(type),()=>{
      const before=draft.widgets.length,w=M.add(draft,type,state.instances,page),existed=draft.widgets.length===before;   // one calendar, favorites or timers card per dashboard
      changed();navigate({name:type==='favorites'?'favorites':'widget',key:w.key});
      message(t(existed?'alreadyOnPage':'addedOnPage',{name:widgetType(w),page:w.page+1}),existed?'info':'success');
    },'wide-action'));
  }
  function recommended(parent){const box=section(parent);note(box,t('recommendHelp'));note(box,t('extraCards'));const selected={};
    for(const type of ['rain','air']){const cards=draft.widgets.filter(w=>w.type===type);if(cards.length>1){selected[type]=cards[0].key;select(box,t(type),selected[type],cards.map(w=>[w.key,title(w)]),value=>selected[type]=value);}}
    box.append(button(t('useLayout'),()=>{draft=M.recommended(payload(),state.instances,selected);changed();navigate({name:'arrange',page:0});},'primary wide-action'));
  }
  function payload(){return {...M.clone(draft),groceries:PhoneGrocery.proposal(state,draft).book};}
  function invalid(){if(!draft)return null;return PhoneGrocery.proposal(state,draft).issue||M.validate(payload())||([...$('editor').querySelectorAll('input,select')].some(input=>!input.checkValidity())?{kind:'input'}:null);}
  function validationText(issue){if(issue?.kind==='groceryEditor')return t(issue.code);return t({grid:'gridError',placement:'placementError',range:'rangeError',coordinates:'coordinateError',grocery:'gInvalid',input:'invalid'}[issue?.kind]||'invalid');}
  function showValidation(){const issue=invalid();if(issue?.kind==='groceryEditor'){const records=PhoneGrocery.snapshot(state.tvId);for(const [key,s]of records)if(key===issue.screen&&s.edit)s.edit.open=true;PhoneGrocery.restore(state.tvId,records);}
    if(issue?.key&&route.name!=='arrange'){if(draft.widgets.some(w=>w.key===issue.key))navigate({name:'widget',key:issue.key});else render();}message(validationText(issue),'warning');
    const bad=[...$('editor').querySelectorAll('input,select')].find(input=>!input.checkValidity());if(bad){for(let p=bad.parentElement;p;p=p.parentElement)if(p.tagName==='DETAILS')p.open=true;bad.focus();bad.reportValidity();}}
  const settingLabel=key=>t({holidayLookaheadDays:'lookahead',enabled:'calendar',inches:'units',name:'placeName',locationSource:'location','location-mode':'location','location-name':'placeName'}[key]||key);
  function settingsText(w,group,values){
    if(w.type==='world_clock'){
      if(group==='clockPlacesChanged')return PhoneClock.summary({...w.settings,...values},t);
      const key=Object.keys(values||{})[0],value=values?.[key];
      if(typeof value==='boolean')return t(value?'on':'off');
      return t({manual:'clockManual',west:'clockWest','24':'clock24','12':'clock12',device:'clockDeviceFormat'}[value]||value||'');
    }
    if(group==='location')return locationName({...w,settings:{...w.settings,...values}});
    const key=Object.keys(values||{})[0],value=values?.[key];
    if(w.type==='trello'&&key==='listId')return value?(state.trelloLists||[]).find(l=>l.id===value)?.name||t('nListMissing'):t('nAllLists');
    if(w.type==='notice'&&key==='boardId')return draft.noticeboards?.[value]?.title||t('unavailable');
    if(key==='inches')return t(value?'inches':'millimetres');
    if(key==='hours')return t('nextHours',{hours:value});if(key==='days')return t('followingDays',{days:value});
    if(key==='enabled')return (value||[]).map(source=>t('source_'+source)).join(', ');
    if(typeof value==='boolean')return t(value?'on':'off');if(['flowerWeeks','buddhistWeeks'].includes(key))return t(value);
    return String(value??'');
  }
  function changeText(change){
    if(change.kind==='noticeboard'){const changed=(change.after?.notes||[]).filter(n=>!M.same(n,change.before?.notes.find(old=>old.id===n.id)));return t('notice')+' · '+(change.after?.title||change.before?.title||'')+' · '+t('nMessages',{count:change.after?.notes.length||0})+changed.map(n=>'\n'+n.body+' · '+t(n.archived?'nArchive':'nRestore')+' · '+t('nPinned')+': '+t(n.pinned?'on':'off')).join('');}
    if(change.kind==='appearance'){const a=change.after||{};return t('nAppearance')+' · '+title(change.widget)+' · '+t('nIcon_'+(a.icon||'auto'))+' · '+(a.color||t('nInheritColor'))+' · '+(a.opacity===undefined?t('nInheritOpacity'):a.opacity+'%');}
    if(change.kind==='grocery'){
      const outcomes=[];
      for(const [collection,added,edited,removed]of [['items','gOutcomeAdded','gOutcomeEdited','gOutcomeRemoved'],['products','gOutcomeKept','gOutcomeProduct','gOutcomeForgot']]){
        const before=change.before?.[collection]||[],after=change.after?.[collection]||[];
        for(const value of after){const old=before.find(x=>x.id===value.id);if(!M.same(old,value)){let name=value.name;if(collection==='items')name+=[value.structured?value.structured.amount+' '+value.structured.unit:value.quantity,value.note].filter(Boolean).map(s=>' · '+s).join('');else if(value.tracking==='manual')name+=' · '+t('gState_'+value.stockState);else if(value.tracking==='quantity')name+=' · '+t('gStock')+' '+(value.stock===''?t('gUnknown'):PhoneGrocery.display(value.stock,value.baseUnit));outcomes.push(t(old?edited:added,{name}));}}
        for(const value of before)if(!after.some(x=>x.id===value.id))outcomes.push(t(removed,{name:value.name}));
      }
      return t('gChanged',{name:change.after?.title||change.before?.title||t('grocery')})+' · '+(outcomes.join('; ')||t('gListDetailsChanged'));
    }
    if(change.kind==='grid')return t('change_grid');if(change.kind==='artwork')return t('change_artwork')+' · '+t(change.value);
    if(change.kind==='favorites')return t('change_favorites')+' · '+(change.after.map(appName).join(' → ')||t('empty'));
    const name=title(change.widget);if(change.kind==='add')return t('change_add',{name,page:t('page',{page:change.widget.page+1})});
    if(change.kind==='remove')return t('change_remove',{name});if(change.kind==='placement')return t('change_placement',{name})+' · '+t('page',{page:change.widget.page+1})+' · '+t('column')+' '+(change.widget.column+1)+' · '+t('row')+' '+(change.widget.row+1)+' · '+change.widget.width+'×'+change.widget.height;
    return t('change_setting',{name,setting:change.widget.type==='trello'&&change.group==='listId'?t('nTrelloView'):change.widget.type==='notice'&&change.group==='boardId'?t('nBoards'):change.group==='location'?t('location'):settingLabel(change.group)})+' · '+settingsText(change.widget,change.group,change.after);
  }
  /* ---- Live changes ---- */
  /* Typing means a text field has focus and was typed in a moment ago: a field that merely holds focus (the grocery entry box
     takes it back after every change) must not hold off a refresh from the TV. */
  let typedAt=0;document.addEventListener('input',()=>{typedAt=Date.now();},true);
  const typingNow=()=>{const a=document.activeElement;return Date.now()-typedAt<4000&&!!a&&(/^textarea$/i.test(a.tagName)||/^input$/i.test(a.tagName)&&!/^(checkbox|radio|range|button|submit)$/.test(a.type||''));};
  function setStatus(status){live.status=status;updateActions();}
  /* Waits a moment so a burst of typing is one change, then sends. */
  function schedule(){clearTimeout(live.timer);if(!connected||!state)return;live.timer=setTimeout(flush,typingNow()?600:60);}
  function labelFor(){
    const list=M.diff(state.draft,payload());if(!list.length)return t('liveHistoryTitle');
    const first=changeText(list[0]).split('\n')[0];return (list.length>1?first+' +'+(list.length-1):first).slice(0,80);
  }
  /* The oldest unsent edit goes first and is retried under the same operation id until the TV answers, so a lost reply
     never applies it twice (the TV remembers operation ids). */
  async function flush(){
    clearTimeout(live.timer);
    if(!connected||!state||sessionEnded)return;
    if(live.sending)return;
    const sent=live.retry||(()=>{
      const ops=M.opsBetween(state.draft,payload());
      return ops.length?{operation:uid(),label:labelFor(),ops}:null;
    })();
    if(!sent){setStatus(invalid()?'waiting':'saved');return;}
    if(!live.retry&&invalid()){setStatus('waiting');return;}
    live.sending=true;live.retry=null;setStatus('saving');
    try{
      live.ids.add(sent.operation);if(live.ids.size>100)live.ids.delete(live.ids.values().next().value);
      const reply=await api('ops',{operation:sent.operation,label:sent.label,ops:sent.ops});
      live.failures=0;live.me=reply.who||live.me;
      state.draft=M.applyOps(state.draft,sent.ops);
      if(state.draft.touchLayout&&sent.ops.some(op=>op.path[0]==='widgets'&&op.path.length===2))wantResync();
      if(reply.revision===state.revision+1)state.revision=reply.revision;   // a gap means events from others come first
      const now=Date.now();for(const op of sent.ops)live.mine.set(op.path.join('\u0000'),now);
      if(reply.changed){live.canUndo=true;live.canRedo=false;}
      live.sending=false;
      if(M.opsBetween(state.draft,payload()).length)schedule();else setStatus(invalid()?'waiting':'saved');
    }catch(error){
      live.sending=false;
      if(error.status===403){disconnect('expired');return;}
      if(error.field==='busy'){live.retry=sent;setStatus('waiting');live.timer=setTimeout(flush,3000);return;}
      if(error.status&&error.status<500){await reverted(error);return;}
      live.retry=sent;setStatus('offline');live.failures++;
      live.timer=setTimeout(flush,[1000,2000,4000,8000,15000][Math.min(live.failures-1,4)]);
    }
  }
  /* The TV refused a change: show what the TV has, say so, and keep nothing half-applied. */
  async function reverted(error){
    live.retry=null;
    try{
      const next=await api('state');state=next;draft=M.clone(next.draft);PhoneGrocery.clear(next.tvId);reorderUndo=null;
      live.status='reverted';render();message(t('liveReverted',{tv:tvName()}),'warning');
      const more=details($('message'),t('errorHelp'));more.append(el('p',error.message));
    }catch(_){setStatus('offline');}
  }
  /* Every edit sent and acknowledged (or the wait gave up), for Undo and for leaving. */
  async function settle(){
    clearTimeout(live.timer);const deadline=Date.now()+8000;
    for(;;){
      while(live.sending&&Date.now()<deadline)await sleep(40);
      if(Date.now()>=deadline||!state||!connected)return;
      if(!live.retry&&(invalid()||!M.opsBetween(state.draft,payload()).length))return;
      await flush();if(live.retry)await sleep(200);
    }
  }
  /* What other devices and the TV changed. Edits not sent yet are kept on top (last writer wins per field). */
  function applyRemote(events){
    const local=M.opsBetween(state.draft,payload()),before=M.clone(payload());
    let confirmed=state.draft,last=null,overridden=null;const fresh=[];
    for(const e of events){
      if(e.revision<=state.revision)continue;
      if(live.ids.has(e.operation)){state.revision=e.revision;continue;}   // this page's own change coming back: it applies it when the TV answers
      fresh.push(e);confirmed=M.applyOps(confirmed,e.ops);state.revision=e.revision;
      if(e.kind!=='tv'){last=e;for(const op of e.ops)if(Date.now()-(live.mine.get(op.path.join('\u0000'))||0)<10000&&e.who!==live.me)overridden=e;}
    }
    state.draft=confirmed;
    M.applyOps(draft,fresh.flatMap(e=>e.ops),true);
    M.applyOps(draft,local,true);
    if(M.same(before,payload()))return;
    if(typingNow())live.stale=true;else render();
    if(overridden)message(t('liveOverridden',{who:overridden.who}),'warning');
    else if(last)message(t('liveBy',{who:last.who,label:last.label}));
  }
  /* The TV was changed in a way the log cannot describe (the remote, or too long away): load it all and keep unsent edits. */
  async function resync(){
    const next=await api('state');if(!state||next.tvId!==state.tvId)return;
    if(next.revision<state.revision){wantResync();return;}   // fetched before a change this page has already seen: ask again rather than step back
    const local=M.opsBetween(state.draft,payload());
    const was=M.clone(payload());
    state=next;draft=M.applyOps(next.draft,local);
    if(!M.same(was,payload())){if(typingNow())live.stale=true;else render();message(t('liveRefreshed',{tv:tvName()}));}
  }
  /* A reload of everything replaces the objects forms hold, so it waits until nothing is being typed. */
  function wantResync(){live.resync=true;if(!live.resyncTimer)live.resyncTimer=setTimeout(runResync,0);}
  async function runResync(){
    live.resyncTimer=0;if(!live.resync||!connected)return;
    if(typingNow()){live.resyncTimer=setTimeout(runResync,500);return;}
    live.resync=false;
    try{await resync();}catch(_){live.resync=true;live.resyncTimer=setTimeout(runResync,2000);}
  }
  async function followEvents(){
    const run=++live.run;let delay=0;
    while(connected&&run===live.run&&!sessionEnded&&state){
      try{
        const reply=await api('events',{since:state.revision,wait:25000},35000);delay=0;
        if(!connected||run!==live.run)return;
        if(reply.snapshot||reply.events.some(e=>e.kind==='tv'||!e.ops)||(!reply.events.length&&reply.revision>state.revision)){
          state.revision=Math.max(state.revision,reply.revision);wantResync();   // events keep flowing; the reload waits for typing to stop
        }else if(reply.events.length)applyRemote(reply.events);
      }catch(error){
        if(error.status===403){disconnect('expired');return;}
        delay=Math.min(15000,Math.max(1000,delay*2));await sleep(delay);
      }
    }
  }
  /* Undo and redo act on this device's latest change; a change edited since is left alone by the TV. */
  async function stepHistory(redo){
    if(!connected||!state)return;
    await settle();
    try{
      const operation=uid();live.ids.add(operation);
      let reply;   // the TV is busy for a moment after each change (its widgets reload): ask again before giving up
      for(let tries=0;;tries++){try{reply=await api(redo?'live-redo':'live-undo',{operation});break;}catch(error){if(error.field==='busy'&&tries<5){await sleep(1500);continue;}throw error;}}
      state.draft=M.applyOps(state.draft,reply.applied||[]);
      M.applyOps(draft,reply.applied||[],true);
      if(reply.revision===state.revision+1)state.revision=reply.revision;
      live.me=reply.who||live.me;live.canRedo=!redo;
      await refreshHistory();render();
      message(t(redo?'liveRedone':'liveUndone',{label:String(reply.label||'').replace(/^(Undo|Redo): /,'')}),'success');
    }catch(error){
      if(error.status===403){disconnect('expired');return;}
      if(error.field==='undo'||error.field==='redo'){await refreshHistory();updateActions();message(t(/^Nothing to /.test(error.message)?(redo?'liveNothingRedo':'liveNothingUndo'):'liveCannotUndo'),'warning');return;}
      showError(error);
    }
  }
  async function refreshHistory(){
    try{const h=await api('live-history');live.history=h;live.canUndo=!!live.me&&h.undo.some(e=>e.who===live.me);live.canRedo=!!live.me&&h.redo.some(e=>e.who===live.me);}catch(_){/* Buttons stay as they were. */}
    updateActions();
  }
  function historyPage(parent){
    note(parent,t('liveRecent'));
    const list=el('ol',undefined,'history-list');parent.append(list);
    const show=async()=>{
      await refreshHistory();list.replaceChildren();
      const rows=[...(live.history?.redo||[]).map(e=>({...e,redo:true})).reverse(),...(live.history?.undo||[])];
      if(!rows.length)list.append(el('li',t('liveHistoryEmpty'),'muted'));
      for(const e of rows){
        const row=el('li',undefined,'history-row'+(e.redo?' redo':''));
        const time=new Date(e.at).toLocaleTimeString([],{hour:'2-digit',minute:'2-digit',hour12:false});
        row.append(el('strong',(e.who===live.me?t('liveYou'):e.who)+' · '+time),el('span',e.label),el('span',t(e.redo?'liveRedoable':'liveUndoable'),'muted'));list.append(row);
      }
    };
    show().catch(()=>{});
  }
  function updateActions(){
    const root=$('actions');root.replaceChildren();
    if(!state||route.name==='shortcut'||route.name==='providers'||route.name==='play')return;
    const issue=invalid(),status=live.status==='saved'&&issue?'waiting':live.status;
    const text=status==='saving'?t('liveSaving'):status==='offline'?t('liveOffline',{tv:tvName()}):status==='waiting'?t('liveWaiting'):t('liveSaved',{tv:tvName()});
    const badge=el('span',text,'live-status '+status);badge.setAttribute('role','status');root.append(badge);
    if(issue)root.append(button(validationText(issue),showValidation,'validation-link'));
    const undo=button(t('liveUndo'),()=>stepHistory(false),'live-undo');undo.disabled=!connected||!live.canUndo;root.append(undo);
    if(live.canRedo){const redo=button(t('liveRedo'),()=>stepHistory(true),'live-redo');redo.disabled=!connected;root.append(redo);}
    if(route.name!=='history')root.append(button(t('liveHistory'),()=>navigate({name:'history'}),'live-history'));
    $('connection').textContent=!connected?t('disconnected'):expiry>0&&expiry<120000?t('remaining',{minutes:Math.ceil(expiry/60000)}):t('connected');
  }
  function render(){
    for(const panel of document.querySelectorAll("details[data-appearance-key]"))appearanceOpen.set(panel.dataset.appearanceKey,panel.open);
    if(route.name==='widget'&&draft&&!currentWidget())route={name:'overview'};
    if(route.name==='favoriteActions'&&draft&&!draft.favorites.includes(route.key))route={name:'favorites'};
    const focused=document.activeElement?.getAttribute('aria-label'),sameRoute=render.lastRoute===routeKey();
    for(const dispose of disposers)dispose?.();disposers=[];++lookups;
    header();const root=$('editor');root.replaceChildren();if(!state){intro();return;}
    PhoneGrocery.recovery(root,{draft,state,el,button,field,select,details,note,t,changed,render,uid,disposers,announce});
    if(route.name==='providers'){providerDirectory(root);$('actions').replaceChildren();render.lastRoute=routeKey();return;}
    if(route.name==='shortcut'){shortcutForm(root);$('actions').replaceChildren();render.lastRoute=routeKey();return;}
    if(route.name==='history'){historyPage(section(root));updateActions();render.lastRoute=routeKey();return;}
    if(route.name==='play'){PhoneVideos.render(section(root),{state,el,button,note,field,t,api,announce,disposers,session:()=>connected?token:''});$('actions').replaceChildren();render.lastRoute=routeKey();return;}
    if(route.name==='widget')widgetForm(root,currentWidget());else if(route.name==='favorites')favoriteList(root);else if(route.name==='favoriteActions')favoriteActions(root);
    else if(route.name==='apps')appPicker(root);else if(route.name==='arrange')arrange(root);else if(route.name==='add')addWidgets(root);else if(route.name==='recommended')recommended(root);else overview(root);
    updateActions();render.lastRoute=routeKey();
    if(sameRoute&&focused){const control=[...document.querySelectorAll('[aria-label]')].find(x=>x.getAttribute('aria-label')===focused);control?.focus({preventScroll:true});}
  }
  function prepareShortcut(label){
    shortcutTV=state.tvId;shortcutLabel=label.trim()||state.tv;
    const url=new URL(location.href);url.hash='';url.search='';url.searchParams.set('tv',shortcutTV);url.searchParams.set('name',shortcutLabel);
    history.replaceState({route},'',url.pathname+url.search);document.title=shortcutLabel;
    document.querySelector('meta[name="apple-mobile-web-app-title"]').content=shortcutLabel;
    document.querySelector('link[rel="manifest"]').href='/shortcut.webmanifest?name='+encodeURIComponent(shortcutLabel);
  }
  function shortcutForm(parent){
    const box=section(parent);note(box,t('shortcutFor',{tv:state.tv}));
    prepareShortcut(shortcutLabel||state.tv);
    field(box,t('iconName'),shortcutLabel,value=>prepareShortcut(value),'text',{maxLength:60});
    note(box,t('shortcutAndroid'));note(box,t('shortcutIPhone'));note(box,t('shortcutReconnect'));
  }
  function intro(){
    const root=$('editor');root.replaceChildren();root.append(el('h1',t('app')),el('p',t('network')),button(t('connect'),connect,'primary'));$('actions').replaceChildren();
  }
  function disconnect(reason='expired'){
    connected=false;token='';clearTimeout(pollTimer);clearTimeout(live.timer);clearTimeout(live.resyncTimer);live.resyncTimer=0;live.run++;live.sending=false;live.status='offline';   // the footer must not stay on "Saving…" once the link is gone
    const viaApp=fromApp&&state&&state.appId&&reason==='expired';   // a paired phone reconnects through the app, with no scan
    message(t(viaApp?'expiredApp':{ended:'ended',full:'tvFull',denied:'tvDenied'}[reason]||'expired',{tv:tvName()}),'warning',sessionEnded?undefined:{label:t('reconnect',{tv:tvName()}),run:viaApp?reopenInApp:connect});
    if(state){header();updateActions();}else intro();
  }
  function reopenInApp(){location.href='intent://edit?tvId='+encodeURIComponent(state.tvId)+'#Intent;scheme=homeboard;package='+String(state.appId).replace(/[^A-Za-z0-9_.]/g,'')+';end';}
  async function connect(){
    sessionEnded=false;message('');const response=await api('pair',{invitation,tvId:shortcutTV});invitation='';token=response.token;
    if(response.status!=='approved'){   // scanning the code connects at once; only an address typed by hand waits for the TV
      const root=$('editor');for(const dispose of disposers)dispose?.();disposers=[];
      root.replaceChildren(el('h1',t('waiting',{tv:response.tv||tvName()})),el('p',response.code,'pair-code'),el('p',t('match',{code:response.code})),el('p',t('network'),'muted'));
      $('actions').replaceChildren();
    }
    poll();
  }
  async function approved(next){
    if(shortcutTV&&shortcutTV!==next.tvId){token='';throw new Error(t('shortcutWrongTV'));}
    PhoneClock.configureDefaults(next.worldClockDefaults);
    if(state&&state.tvId===next.tvId){
      // The same TV again after a break: what was edited meanwhile on the TV and here are both kept.
      const local=M.opsBetween(state.draft,payload());state=next;draft=M.applyOps(next.draft,local);
    }else{
      state=next;draft=M.clone(next.draft);touchEdit=null;touchEditBase=null;route={name:'overview'};iconCache.clear();live.retry=null;live.mine.clear();live.canUndo=live.canRedo=false;live.status='saved';
    }
    language=next.language==='th'?'th':'en';document.documentElement.lang=language;connected=true;render();followEvents();flush();refreshHistory();
  }
  async function poll(){
    clearTimeout(pollTimer);if(sessionEnded||!token)return;
    try{const result=await api('status');expiry=result.remaining;if(result.who)live.me=result.who;
      if(result.status==='approved'){if(!connected)await approved(await api('state'));else updateActions();pollTimer=setTimeout(poll,connected?8000:10000);}
      else if(result.status==='pending')pollTimer=setTimeout(poll,1200);else disconnect(result.reason==='full'?'full':result.reason==='denied'?'denied':'expired');
    }catch(_){disconnect();}
  }
  async function finish(){await settle();sessionEnded=true;try{if(connected)await api('stop');}finally{disconnect('ended');}}
  window.addEventListener('pagehide',()=>{clearTimeout(live.timer);if(connected&&state)flush();});
  document.addEventListener('visibilitychange',()=>{if(document.visibilityState==='hidden'&&connected&&state)flush();});
  document.addEventListener('focusout',()=>{if(live.stale)setTimeout(()=>{if(live.stale&&!/^(input|textarea|select)$/i.test(document.activeElement?.tagName||'')){live.stale=false;render();}},0);});
  intro();if(invitation)connect().catch(showError);else if(token)poll();
})();
