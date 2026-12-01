const {chromium,webkit,devices}=require('/workspace/artifacts/phone-browser/node_modules/playwright');
const fs=require('fs'),assert=require('assert'),{createDecipheriv,createHmac}=require('crypto');
const dir='/workspace/enrollment/trello/',secret=Buffer.alloc(32,42),sid=Buffer.alloc(16,21),base=b=>b.toString('base64url');
(async()=>{for(const engine of [chromium,webkit]){
 const browser=await engine.launch({headless:true}),context=await browser.newContext({...devices['Pixel 7']}),page=await context.newPage();let captured;
 await page.route('**/*',async route=>{
  const u=new URL(route.request().url());
  if(u.hostname==='setup.example'){
   const file=u.pathname.endsWith('.js')?u.pathname.split('/').pop():u.pathname.endsWith('.css')?'setup.css':'index.html';
   const body=file==='config.js'?"window.HOMEBOARD_TRELLO_API_KEY='abcdefgh';":fs.readFileSync(dir+file,'utf8');
   return route.fulfill({status:200,contentType:file.endsWith('.js')?'text/javascript':file.endsWith('.css')?'text/css':'text/html',body});
  }
  if(u.hostname==='api.trello.com'){
   const headers={'access-control-allow-origin':'https://setup.example','access-control-allow-methods':'GET, OPTIONS','access-control-allow-headers':'authorization'};
   if(route.request().method()==='OPTIONS')return route.fulfill({status:200,headers});
   return route.fulfill({status:200,headers,contentType:'application/json',body:'[{"id":"123456789012345678901234","name":"Fixture board"}]'});
  }
  if(u.hostname==='192.168.1.10'){
   if(route.request().method()==='OPTIONS')return route.fulfill({status:200,headers:{'access-control-allow-origin':'https://setup.example','access-control-allow-methods':'POST, OPTIONS','access-control-allow-headers':'content-type'}});
   if(u.pathname==='/status'){const q=JSON.parse(route.request().postData()),key=createHmac('sha256',secret).update('homeboard-trello-status-v1').digest();const signature=base(createHmac('sha256',key).update(`reply|${q.session}|${q.nonce}|connected`).digest());return route.fulfill({status:200,headers:{'access-control-allow-origin':'https://setup.example'},contentType:'application/json',body:JSON.stringify({state:'connected',signature})});}
   captured=route.request().postData();return route.fulfill({status:200,headers:{'access-control-allow-origin':'https://setup.example'},body:'{"status":"received"}'});
  }
  return route.abort();
 });
 const hash=new URLSearchParams({session:base(sid),secret:base(secret),device:'http://192.168.1.10:8765/enroll'});
 await page.goto('https://setup.example/#'+hash);await page.waitForSelector('#authorize:visible');
 await page.goto('https://setup.example/#token=12345678');await page.reload();await page.waitForSelector('#choose:visible',{timeout:10000});
 await page.waitForSelector('#boards:visible');assert(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth));if(engine===chromium){await page.evaluate(()=>window.scrollTo(0,0));await page.screenshot({path:'/workspace/docs/plans/2026-11-23-trello-board-widget/phone-setup-fixture.png',fullPage:true});}await page.fill('#board','https://trello.com/b/FqLtsSHz/todo');await page.selectOption('#boards','123456789012345678901234');assert.equal(await page.inputValue('#board'),'');await page.click('#send');
 await page.waitForFunction(()=>/Connected\.|No confirmation|Couldn’t confirm/.test(document.querySelector('#status').textContent),null,{timeout:10000});
 const status=await page.locator('#status').textContent();
 if(status.includes("No confirmation")){assert.equal(engine,webkit);console.log('LIMIT WebKit blocked HTTPS-to-local-HTTP handoff; fallback required');await browser.close();continue;}
 assert(status.includes('Connected.'));const payload=JSON.parse(captured);assert(!captured.includes('12345678'));const encrypted=Buffer.from(payload.ciphertext,'base64url');
 const d=createDecipheriv('aes-256-gcm',secret,Buffer.from(payload.iv,'base64url'));d.setAAD(sid);d.setAuthTag(encrypted.subarray(-16));assert.equal(JSON.parse(Buffer.concat([d.update(encrypted.subarray(0,-16)),d.final()])).board,'123456789012345678901234');
 console.log('PASS',engine.name(),'phone page and encrypted fixture handoff');await browser.close();
 }})().catch(e=>{console.error(e);process.exit(1)});
