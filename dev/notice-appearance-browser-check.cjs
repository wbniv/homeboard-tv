/* Container-only real Chromium/WebKit touch UI acceptance with a controlled JSON API. */
const {chromium,webkit,devices}=require('/workspace/artifacts/phone-browser/node_modules/playwright');
const http=require('http'),fs=require('fs'),assert=require('assert'),initial=require('./phone-fixture.cjs');
const root='/workspace/launcher/app/src/main/assets/phone';let state,prior,applied,previewed,conflict=false,unknown=false;const receipts=new Map();
const server=http.createServer(async(req,res)=>{res.setHeader('Content-Type','application/json');if(req.method==='GET'){
const pathname=new URL(req.url,'http://fixture').pathname;const file=pathname==='/'?'index.html':pathname.slice(1);
if(!['index.html','editor.js','editor.css','model.js','strings.js','drag.js','clock.js','grocery.js','podcasts.js','timers.js'].includes(file)){res.writeHead(404).end();return;}
res.setHeader('Content-Type',file.endsWith('.html')?'text/html':file.endsWith('.js')?'text/javascript':'text/css');res.end(fs.readFileSync(root+'/'+file));return;}
let data='';for await(const chunk of req)data+=chunk;const body=JSON.parse(data||'{}');let result={};switch(req.url){
case '/api/pair':if(body.tvId&&body.tvId!==state.tvId){res.writeHead(422).end(JSON.stringify({field:'tvId',error:'This shortcut belongs to another TV.'}));return;}result={token:'fixture',code:'123456',tv:state.tv};break;
case '/api/status':result={status:'approved',remaining:800000};break;
case '/api/state':result=state;break;
case '/api/icon':case '/api/touch':case '/api/stop':case '/api/cancel-preview':result={ok:true};break;
case '/api/preview':previewed=body;result={ok:true};break;
case '/api/operation':result={status:receipts.has(body.operation)?'committed':'unknown'};break;
case '/api/apply':if(conflict){conflict=false;res.writeHead(422).end(JSON.stringify({field:'revision',error:'Revision changed'}));return;}
if(!receipts.has(body.operation)){prior=structuredClone(state);applied=body;state={...state,draft:body.draft,revision:state.revision+1,undo:'Phone changes'};receipts.set(body.operation,true);}result=state;if(unknown){unknown=false;req.socket.destroy();return;}break;
case '/api/undo':state={...prior,revision:state.revision+1};result=state;break;
case '/api/podcast-preview':result={token:'preview',title:'Phone feed',url:body.url,count:1,episodes:['Latest episode']};break;
case '/api/podcast-subscribe':result={subscribed:true,title:'Phone feed',url:'https://example.com/feed'};break;
case '/api/lookup':result={places:[{name:'Bangkok',latitude:13.75,longitude:100.5}]};break;
default:res.writeHead(404).end('{}');return;}res.end(JSON.stringify(result));});
(async()=>{await new Promise(resolve=>server.listen(0,'0.0.0.0',resolve));const url='http://127.0.0.1:'+server.address().port;
for(const [engine,name] of [[chromium,'chromium'],[webkit,'webkit']]){
 state={...structuredClone(initial),tvId:'notice-tv',instances:{}};state.draft.widgets.push({key:'widget:trello',type:'trello',page:2,column:0,row:0,width:3,height:2,settings:{listId:''},appearance:{icon:'auto'}});receipts.clear();applied=null;const browser=await engine.launch(),page=await browser.newPage({viewport:{width:390,height:844}});const errors=[];page.on('pageerror',e=>errors.push(e.message));await page.goto(url+'/#fixture');await page.locator('.widget-list .widget-row').first().waitFor();
 const click=name=>page.getByRole('button',{name,exact:true}).click();
 await click('+ Add widget');await click('+ Household noticeboard');
 await page.getByLabel('Message',{exact:true}).count().then(n=>assert.equal(n,0));await click('Add message');await page.getByLabel('Message',{exact:true}).fill('อาหารอยู่ในตู้เย็น\nDinner in fridge <script>plain text</script>');
 await page.getByLabel('Pinned',{exact:true}).check();await page.getByText('Widget appearance',{exact:true}).click();await page.getByLabel('Header icon',{exact:true}).selectOption('cup');await page.getByLabel('Use dashboard opacity',{exact:true}).uncheck();await page.getByLabel('Background opacity',{exact:true}).fill('50');await page.getByLabel('Use dashboard color',{exact:true}).uncheck();await page.getByLabel('Background color · #RRGGBB',{exact:true}).fill('#abcdef');
 assert.equal(applied,null,'Edits are drafts until Update TV');assert.equal(await page.locator('script:not([src])').count(),0);assert(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth));
 await click('Update '+state.tv);await page.waitForFunction(()=>document.body.innerText.includes('Updated'));assert(applied);const n=applied.draft.widgets.find(w=>w.type==='notice');assert.equal(n.appearance.icon,'cup');assert.equal(n.appearance.opacity,50);assert.equal(n.appearance.color,'#ABCDEF');assert.equal(applied.draft.noticeboards.household.notes[0].pinned,true);assert.match(applied.draft.noticeboards.household.notes[0].body,/อาหาร/);assert.equal(state.draft.widgets.find(w=>w.type==='rain').appearance.opacity,undefined);
 await page.reload();await click('Start editing');await page.locator('.widget-list .widget-row').first().waitFor();const notice=page.locator('.widget-list .widget-row').filter({hasText:'Household noticeboard'});await notice.click();assert.match(await page.getByLabel('Message',{exact:true}).inputValue(),/Dinner in fridge/);await click('Archive');await page.getByText('Archived messages',{exact:true}).click();await click('Restore message');
 await page.getByText('Widget appearance',{exact:true}).click();await click('Use defaults');assert.equal(await page.getByLabel('Use dashboard opacity',{exact:true}).isChecked(),true);assert.equal(await page.getByLabel('Header icon',{exact:true}).inputValue(),'auto');
 await click('‹ Back');await page.locator('.widget-list .widget-row').filter({hasText:'Trello'}).click();await page.getByLabel('Trello display',{exact:true}).selectOption('shopping');await click('Update '+state.tv);await page.getByText('Updated '+state.tv,{exact:true}).waitFor();assert.equal(state.draft.widgets.find(w=>w.type==='trello').settings.listId,'shopping');await click('‹ Back');await page.getByRole('button',{name:/World clock · Fixed/}).click();await page.getByText('Widget appearance',{exact:true}).click();await page.getByLabel('Header icon',{exact:true}).selectOption('cup');await click('Update '+state.tv);await page.getByText('Updated '+state.tv,{exact:true}).waitFor();assert.equal(state.draft.headerAppearance.icon,'cup');await click('Use defaults');await click('Update '+state.tv);await page.getByText('Updated '+state.tv,{exact:true}).waitFor();assert.equal(state.draft.headerAppearance.icon,'auto');assert.deepEqual(errors,[]);await browser.close();console.log(name+': notice add/edit/pin/archive/restore, draft boundary, isolated appearance and defaults passed');
}
server.close();})().catch(e=>{console.error(e);server.close();process.exit(1)});
