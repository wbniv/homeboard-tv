'use strict';
/* Pure draft operations shared by the UI and container tests. No transport or DOM state. */
window.PhoneModel = (() => {
  const clone = value => value === undefined ? undefined : JSON.parse(JSON.stringify(value));
  const canonical = value => value && typeof value === 'object'
    ? Array.isArray(value) ? value.map(canonical) : Object.fromEntries(Object.keys(value).sort().map(k => [k, canonical(value[k])])) : value;
  const same = (a, b) => JSON.stringify(canonical(a)) === JSON.stringify(canonical(b));
  const placement = ['page', 'column', 'row', 'width', 'height'];
  const pick = (o, fields) => Object.fromEntries(fields.filter(k => Object.hasOwn(o || {}, k)).map(k => [k, clone(o[k])]));
  function settingsGroups(w) {
    if(w.type==='world_clock')return [{name:'clockPlacesChanged',fields:['places','primary','reference']},...['title','ordering','format','seconds'].map(k=>({name:k,fields:[k]}))];
    const location = w.type === 'rain' ? ['locationSource', 'name', 'latitude', 'longitude']
      : w.type === 'air' ? ['source', 'station', 'location-mode', 'location-name', 'latitude', 'longitude'] : [];
    return [...(location.length ? [{name:'location', fields:location}] : []),
      ...Object.keys(w.settings).filter(k => !location.includes(k)).map(k => ({name:k, fields:[k]}))];
  }
  function gridDiff(base, draft) {
    const changes = [];
    for(const key of new Set([...Object.keys(base.noticeboards||{}),...Object.keys(draft.noticeboards||{})]))if(!same(base.noticeboards?.[key],draft.noticeboards?.[key]))changes.push({kind:'noticeboard',key,before:base.noticeboards?.[key],after:draft.noticeboards?.[key]});
    for(const key of new Set([...Object.keys(base.groceries||{}),...Object.keys(draft.groceries||{})]))if(!same(base.groceries?.[key],draft.groceries?.[key]))changes.push({kind:"grocery",key,before:base.groceries?.[key],after:draft.groceries?.[key]});
    if (!same(pick(base, ['columns','rows']), pick(draft, ['columns','rows']))) changes.push({kind:'grid'});
    if (base.artwork !== draft.artwork) changes.push({kind:'artwork', value:draft.artwork});
    if (!same(base.favorites, draft.favorites)) changes.push({kind:'favorites', before:base.favorites, after:draft.favorites});
    for (const old of base.widgets) if (!draft.widgets.some(w => w.key === old.key)) changes.push({kind:'remove', widget:old});
    for (const w of draft.widgets) {
      const old = base.widgets.find(x => x.key === w.key);
      if (!old) { changes.push({kind:'add', widget:w}); continue; }
      if(!same(old.appearance,w.appearance))changes.push({kind:'appearance',widget:w,before:old.appearance,after:w.appearance});
      if (!same(pick(old, placement), pick(w, placement))) changes.push({kind:'placement', widget:w});
      for (const group of settingsGroups(w)) if (!same(pick(old.settings, group.fields), pick(w.settings, group.fields)))
        changes.push({kind:'setting', widget:w, group:group.name, fields:group.fields, before:pick(old.settings,group.fields), after:pick(w.settings,group.fields)});
    }
    return changes;
  }
  function validPosition(draft, w) {
    if (![...placement.map(k => w[k]), draft.columns, draft.rows].every(Number.isInteger)) return false;
    if (w.page < 0 || w.page > 15 || w.column < 0 || w.row < 0 || w.width < (w.type === 'calendar' ? 2 : 1) || w.height < 1
      || w.column+w.width > draft.columns || w.row+w.height > draft.rows) return false;
    const p=w.presentation,original=draft.widgets.find(other=>other.key===w.key);
    if(w.type==='android'&&p&&original&&(w.width!==p.width||w.height!==p.height)){
      if(!p.horizontal&&w.width!==p.width||!p.vertical&&w.height!==p.height)return false;
      if(draft.columns===p.columns&&draft.rows===p.rows&&(w.width<p.minWidth||w.height<p.minHeight))return false;
    }
    return !draft.widgets.some(other => other.key !== w.key && other.page === w.page && w.column < other.column+other.width
      && w.column+w.width > other.column && w.row < other.row+other.height && w.row+w.height > other.row);
  }
  function validate(draft) {
    if(draft.noticeboards){for(const b of Object.values(draft.noticeboards)){if(!b||typeof b.title!=='string'||!b.title.trim()||b.title.length>120||!Array.isArray(b.notes)||b.notes.length>100||b.notes.some(n=>typeof n.body!=='string'||!n.body.trim()||n.body.length>4000))return {kind:'input'};}}
    if(draft.groceries&&!window.PhoneGrocery.valid(draft.groceries))return {kind:"grocery"};
    if(!window.PhoneClock.valid(draft.headerClock))return {kind:"range",key:HEADER};
    if (!Number.isInteger(draft.columns) || draft.columns < 4 || draft.columns > 24 || !Number.isInteger(draft.rows) || draft.rows < 2 || draft.rows > 24) return {kind:'grid'};
    for (const w of draft.widgets) {
      if (!validPosition(draft,w)) return {kind:'placement', key:w.key};
      const s=w.settings;
      if(w.type==='notice'&&!draft.noticeboards?.[s.boardId])return {kind:'input',key:w.key};
      const a=w.appearance;if(a&&(!['auto','none','pin','home','cup','star','list'].includes(a.icon||'auto')||a.color!==undefined&&!/^#[0-9a-f]{6}$/i.test(a.color)||a.opacity!==undefined&&(!Number.isInteger(a.opacity)||a.opacity<0||a.opacity>100)))return {kind:'input',key:w.key};
      if(w.type==='grocery'&&!draft.groceries?.[s.listId])return {kind:'grocery',key:w.key};
      if(w.type==='world_clock'&&!window.PhoneClock.valid(s))return {kind:'range',key:w.key};
      if (w.type === 'rain' && (![6,12,24,48].includes(s.hours) || !Number.isInteger(s.days) || s.days<0 || s.days>6)) return {kind:'range',key:w.key};
      if (w.type === 'calendar' && (!Number.isInteger(s.holidayLookaheadDays) || s.holidayLookaheadDays<1 || s.holidayLookaheadDays>2147483647)) return {kind:'range',key:w.key};
      if ((w.type === 'rain' && s.locationSource === 'fixed') || (w.type === 'air' && s.source === 'model' && s['location-mode'] === 'manual'))
        if (!Number.isFinite(s.latitude) || Math.abs(s.latitude)>90 || !Number.isFinite(s.longitude) || Math.abs(s.longitude)>180) return {kind:'coordinates',key:w.key};
    }
    return null;
  }
  function move(items, from, to) { const result=[...items]; if(from<0||from>=items.length||to<0||to>=items.length)return result; result.splice(to,0,result.splice(from,1)[0]); return result; }
  function newKey(type, widgets, instances={}) {
    const base='widget:'+type;
    if (!widgets.some(w=>w.key===base) && !Object.hasOwn(instances,base)) return base;
    for(let i=2;i<1000000;i++){const key=base+':'+i;if(!widgets.some(w=>w.key===key)&&!Object.hasOwn(instances,key))return key;}
    throw new Error('No free instance');
  }
  function defaults(type) {
    if(type==='temperature')return {name:'',fahrenheit:false,uv:false};
    if((type==='spectrum'||type==='scope'))return {millis:50,gain:1};
    if(type==='notice')return {boardId:'household'};
    if(type==='grocery')return {listId:'groceries'};
    if(type==='world_clock')return window.PhoneClock.defaults();
    if(type==='rain') return {locationSource:'device',name:'',label:'',hours:24,days:6,inches:false,animation:true};
    if(type==='air') return {source:'model','location-mode':'auto','location-name':'',station:'114'};
    if(type==='calendar')return {enabled:['thai','flowers','buddhist','spain','usa','china'],holidayLookaheadDays:30,flowerWeeks:'BOTH',buddhistWeeks:'BOTH',bangkok:false,thaiNames:false,chinaWorkingDays:false,spanishNational:true,catalunya:true,tarragona:true,tivissa:true};
    return {};
  }
  function freePosition(draft,w,start=0,end=16) {
    for(let page=start;page<end;page++)for(let row=0;row<=draft.rows-w.height;row++)for(let column=0;column<=draft.columns-w.width;column++) {
      const next={...w,page,row,column};if(validPosition(draft,next))return next;
    }
    throw new Error('noRoom');
  }
  /** Adds a widget on the first page with room, or only on {@code page} when one is given (a page one past the last is a new page). */
  function add(draft,type,instances={},page) {
    if(type==='notice'){draft.noticeboards??={household:{title:'Household messages',notes:[]}};}
    if(type==='grocery'){draft.groceries??=window.PhoneGrocery.defaults();if(!draft.groceries.groceries)draft.groceries.groceries=window.PhoneGrocery.emptyList("groceries");}
    if(['calendar','favorites','timer'].includes(type)){const existing=draft.widgets.find(w=>w.type===type);if(existing)return existing;}
    const key=['calendar','favorites','timer'].includes(type)?'widget:'+type:newKey(type,draft.widgets,instances);
    const size=((type==='spectrum'||type==='scope')||type==='notice')?{width:3,height:2}:(type==='timer'||type==='podcast')?{width:2,height:1}:type==='grocery'?{width:4,height:2}:type==='world_clock'?window.PhoneClock.defaultSize():{width:type==='calendar'?2:1,height:1};
    const w=freePosition(draft,{key,type,width:Math.min(draft.columns,size.width),height:Math.min(draft.rows,size.height),settings:defaults(type),appearance:{icon:'auto'}},page===undefined?0:page,page===undefined?16:page+1);draft.widgets.push(w);return w;
  }
  function recommended(draft,instances={},chosen={}) {
    const result=clone(draft); result.columns=8; result.rows=4;
    const selected=['rain','calendar','air','favorites'].map(type => result.widgets.find(w=>w.key===chosen[type]) || result.widgets.find(w=>w.type===type)
      || {key:['calendar','favorites','timer'].includes(type)?'widget:'+type:newKey(type,result.widgets,instances),type,settings:defaults(type),appearance:{icon:'auto'}});
    const shapes=[[0,0,8,1],[0,1,5,2],[5,1,3,2],[0,3,8,1]],extras=result.widgets.filter(w=>!selected.some(s=>s.key===w.key));
    result.widgets=selected.map((w,i)=>({...w,page:0,column:shapes[i][0],row:shapes[i][1],width:shapes[i][2],height:shapes[i][3]}));
    for(const w of extras)result.widgets.push(freePosition(result,{...w,width:Math.min(w.width,8),height:Math.min(w.height,4)},1));
    return result;
  }
  const HEADER='control:world-clock';
  const headerWidget=draft=>({key:HEADER,type:'world_clock',fixed:true,page:0,column:0,row:0,width:1,height:1,settings:draft.headerClock,appearance:draft.headerAppearance});
  const wrapped=draft=>({...draft,widgets:[...draft.widgets,headerWidget(draft)]});
  function unwrapped(draft){const header=draft.widgets.find(w=>w.key===HEADER);return {...draft,headerClock:header.settings,headerAppearance:header.appearance,widgets:draft.widgets.filter(w=>w.key!==HEADER)};}
  function diff(base,draft){return gridDiff(wrapped(base),wrapped(draft));}
  /* Live changes (docs/plans/2026-12-12-live-sync-multi-client.md): a draft difference as path operations, and the same
     operations applied to a draft. Paths are arrays of strings: ["widgets",KEY,"settings","hours"], ["columns"]. Arrays are
     leaves (set whole); objects are walked, so two devices changing different fields of one widget do not collide. */
  const TOP=['columns','rows','artwork','favorites','headerClock','headerAppearance','groceries','noticeboards'];
  const isObject=v=>v!==null&&typeof v==='object'&&!Array.isArray(v);
  /* A list of records that each have a unique string id (grocery items, notice-board messages) is merged record by record. */
  const withIds=list=>Array.isArray(list)&&list.every(x=>isObject(x)&&typeof x.id==='string'&&x.id)&&new Set(list.map(x=>x.id)).size===list.length;
  /** True when the new list is the old one with some records removed or changed and new ones added at the end, in the same order. */
  function mergeable(x,y){
    if(!withIds(x)||!withIds(y))return false;
    const old=new Set(x.map(r=>r.id)),kept=y.filter(r=>old.has(r.id)),added=y.slice(kept.length);
    if(added.some(r=>old.has(r.id)))return false;
    const order=x.filter(r=>y.some(n=>n.id===r.id));
    return kept.length===order.length&&kept.every((r,i)=>r.id===order[i].id);
  }
  function opsBetween(a,b){
    const ops=[];
    const walk=(path,x,y)=>{
      if(same(x,y))return;
      if(y===undefined){ops.push({op:'remove',path});return;}
      if(isObject(x)&&isObject(y)){
        for(const k of Object.keys(x))if(!Object.hasOwn(y,k))ops.push({op:'remove',path:[...path,k]});
        for(const k of Object.keys(y)){if(!Object.hasOwn(x,k))ops.push({op:'set',path:[...path,k],value:clone(y[k])});else walk([...path,k],x[k],y[k]);}
        return;
      }
      if(Array.isArray(x)&&Array.isArray(y)&&mergeable(x,y)){
        const now=new Map(y.map(r=>[r.id,r])),was=new Map(x.map(r=>[r.id,r]));
        for(const r of x)if(!now.has(r.id))ops.push({op:'remove',path:[...path,r.id]});
        for(const r of y){if(!was.has(r.id))ops.push({op:'set',path:[...path,r.id],value:clone(r)});else walk([...path,r.id],was.get(r.id),r);}
        return;
      }
      ops.push({op:'set',path,value:clone(y)});
    };
    for(const k of TOP)walk([k],a[k],b[k]);
    if(!same(a.touchLayout,b.touchLayout)&&b.touchLayout!==undefined)ops.push({op:'set',path:['touchLayout'],value:clone(b.touchLayout),expect:clone(a.touchLayout)});
    const before=new Map(a.widgets.map(w=>[w.key,w])),after=new Map(b.widgets.map(w=>[w.key,w]));
    for(const key of before.keys())if(!after.has(key))ops.push({op:'remove',path:['widgets',key]});
    for(const [key,w] of after){
      const old=before.get(key);
      if(!old||old.type!==w.type)ops.push({op:'set',path:['widgets',key],value:clone(w)});else walk(['widgets',key],old,w);
    }
    return ops;
  }
  /** Makes {@code target} equal {@code value} in place, keeping every object that is already right so open forms hold on to theirs. */
  function assign(target,value){
    for(const k of Object.keys(target))if(!Object.hasOwn(value,k))delete target[k];
    for(const k of Object.keys(value)){
      if(same(target[k],value[k]))continue;
      if(isObject(target[k])&&isObject(value[k]))assign(target[k],value[k]);else target[k]=clone(value[k]);
    }
  }
  /* One step into a container: an object member by name, or an array record by id. */
  const stepInto=(parent,name)=>Array.isArray(parent)?parent.find(r=>isObject(r)&&r.id===name):isObject(parent)?parent[name]:undefined;
  /** Applies operations to a copy of a draft (or to the draft itself with inPlace, so open forms keep their objects). A step whose target is gone is skipped, never an error: the TV is the judge. */
  function applyOps(draft,ops,inPlace=false){
    const result=inPlace?draft:clone(draft);
    for(const op of ops){
      const path=op.path;let parent,rest;
      if(path[0]==='widgets'){
        const i=result.widgets.findIndex(w=>w.key===path[1]);
        if(path.length===2){
          if(op.op==='remove'){if(i>=0)result.widgets.splice(i,1);}
          else if(i>=0){if(inPlace)assign(result.widgets[i],op.value);else result.widgets[i]=clone(op.value);}else result.widgets.push(clone(op.value));
          continue;
        }
        if(i<0)continue;parent=result.widgets[i];rest=path.slice(2);
      }else{parent=result;rest=path;}
      for(const k of rest.slice(0,-1))parent=stepInto(parent,k);
      const name=rest[rest.length-1];
      if(Array.isArray(parent)){
        const at=parent.findIndex(r=>isObject(r)&&r.id===name);
        if(op.op==='remove'){if(at>=0)parent.splice(at,1);}else if(at>=0){if(inPlace)assign(parent[at],op.value);else parent[at]=clone(op.value);}else parent.push(clone(op.value));
      }else if(isObject(parent)){
        if(op.op==='remove')delete parent[name];
        else if(inPlace&&isObject(parent[name])&&isObject(op.value))assign(parent[name],op.value);
        else if(!same(parent[name],op.value))parent[name]=clone(op.value);
      }
    }
    return result;
  }
  return {HEADER,headerWidget,clone,same,diff,validPosition,validate,move,add,newKey,recommended,opsBetween,applyOps};
})();
