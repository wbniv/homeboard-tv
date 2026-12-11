/* The paired-phone overview shows every page of the dashboard (Will, 2026-12-11: "phone editor only shows 1 page of the
   dashboard"). Real editor in a browser against a fake TV: a draft with widgets on pages 1 to 4 shows four schematics
   captioned "Page n of 4", each holding exactly its page's tiles; a tile on page 3 opens that widget; Thai and 320 px
   hold; a single-page draft still shows one schematic with no caption; Arrange and "Use layout" still work.
   Container: node dev/phone-pages-check.cjs. Host, no Playwright image: ROOT=$PWD CHROME=/usr/bin/google-chrome node dev/phone-pages-check.cjs */
const ROOT=process.env.ROOT||'/workspace',CHROME=process.env.CHROME;
const {chromium,webkit,devices}=require(ROOT+'/artifacts/phone-browser/node_modules/playwright');
const http=require('http'),fs=require('fs'),assert=require('assert'),initial=require('./phone-fixture.cjs');
const root=ROOT+'/launcher/app/src/main/assets/phone',out=ROOT+'/artifacts/phone-pages';fs.mkdirSync(out,{recursive:true});
let state;
const server=http.createServer(async(req,res)=>{
 if(req.method==='GET'){const p=new URL(req.url,'http://x').pathname,file=p==='/'?'index.html':p.slice(1);
  if(!/^[a-z.]+$/.test(file)||!fs.existsSync(root+'/'+file)){res.writeHead(404).end();return;}
  res.setHeader('Content-Type',file.endsWith('.html')?'text/html':file.endsWith('.js')?'text/javascript':'text/css');res.end(fs.readFileSync(root+'/'+file));return;}
 let data='';for await(const c of req)data+=c;res.setHeader('Content-Type','application/json');
 const r={'/api/pair':{token:'fixture',code:'123456',tv:state.tv},'/api/status':{status:'approved',remaining:800000},'/api/state':state}[req.url]||{ok:true};
 res.end(JSON.stringify(r));});
function fourPages(){
 const s={...structuredClone(initial),tvId:'pages-tv',instances:{'widget:rain':1}};
 const w=s.draft.widgets;   // rain, calendar, air, favorites on page 1 in the fixture
 w.find(x=>x.key==='widget:air').page=1;w.find(x=>x.key==='widget:calendar').page=2;w.find(x=>x.key==='widget:favorites').page=3;
 return s;
}
(async()=>{await new Promise(r=>server.listen(0,'127.0.0.1',r));const url='http://127.0.0.1:'+server.address().port;
for(const [engine,profile,name]of (CHROME?[[chromium,devices['Pixel 7'],'chromium']]:[[chromium,devices['Pixel 7'],'chromium'],[webkit,devices['iPhone 13'],'webkit']])){
 state=fourPages();
 const browser=await engine.launch(CHROME?{executablePath:CHROME}:{});try{const page=await browser.newPage({...profile});page.setDefaultTimeout(7000);const errors=[];page.on('pageerror',e=>errors.push(e.message));
 await page.goto(url+'/#fixture');await page.locator('.widget-list .widget-row').first().waitFor();
 const grids=page.locator('#editor .dashboard-diagram');
 assert.equal(await grids.count(),4,'one schematic per page');
 for(let i=0;i<4;i++)await page.getByRole('heading',{name:'Page '+(i+1)+' of 4',exact:true}).waitFor();
 const keys=await grids.evaluateAll(gs=>gs.map(g=>[...g.querySelectorAll('[data-widget-key]')].map(t=>t.dataset.widgetKey)));
 assert.deepEqual(keys,[['widget:rain'],['widget:air'],['widget:calendar'],['widget:favorites']],'each page holds its own tiles');
 assert.deepEqual(await grids.evaluateAll(gs=>gs.map(g=>g.getAttribute('aria-label'))),['Page 1','Page 2','Page 3','Page 4']);
 await page.screenshot({path:out+'/'+name+'-four-pages.png',fullPage:true});
 // A tile on page 3 opens that widget.
 await grids.nth(2).locator('[data-widget-key="widget:calendar"] button').click();
 await page.locator('#heading h1').filter({hasNotText:'Overview'}).waitFor();
 assert.match(await page.locator('#heading h1').innerText(),/Calendar|ปฏิทิน/,'tapping a page-3 tile edits that widget');
 await page.getByRole('button',{name:'‹ Back',exact:true}).click();await grids.first().waitFor();
 // Arrange still lists every page, and Use layout still works with several pages.
 await page.getByRole('button',{name:'Arrange dashboard',exact:true}).click();
 const options=await page.locator('#editor select').first().locator('option').allInnerTexts();
 assert.deepEqual(options,['Page 1','Page 2','Page 3','Page 4']);
 await page.getByRole('button',{name:'Use recommended layout',exact:true}).click();
 await page.getByRole('button',{name:'Use this layout in my draft',exact:true}).click();
 await page.locator('#editor .dashboard-diagram').first().waitFor();
 assert.equal(await page.locator('#editor select').first().inputValue(),'0','Use layout opens Arrange on page 1');
 await page.getByRole('button',{name:'‹ Back',exact:true}).click();await page.locator('.widget-list .widget-row').first().waitFor();
 assert.equal(await grids.count(),1,'the recommended layout fits on one page, so one schematic and no caption');
 assert.equal(await page.locator('#editor .diagram-page').count(),0);
 // Thai and 320 px with four pages again.
 state=fourPages();state.language='th';
 const thai=await browser.newPage({...profile,viewport:{width:320,height:640}});thai.setDefaultTimeout(7000);thai.on('pageerror',e=>errors.push(e.message));   // a fresh tab: no draft kept from above
 await thai.goto(url+'/#fixture');await thai.locator('.widget-list .widget-row').first().waitFor();
 for(let i=0;i<4;i++)await thai.getByRole('heading',{name:'หน้า '+(i+1)+' จาก 4',exact:true}).waitFor();
 assert(await thai.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),'no horizontal overflow at 320 px');
 await thai.screenshot({path:out+'/'+name+'-th-320.png',fullPage:true});
 assert.deepEqual(errors,[]);
 console.log(name+': four pages captioned and filled, page-3 tile opens its widget, Arrange pages, Use layout, single page unchanged, Thai and 320 px passed');
 }finally{await browser.close();}
}
server.close();})().catch(e=>{console.error(e);server.closeAllConnections();server.close();process.exitCode=1;});
