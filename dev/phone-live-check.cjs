/* Live phone editor, two devices on one fake TV (docs/plans/2026-12-12-live-sync-multi-client.md, Phase 3).
   Replaces phone-sync-check.cjs, which tested the old poll-and-rebase page. What it proves, in a real browser:
   1. an edit is saved with no button, and a second phone shows it with no tap;
   2. two phones changing different fields of one widget both keep both changes;
   3. a phone being typed into is never rebuilt under the user's fingers, and its typing is still saved;
   4. a reply lost on the way never applies a change twice (retry under the same operation id);
   5. a refused change shows what the TV has and says why;
   6. Undo (asked again when the TV is busy) takes back only this device's change, the other phone sees it go, Redo brings it back, and a change
      edited since is left alone;
   7. a change made on the TV itself reaches both phones;
   8. the page has no Update, Review or Preview button any more;
   9. a widget added with the + beside a page goes onto that page, and the page says so.
   Host: ROOT=$PWD CHROME=/usr/bin/google-chrome node dev/phone-live-check.cjs   (container: ROOT=/workspace) */
const ROOT=process.env.ROOT||'/workspace',CHROME=process.env.CHROME;
const {chromium,devices}=require(ROOT+'/artifacts/phone-browser/node_modules/playwright');
const assert=require('assert'),{createTV}=require('./phone-live-fixture.cjs');
const tv=createTV({hold:1500});
const rain=()=>tv.state.draft.widgets.find(w=>w.key==='widget:rain').settings;
const saved=p=>p.waitForFunction(()=>/Saved on/.test(document.querySelector('#actions .live-status')?.textContent||''));
/** Runs an edit and waits until the TV has committed it and the page says Saved: no guessed delay. */
const edit=async(p,action,commits=1)=>{const r=tv.state.revision;await action();await tv.until(()=>tv.state.revision>=r+commits);await saved(p);};
const settle=p=>p.evaluate(()=>new Promise(r=>requestAnimationFrame(()=>requestAnimationFrame(r))));
const pressed=p=>p.locator('.segments button[aria-pressed="true"]').first().textContent();
const days=p=>p.getByLabel('Following days',{exact:true}).inputValue();
(async()=>{
 const url=await tv.listen(),browser=await chromium.launch(CHROME?{executablePath:CHROME}:{});
 const errors=[];
 try{
  const open=async()=>{const page=await browser.newPage({...devices['Pixel 7']});page.setDefaultTimeout(8000);page.on('pageerror',e=>errors.push(e.message));
   await page.goto(url+'/#fixture');await page.locator('.widget-list .widget-row').first().waitFor();return page;};
  const a=await open(),b=await open();   // tokens t0 (Pixel) and t1 (Tablet)
  const goRain=async p=>{await p.locator('.widget-list .widget-row').first().click();await p.getByRole('button',{name:'24',exact:true}).waitFor();};
  // 8. The old buttons are gone.
  for(const p of [a,b]){assert.equal(await p.getByRole('button',{name:/^Update /}).count(),0);assert.equal(await p.getByText('Review changes').count(),0);assert.equal(await p.getByText('Preview on TV').count(),0);}
  console.log('8. no Update, Review or Preview on either phone');
  // 1. A edits; the TV has it; B sees it with no tap.
  await goRain(a);await goRain(b);
  await edit(a,()=>a.getByRole('button',{name:'48',exact:true}).click());
  assert.equal(rain().hours,48,'the TV holds the change with no Update');
  await tv.told('t1',tv.state.revision);await settle(b);
  assert.equal(await pressed(b),'48','B shows A\'s change');
  assert.match(await b.locator('#message').innerText(),/Pixel/);
  console.log('1. A saved hours=48 with no button; B shows it and says who:',JSON.stringify(await b.locator('#message').innerText()));
  // 2. Different fields of the same widget at the same time.
  const r2=tv.state.revision;
  await Promise.all([a.getByLabel('Following days',{exact:true}).selectOption('3'),b.getByRole('button',{name:'12',exact:true}).click()]);
  await tv.until(()=>tv.state.revision>=r2+2);await Promise.all([saved(a),saved(b)]);
  await Promise.all([tv.told('t0',tv.state.revision),tv.told('t1',tv.state.revision)]);await Promise.all([settle(a),settle(b)]);
  assert.deepEqual([rain().hours,rain().days],[12,3]);
  for(const p of [a,b]){assert.equal(await pressed(p),'12');assert.equal(await days(p),'3');}
  console.log('2. both changes kept on the TV and on both phones: hours 12, days 3');
  // 3. B types a label; A changes hours meanwhile; B's field keeps focus and its text is saved.
  await b.getByText('More options',{exact:true}).first().click();
  const label=b.getByLabel('Label',{exact:true});await label.focus();await label.pressSequentially('Gar');
  await edit(a,()=>a.getByRole('button',{name:'24',exact:true}).click());
  await tv.told('t1',tv.state.revision);await settle(b);
  assert.equal(await label.evaluate(n=>document.activeElement===n),true,'the field being typed in keeps focus');
  assert.equal(await label.inputValue(),'Gar');
  await edit(b,async()=>{await label.pressSequentially('den');await label.blur();});
  assert.equal(rain().label,'Garden');assert.equal(rain().hours,24,'A\'s change reached the TV while B typed');
  await settle(b);assert.equal(await pressed(b),'24');assert.equal(await b.getByLabel('Label',{exact:true}).inputValue(),'Garden');
  console.log('3. B typed through A\'s change: label Garden saved on the TV, hours 24 shown on B');
  // 4. The reply is lost after the TV applied the change: one operation, and the page recovers.
  const before=tv.history.length;tv.dropNext=1;   // committed, but the phone is told 503: it cannot know
  await a.getByRole('button',{name:'6',exact:true}).click();
  await a.waitForFunction(()=>/No connection/.test(document.querySelector('#actions .live-status')?.textContent||''),null,{timeout:8000});
  await saved(a);
  assert.equal(rain().hours,6);assert.equal(tv.history.length,before+1,'one history entry, not two');
  console.log('4. lost reply: page said "No connection", retried, TV holds the change once');
  // 5. The TV refuses a change.
  tv.refuseNext={field:'gone',error:'That item is no longer on the TV'};
  await a.getByRole('button',{name:'48',exact:true}).click();
  await a.waitForFunction(()=>/did not accept/.test(document.querySelector('#message')?.textContent||''),null,{timeout:6000});
  assert.equal(await pressed(a),'6','the page shows what the TV has');assert.equal(rain().hours,6);
  console.log('5. refused change reverted:',JSON.stringify(await a.locator('#message').innerText()).slice(0,100));
  // 6. Undo is per device. A changes days, B changes hours; A's undo takes back only days.
  await edit(a,()=>a.getByLabel('Following days',{exact:true}).selectOption('5'));
  await edit(b,()=>b.getByRole('button',{name:'12',exact:true}).click());
  assert.deepEqual([rain().hours,rain().days],[12,5]);
  await Promise.all([tv.told('t0',tv.state.revision),tv.told('t1',tv.state.revision)]);
  tv.busyNext=1;   // the TV is busy for a moment after each change: the page asks again
  await a.getByRole('button',{name:'Undo',exact:true}).click();
  await a.waitForFunction(()=>/Undid/.test(document.querySelector('#message')?.textContent||''));
  assert.deepEqual([rain().hours,rain().days],[12,3],'A\'s undo took back days only; B\'s hours stayed');
  await tv.told('t1',tv.state.revision);await settle(b);assert.equal(await days(b),'3');assert.equal(await pressed(b),'12');
  await a.getByRole('button',{name:'Redo',exact:true}).click();
  await a.waitForFunction(()=>/Redid/.test(document.querySelector('#message')?.textContent||''));
  assert.equal(rain().days,5);
  console.log('6. A undid days 5→3 while B\'s hours 12 stayed; B saw it; A redid it');
  // 6b. A change edited since cannot be undone: A sets hours 48, B sets hours 24, A's Undo leaves it.
  await edit(a,()=>a.getByRole('button',{name:'48',exact:true}).click());
  await tv.told('t1',tv.state.revision);await settle(b);
  await edit(b,()=>b.getByRole('button',{name:'24',exact:true}).click());
  await tv.told('t0',tv.state.revision);await settle(a);
  await a.getByRole('button',{name:'Undo',exact:true}).click();
  await a.waitForFunction(()=>/edited since/.test(document.querySelector('#message')?.textContent||''));
  assert.equal(rain().hours,24);
  console.log('6b. A\'s undo of a field B changed since is refused:',JSON.stringify(await a.locator('#message').innerText()));
  // History page lists both devices.
  await a.getByRole('button',{name:'History',exact:true}).click();await a.locator('.history-row').first().waitFor();
  const who=await a.locator('.history-row strong').allTextContents();assert(who.some(x=>/^you/.test(x)));assert(who.some(x=>/Tablet/.test(x)));
  console.log('6c. history page lists:',who.join(' | '));
  // 7. A change made on the TV itself reaches both phones.
  await a.getByRole('button',{name:'‹ Back',exact:true}).click();await b.getByRole('button',{name:'‹ Back',exact:true}).click();
  const count=p=>p.locator('.widget-list .widget-row').count();const had=await count(a);assert.equal(await count(b),had);
  tv.tvChange(d=>{d.widgets=d.widgets.filter(w=>w.key!=='widget:calendar');});
  await Promise.all([a,b].map(p=>p.waitForFunction(n=>document.querySelectorAll('.widget-list .widget-row').length===n,had-1)));
  console.log('7. widget deleted on the TV vanished from both phones with no tap:',had,'→',had-1);
  // 9. Adding a widget to a chosen page: a + beside each page's caption, and the page the widget landed on is said out loud.
  tv.tvChange(d=>{d.widgets.find(w=>w.key==='widget:rain').page=1;});   // two pages now
  await a.waitForFunction(()=>document.querySelectorAll('.page-add').length===2);
  await a.getByRole('button',{name:'Add a widget to page 2',exact:true}).click();
  const widgetsBefore=tv.state.draft.widgets.length;
  await a.getByRole('button',{name:/^\+ Oscilloscope/}).click();
  await tv.until(()=>tv.state.draft.widgets.length===widgetsBefore+1);
  const added=tv.state.draft.widgets.find(w=>w.type==='scope');assert.equal(added.page,1,'the widget went to the page that was chosen');
  assert.match(await a.locator('#message').innerText(),/on page 2/);
  console.log('9. + beside page 2 added an oscilloscope card on page 2 and said so:',JSON.stringify(await a.locator('#message').innerText()));
  assert.deepEqual(errors,[]);
  console.log('chromium: live editor with two devices: passed');
 }finally{await browser.close();tv.server.closeAllConnections();tv.server.close();}
})().catch(e=>{console.error(e);process.exitCode=1;});
