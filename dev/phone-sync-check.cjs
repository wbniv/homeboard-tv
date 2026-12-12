/* The paired phone follows the TV (Will, 2026-12-12: "app and TV are not in sync": he deleted widgets with the TV remote
   and the phone kept showing them). Real editor in a browser against a fake TV whose revision moves:
   1. a widget removed on the TV disappears from the phone's list with no tap, within a few poll intervals;
   2. a phone that is busy typing in a field is left alone until the field loses focus;
   3. an unchanged revision never reloads the state (no /api/state call after the first).
   Container: node dev/phone-sync-check.cjs. Host, no Playwright image:
   ROOT=$PWD CHROME=/usr/bin/google-chrome node dev/phone-sync-check.cjs */
const ROOT=process.env.ROOT||'/workspace',CHROME=process.env.CHROME;
const {chromium,devices}=require(ROOT+'/artifacts/phone-browser/node_modules/playwright');
const http=require('http'),fs=require('fs'),assert=require('assert'),initial=require('./phone-fixture.cjs');
const root=ROOT+'/launcher/app/src/main/assets/phone';
let state,stateCalls=0;
const server=http.createServer(async(req,res)=>{
 if(req.method==='GET'){const p=new URL(req.url,'http://x').pathname,file=p==='/'?'index.html':p.slice(1);
  if(!/^[a-z.]+$/.test(file)||!fs.existsSync(root+'/'+file)){res.writeHead(404).end();return;}
  res.setHeader('Content-Type',file.endsWith('.html')?'text/html':file.endsWith('.js')?'text/javascript':'text/css');res.end(fs.readFileSync(root+'/'+file));return;}
 let data='';for await(const c of req)data+=c;res.setHeader('Content-Type','application/json');
 if(req.url==='/api/state')stateCalls++;
 const r={'/api/pair':{token:'fixture',code:'123456',tv:state.tv},
  '/api/status':{status:'approved',remaining:800000,revision:state.revision,tvId:state.tvId},'/api/state':state}[req.url]||{ok:true};
 res.end(JSON.stringify(r));});
const fresh=()=>({...structuredClone(initial),tvId:'sync-tv',instances:{'widget:rain':1}});
const keys=page=>page.locator('.widget-list .widget-row').evaluateAll(rows=>rows.map(r=>r.textContent));
(async()=>{await new Promise(r=>server.listen(0,'127.0.0.1',r));const url='http://127.0.0.1:'+server.address().port;
 state=fresh();
 const browser=await chromium.launch(CHROME?{executablePath:CHROME}:{});
 try{
  const page=await browser.newPage({...devices['Pixel 7']});page.setDefaultTimeout(12000);const errors=[];page.on('pageerror',e=>errors.push(e.message));
  await page.goto(url+'/#fixture');await page.locator('.widget-list .widget-row').first().waitFor();
  const before=await keys(page);assert(before.length>=2,'fixture has several widgets');
  // 4. Nothing changed on the TV: the phone must not reload state on its own.
  const callsAtStart=stateCalls;await page.waitForTimeout(9000);   // two poll intervals of idle, the point of the check
  assert.equal(stateCalls,callsAtStart,'an unchanged TV revision never reloads the state');
  // 1. The TV loses its last widget and bumps its revision, as a delete with the remote does.
  const removed=state.draft.widgets.pop();state.revision++;
  await page.waitForFunction(n=>document.querySelectorAll('.widget-list .widget-row').length===n,before.length-1);
  assert.match(await page.locator('#message').innerText(),/changed on the TV/,'the phone says why the list changed');
  console.log('removed on the TV:',removed.key,'· phone now lists',(await keys(page)).length,'of',before.length);
  // 3. A focused text field is not rebuilt under the user's fingers.
  state.revision++;state.draft.widgets.pop();
  const field=page.locator('#editor input, #editor textarea, #editor select').first();
  if(await field.count()){await field.focus();await page.waitForTimeout(9000);
   assert.equal(await page.locator('.widget-list .widget-row').count(),before.length-1,'a focused field delays the refresh');
   await field.blur();}
  await page.waitForFunction(n=>document.querySelectorAll('.widget-list .widget-row').length===n,before.length-2);
  assert.deepEqual(errors,[]);
  console.log('chromium: removal on the TV reaches the phone with no tap; idle polls never reload; focused field waits; passed');
 }finally{await browser.close();server.close();}
})().catch(e=>{console.error(e);server.closeAllConnections();server.close();process.exitCode=1;});
