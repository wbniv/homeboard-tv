'use strict';
// Draft search/feed input belongs to the paired device, never to layout serialization.
window.PhonePodcasts={drafts:new Map(),render(parent,c){
 const {state,el,button,note,field,t,api,disposers}=c;
 const key=state.tvId;let draft=this.drafts.get(key);if(!draft){draft={query:'',url:'',mode:'discover'};this.drafts.set(key,draft);}
 let closed=false,busy=false;disposers.push(()=>closed=true);
 note(parent,t('pcTarget',{tv:state.tv}));note(parent,t('pcImmediate'));
 const status=el('p');status.setAttribute('role','status');parent.append(status);
 const results=el('div'),preview=el('section'),searchPane=el('section'),feedPane=el('section'),tabs=el('div','', 'actions');
 const discover=button(t('pcDiscover'),()=>{draft.mode='discover';showMode();}),known=button(t('pcFeed'),()=>{draft.mode='feed';showMode();});tabs.setAttribute('role','tablist');for(const b of [discover,known])b.setAttribute('role','tab');tabs.append(discover,known);parent.append(tabs,searchPane,feedPane);
 function showMode(){searchPane.hidden=draft.mode==='feed';feedPane.hidden=draft.mode!=='feed';discover.setAttribute('aria-selected',String(draft.mode!=='feed'));known.setAttribute('aria-selected',String(draft.mode==='feed'));}

 async function run(action){if(busy||closed)return;busy=true;status.textContent=t('pcLoading');try{await action();}catch(e){if(!closed)status.textContent=e.message||t('pcError');}finally{busy=false;}}
 async function load(url){await run(async()=>{const f=await api('podcast-preview',{url});if(closed)return;draft.preview=f;draft.mode='feed';showMode();showPreview();status.textContent='';});}
 function showPreview(){preview.replaceChildren();const f=draft.preview;if(!f)return;preview.append(el('h3',f.title));note(preview,f.url);note(preview,t('pcCount',{count:f.count}));for(const title of f.episodes)note(preview,title);
  preview.append(button(t('pcSubscribe',{tv:state.tv}),()=>run(async()=>{const result=await api('podcast-subscribe',{token:f.token});if(closed)return;draft.preview=null;showPreview();status.textContent=t('pcSubscribed',{title:result.title,tv:state.tv});})),button(t('pcCancel'),()=>{draft.preview=null;showPreview();status.textContent='';}));}
 const q=field(searchPane,t('pcQuery'),draft.query,v=>draft.query=v,'search',{maxLength:120});note(searchPane,t('pcProvider'));
 const search=()=>run(async()=>{const r=await api('podcast-search',{query:q.value});if(closed)return;results.replaceChildren();if(!r.shows.length)note(results,t('pcNoResults'));for(const show of r.shows){const row=el('section');row.append(el('h3',show.title));note(row,show.author);row.append(button(t('pcPreview'),()=>{draft.url=show.feed;url.value=show.feed;return load(show.feed);}));if(show.catalog){const link=el('a',t('pcCatalog'));link.href=show.catalog;link.target='_blank';link.rel='noopener noreferrer';row.append(link);}results.append(row);}status.textContent='';});
 searchPane.append(button(t('pcSearch'),search),results);q.addEventListener('keydown',e=>{if(e.key==='Enter'){e.preventDefault();search();}});
 const url=field(feedPane,t('pcAddress'),draft.url,v=>draft.url=v,'url',{maxLength:2048});feedPane.append(button(t('pcPreview'),()=>load(url.value)),preview);showMode();showPreview();
}};
