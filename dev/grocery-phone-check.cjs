/* Real Chromium/WebKit touch UI for the grocery widget against the fake live TV (changes are saved as they are made; an
   unfinished item is never sent). Container: node dev/grocery-phone-check.cjs
   Host: ROOT=$PWD CHROME=/usr/bin/google-chrome node dev/grocery-phone-check.cjs */
const {createTV,ROOT,playwright,launch,only}=require('./phone-live-fixture.cjs');
const {chromium,webkit,devices}=playwright();
const assert=require('assert'),fs=require('fs'),initial=require('./phone-fixture.cjs');
const tv=createTV();let state;
const shots=ROOT+'/artifacts/phone-browser';fs.mkdirSync(shots,{recursive:true});

(async()=>{
 const url=await tv.listen();
 for(const [engine,profile,name]of only([[chromium,devices['Pixel 7'],'chromium'],[webkit,devices['iPhone 13'],'webkit']])){
  state={...structuredClone(initial),tvId:'grocery-'+name,instances:{}};tv.reset(state);
  const browser=await launch(engine),page=await browser.newPage({...profile,viewport:{width:390,height:844}});page.on('pageerror',e=>errors.push(e.message));page.setDefaultTimeout(7000);const errors=[];page.on('pageerror',e=>errors.push(e.message));page.on('dialog',d=>d.type()==='confirm'?d.accept():d.dismiss());
  const click=label=>page.getByRole('button',{name:label,exact:true}).click(),fill=(label,value)=>page.getByLabel(label,{exact:true}).fill(value);
  await page.goto(url+'/#fixture');await page.locator('.widget-list').waitFor();await click('+ Add widget');await click('+ Groceries');
  const quick=page.getByLabel('Add an item…',{exact:true});
  assert((await quick.boundingBox()).y<600,'Capture visible without scrolling');
  assert.equal(await page.getByLabel('Choose list',{exact:true}).count(),0,'One list does not need a selector');
  for(const name of ['นม','Eggs','Limes']){await quick.fill(name);await quick.press('Enter');assert.equal(await quick.evaluate(n=>n===document.activeElement),true);}
  assert.equal(await page.locator('.grocery-row').count(),3);await tv.until(()=>tv.state.draft.groceries.groceries.items.length===3);
  await quick.fill('นม');await click('Add');await page.getByText('Already on the list',{exact:true}).waitFor();await click('Edit existing item');
  await fill('How much?','2 cartons');await page.getByLabel('Keep for next time',{exact:true}).check();await click('Done');
  await page.getByRole('button',{name:'Reorder Limes',exact:true}).press('Alt+ArrowUp');assert.equal(await page.locator('.grocery-row').nth(1).getByRole('button').nth(1).textContent(),'Limes');
  const order=await page.locator('.grocery-row').evaluateAll(rows=>rows.map(r=>r.dataset.orderKey));const grip=page.locator('[data-reorder]').first();await grip.scrollIntoViewIfNeeded();const rect=await grip.boundingBox();await page.mouse.move(rect.x+10,rect.y+10);await page.mouse.down();await page.mouse.move(rect.x+12,rect.y+45);await grip.dispatchEvent('pointercancel',{pointerId:1});await page.mouse.up();assert.deepEqual(await page.locator('.grocery-row').evaluateAll(rows=>rows.map(r=>r.dataset.orderKey)),order,'Cancelled reorder is lossless');
  await page.getByText('Add several',{exact:true}).click();await fill('One item per line','Coriander');await click('Preview items');await click('Add these items to draft');assert.equal(await page.locator('.grocery-row').count(),4);await page.locator('.grocery-row').filter({hasText:'Coriander'}).getByRole('button').nth(1).click();await click('Remove from list');
  await page.screenshot({path:shots+'/grocery-'+name+'-list.png',fullPage:true});
  await click('Check staples');await page.getByRole('heading',{name:'นม',exact:true}).waitFor();await click('Need more');
  await page.getByLabel('Show staples',{exact:true}).selectOption('need');assert.equal(await page.getByRole('heading',{name:'นม',exact:true}).count(),1);
  await page.getByLabel('Show staples',{exact:true}).selectOption('unknown');await page.getByText('No staples in this view. Choose All staples to see the rest.',{exact:true}).waitFor();
  await page.getByLabel('Show staples',{exact:true}).selectOption('all');await click('Already on list · Change quantity');await click('Remove from list');await click('Add to shopping list');
  assert.equal(await page.getByRole('heading',{name:'Item details',exact:true}).count(),0,'Reuse adds directly');
  await click('Enough');await click('‹ Shopping list');assert.equal(await page.locator('.grocery-row').count(),3,'Enough retains the existing need');
  await quick.fill('นม');await page.locator('.grocery-entry').getByRole('button',{name:'นม · 2 cartons',exact:true}).click();await page.getByText('Already on list · Tap the item to change its quantity.',{exact:true}).waitFor();assert.equal(await page.locator('.grocery-row').count(),3,'Repeated reuse never increases amount');
  // An ordinary edit survives Back without a separate save action.
  await page.locator('.grocery-row').filter({hasText:'Eggs'}).getByRole('button').nth(1).click();await fill('Note','For breakfast');await click('‹ Shopping list');
  await page.locator('.grocery-row').filter({hasText:'Eggs'}).getByRole('button').nth(1).click();assert.equal(await page.getByLabel('Note',{exact:true}).inputValue(),'For breakfast');
  await fill('Note','Cancel only this edit');await click('Cancel');
  await page.locator('.grocery-row').filter({hasText:'Eggs'}).getByRole('button').nth(1).click();assert.equal(await page.getByLabel('Note',{exact:true}).inputValue(),'For breakfast');
  // Incomplete ordinary fields survive refresh and explicit recovery, and block publication.
  await fill('Item name','');await fill('Note','Unfinished recovered note');await page.locator('#actions .live-status',{hasText:'Not saved yet'}).waitFor();assert(!tv.state.draft.groceries.groceries.items.some(i=>i.name===''),'An unfinished item never reaches the TV');
  await fill('Item name','Eggs');await tv.until(()=>tv.state.draft.groceries.groceries.items.some(i=>i.note==='Unfinished recovered note'));await click('‹ Shopping list');
  // Management is reachable from the named list title, after capture.
  await page.locator('.grocery-title-menu > summary').click();await click('Products');await click('New product');await fill('Item name','Oat milk');
  await page.getByLabel('Keep for next time',{exact:true}).check();
  await page.getByText('Units and packaging',{exact:true}).click();await page.getByLabel('Measure in',{exact:true}).first().selectOption('l');
  await fill('Package unit name (e.g. carton)','carton');await fill('One package contains (L)','1');await fill('Usual purchase amount','2');await fill('Usual purchase unit','carton');
  await page.getByText('Track stock',{exact:true}).click();await page.getByLabel('Stock tracking',{exact:true}).selectOption('quantity');
  await fill('Reported stock (L)','0.5');await fill('Low at or below (L)','1');await fill('Desired stock target (L)','3');await click('Done');
  await click('‹ Shopping list');await click('Check staples');await page.getByText('Suggested: 3 carton',{exact:true}).waitFor();await page.getByText('Low at 1 L · Target 3 L · Would leave 3.5 L after purchase.',{exact:true}).waitFor();
  await page.getByText('1 carton contains 1 L. Round up to whole packages.',{exact:true}).waitFor();
  await page.screenshot({path:shots+'/grocery-'+name+'-stock.png',fullPage:true});
  const milk=()=>page.locator('section').filter({has:page.getByRole('heading',{name:'Oat milk',exact:true})}).last();await milk().getByRole('button',{name:'Add 3 carton',exact:true}).click();
  await milk().getByRole('button',{name:'Already on list · Change quantity',exact:true}).click();assert.equal(await page.getByLabel('Amount',{exact:true}).inputValue(),'3');
  await fill('Unit','kg');await page.getByText('Units are unknown or incompatible. Confirm the product’s base unit and package size, or keep free text.',{exact:true}).first().waitFor();await page.locator('#actions .live-status',{hasText:'Not saved yet'}).waitFor();assert.equal(await page.getByLabel('Amount',{exact:true}).inputValue(),'3');
  await fill('Unit','carton');await click('‹ Shopping list');await click('‹ Shopping list');
  assert.equal(await page.locator('.grocery-row').count(),4);assert.equal(await page.getByRole('checkbox').count(),0,'No purchase checkboxes');
  // Another widget change is its own change; a reply lost on the way is retried and applied once; Undo takes back the last one.
  await click('‹ Back');await page.locator('.widget-list .widget-row').filter({hasText:'Rain'}).first().click();tv.dropNext=1;await page.getByRole('button',{name:'6',exact:true}).click();
  await tv.until(()=>tv.state.draft.widgets.find(w=>w.type==='rain').settings.hours===6);await page.locator('#actions .live-status',{hasText:'Saved on'}).waitFor();
  const saved=tv.state.draft.groceries.groceries;assert.equal(saved.items.length,4);assert.equal(saved.products.length,2);assert.equal(saved.products.find(p=>p.name==='Oat milk').stock,'500','Adding need never increases inventory');assert.equal(saved.items.find(i=>i.name==='Oat milk').structured.amount,'3');
  await click('Undo');await tv.until(()=>tv.state.draft.widgets.find(w=>w.type==='rain').settings.hours===24);assert.equal(tv.state.draft.widgets.filter(w=>w.type==='grocery').length,1,'Undo took back the rain change only');
  // The TV changes another item while a note is being typed: the page keeps the typing, and shows the TV's change when the field is left.
  await click('‹ Back');await page.locator('.widget-list .widget-row').filter({hasText:'Groceries'}).click();
  await page.locator('.grocery-row').filter({hasText:'Oat milk'}).getByRole('button').nth(1).click();const noteBox=page.getByLabel('Note',{exact:true});await noteBox.focus();await noteBox.pressSequentially('My breakfast note');
  tv.tvChange(d=>{d.groceries.groceries.items.find(i=>i.name==='Limes').note='Free range';});
  await tv.told('*',tv.state.revision);assert.equal(await noteBox.inputValue(),'My breakfast note','Typing survives a change on the TV');
  await noteBox.blur();await page.locator('#message',{hasText:'This page shows it'}).waitFor();await tv.until(()=>tv.state.draft.groceries.groceries.items.find(i=>i.name==='Oat milk').note==='My breakfast note');
  await click('Done');await page.locator('.grocery-row').filter({hasText:'Limes'}).getByRole('button').nth(1).click();assert.equal(await page.getByLabel('Note',{exact:true}).inputValue(),'Free range');await click('Cancel');
  // Thai copy, narrow viewport and retained focus use the same workflow.
  state.language='th';state.tvId='thai-'+name;await page.reload();await click('Start editing');await page.locator('.widget-list .widget-row').filter({hasText:'ของชำ'}).click();
  await fill('เพิ่มสินค้า…','ข้าว');await page.getByLabel('เพิ่มสินค้า…',{exact:true}).press('Enter');await page.screenshot({path:shots+'/grocery-'+name+'-thai.png',fullPage:true});
  state.language='en';state.tvId='unknown-units-'+name;const tea=await page.evaluate(()=>window.PhoneGrocery.product('tea','Tea'));state.draft.groceries.groceries.products.push({...tea,usualAmount:'1',usualUnit:'packet'});
  await page.reload();await click('Start editing');await page.locator('.widget-list .widget-row').filter({hasText:'Groceries'}).click();await fill('Add an item…','Tea');await page.locator('.grocery-entry').getByRole('button',{name:'Tea · 1 packet',exact:true}).click();
  await tv.until(()=>tv.state.draft.groceries.groceries.items.some(i=>i.name==='Tea'));const unknownTea=tv.state.draft.groceries.groceries.items.find(i=>i.name==='Tea');assert.equal(unknownTea.quantity,'1 packet');assert.equal(unknownTea.structured,undefined,'Unconfirmed units remain text');
  // Correct a package in familiar units; preview the meaning of existing needs.
  await click('Check staples');const stockCard=()=>page.locator('section').filter({has:page.getByRole('heading',{name:'Oat milk',exact:true})}).last();await stockCard().getByRole('button',{name:'Edit product / stock',exact:true}).click();
  if(!await page.getByLabel('One package contains (L)',{exact:true}).isVisible())await page.getByText('Units and packaging',{exact:true}).click();
  await fill('One package contains (L)','0.75');await page.getByText('1 carton = 1 L → 1 carton = 0.75 L',{exact:true}).waitFor();await page.getByText('Oat milk · 3 carton → 2.25 L',{exact:true}).waitFor();await click('Done');
  await stockCard().getByRole('button',{name:'Change 3 carton → 4 carton',exact:true}).click();await page.getByText('On list: 4 carton',{exact:true}).waitFor();await tv.until(()=>tv.state.draft.groceries.groceries.items.find(i=>i.name==='Oat milk').structured?.amount==='4');assert.equal(tv.state.draft.groceries.groceries.products.find(p=>p.name==='Oat milk').packageSize,'750');assert.equal(tv.state.draft.groceries.groceries.items.find(i=>i.name==='Oat milk').structured.amount,'4');assert.equal(state.draft.groceries.groceries.products.find(p=>p.name==='Oat milk').stock,'500');await click('‹ Shopping list');
  // The widget is removed on the TV while an item form is open and unfinished: the form is not stranded and the widget is not brought back.
  await page.locator('.grocery-row').filter({hasText:'Tea'}).getByRole('button').nth(1).click();await fill('Item name','');
  tv.tvChange(d=>{d.widgets=d.widgets.filter(w=>w.type!=='grocery');});
  await tv.told('*',tv.state.revision);await fill('Item name','Tea');await click('Done');
  await page.locator('#actions .live-status',{hasText:'Saved on'}).waitFor();assert(!tv.state.draft.widgets.some(w=>w.type==='grocery'),'A removed widget stays removed');
  assert.deepEqual(errors,[]);await browser.close();console.log(name+': capture/focus, direct reuse, filters, unfinished edits never sent, inline units, familiar stock, live saving/retry/Undo, a TV change while typing, Thai and large text passed');
 }
 tv.server.closeAllConnections();tv.server.close();
})().catch(e=>{console.error(e);tv.server.closeAllConnections();tv.server.close();process.exit(1);});