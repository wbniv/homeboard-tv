const {chromium}=require('/workspace/artifacts/phone-browser/node_modules/playwright');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const base='/workspace/docs/plans/2026-12-08-touch-interface-second-pass';
(async()=>{
 const browser=await chromium.launch();
 const page=await browser.newPage({viewport:{width:1440,height:1200}});
 const errors=[];page.on('pageerror',e=>errors.push(e.message));
 await page.goto('file://'+base+'/index.html');
 const state=id=>page.evaluate(id=>JSON.parse(JSON.stringify(states[id])),id);
 const action=(id,a)=>page.locator('#'+id+` [data-act="${a}"]`).first().click();
 const scenario=n=>page.evaluate(n=>scenario(n),n);
 // Exercise actual pointer events on the native card, not just the state function.
 for(const id of ['phone','tablet']){
  const native=page.locator('#'+id+' .metric').first();const r=await native.boundingBox();
  await page.mouse.move(r.x+r.width-15,r.y+12);await page.mouse.down();await page.mouse.move(r.x+15,r.y+12,{steps:12});await page.mouse.up();
  assert.equal((await state(id)).page,1);
  await action(id,'page:0');assert.equal((await state(id)).page,0);
  await action(id,'apps');await page.locator('#'+id+' input').fill('VLC');
  assert.equal(await page.locator('#'+id+' [data-app]:visible').count(),1);
  await action(id,'settings');await page.evaluate(id=>act(id,'section:Appearance'),id);
  await page.evaluate(id=>act(id,'return'),id);
  assert.equal((await state(id)).screen,'apps');assert.equal((await state(id)).appsQuery,'VLC');
  await action(id,'home');assert.equal((await state(id)).page,0);
 }
 await scenario('arrange');
 for(const id of ['phone','tablet']){
  await action(id,'size:Wide');await action(id,'reorder:0');
  await action(id,'cancel-edit');assert.equal((await state(id)).screen,'discard');
  await action(id,'keep-editing');assert.equal((await state(id)).size,'Wide');
  await action(id,'cancel-edit');await action(id,'discard');assert.equal((await state(id)).size,'Regular');
 }
 await scenario('arrange');
 // Drag by the dedicated handle; a reorder affects the draft only until Done.
 const from=await page.locator('#phone [data-drag-handle="0"]').boundingBox();
 const to=await page.locator('#phone [data-drag-card="1"]').boundingBox();
 await page.mouse.move(from.x+24,from.y+24);await page.mouse.down();await page.mouse.move(to.x+60,to.y+50,{steps:10});await page.mouse.up();
 assert.equal((await state('phone')).order[0],'Podcasts');assert.equal((await state('phone')).savedOrder[0],'Rain');
 await action('phone','done-edit');assert.equal((await state('phone')).savedOrder[0],'Podcasts');
 await scenario('library');await page.locator('#phone select').selectOption('Up First');
 await action('phone','home');await page.evaluate(()=>act('phone','detail:Podcasts'));
 assert.equal((await state('phone')).selectedShow,'Up First');assert.equal((await state('phone')).playing,false);
 await scenario('discovery');await page.locator('#phone input').fill('NPR');await action('phone','search');
 assert.equal((await state('phone')).subscribed,false);await action('phone','preview-feed');
 assert.equal((await state('phone')).subscribed,false);await action('phone','subscribe');assert.equal((await state('phone')).playing,false);
 await scenario('provider');const before=(await state('phone')).page;
 await action('phone','provider-tap');assert.equal((await state('phone')).providerCount,1);assert.equal((await state('phone')).page,before);
 await scenario('phone-editor');await action('phone','preview-feed');assert(await page.locator('#phone .browser-id').isVisible());
 await action('phone','preview-back');assert.equal((await state('phone')).remote,true);
 await page.evaluate(()=>{for(const id of ['phone','tablet'])states[id]=fresh();});
 for(const [s,n] of [['home','dashboard'],['settings','settings'],['appearance','appearance'],['actions','widget-actions'],['arrange','arrange'],['picker','add-widget'],['library','podcasts'],['discovery','discovery'],['phone-editor','paired-browser'],['provider','provider']]){
  await scenario(s);await page.locator('.previews').screenshot({path:base+'/'+n+'.png'});
 }
 // Each actual viewport has no horizontal content overflow; scrolling within card pages is intentional.
 for(const id of ['phone','tablet'])for(let rotation=0;rotation<2;rotation++){
  await scenario('appearance');
  if(rotation)await page.evaluate(id=>rotate(id),id);
  if(id==='phone'&&rotation)assert.equal(await page.locator('#phone-device').evaluate(e=>e.getBoundingClientRect().width),740);
  const overflows=await page.locator('#'+id+' .body').evaluateAll(v=>v.filter(e=>e.scrollWidth>e.clientWidth+1).map(e=>[e.clientWidth,e.scrollWidth]));
  assert.deepEqual(overflows,[],id+' settings overflow');
  await page.locator('#'+id+'-device').screenshot({path:base+'/'+id+'-'+rotation+'.png'});
  if(rotation)await page.evaluate(id=>rotate(id),id);
 }
 await scenario('appearance');await page.evaluate(()=>toggleLarge());
 for(const id of ['phone','tablet']){
  const close=page.locator('#'+id+' [aria-label="Close settings"]');assert(await close.isVisible());const r=await close.boundingBox();assert(r.width>=48&&r.height>=48);
 }
 await page.locator('.previews').screenshot({path:base+'/larger-text.png'});
 assert.deepEqual(errors,[]);
 fs.writeFileSync(base+'/validation.json',JSON.stringify({kind:'browser design prototype; not Android acceptance',checks:['native-card pointer swipe','accessible page selection','app filter and origin restoration','draft discard/keep editing','drag reorder and explicit commit','remembered browsing without autoplay','search-preview-subscribe boundary','provider action ownership','paired-browser target','four orientation layouts','larger-text close targets'],screenshots:15,pageErrors:errors},null,2)+'\n');
 await browser.close();console.log('Second touch design: pointer interactions, draft recovery, browsing, four orientation layouts and 15 captures passed');
})().catch(e=>{console.error(e);process.exit(1)});
