/* Real production phone UI in Chromium/WebKit against the fake live TV: a 16×8 dashboard, moving and resizing a card beyond
   the old grid, each change saved as it is made, then taken back with Undo. The dashboard scale is not touched.
   Container: node dev/scale-phone-browser-check.cjs   Host: ROOT=$PWD CHROME=/usr/bin/google-chrome node dev/scale-phone-browser-check.cjs */
const {createTV,ROOT,playwright,launch,only}=require('./phone-live-fixture.cjs');
const {chromium,webkit,devices}=playwright();
const assert=require('node:assert/strict'),fs=require('node:fs');
const fixture=require('./phone-fixture.cjs');
const tv=createTV();
(async()=>{
 const url=await tv.listen();
 try{
  for(const [engine,profile,name]of only([[chromium,devices['Pixel 7'],'chromium'],[webkit,devices['iPhone 13'],'webkit']])){
   const state={...structuredClone(fixture),tvId:'scale-browser-proof',instances:{},dashboardScale:50};state.draft.columns=16;state.draft.rows=8;tv.reset(state);
   const baseline=structuredClone(state.draft);
   const browser=await launch(engine);
   try{
    const page=await browser.newPage({...profile});page.setDefaultTimeout(10000);const errors=[];page.on('pageerror',e=>errors.push(e.message));
    const click=name=>page.getByRole('button',{name,exact:true}).click();
    await page.goto(url+'/#fixture');await page.locator('.widget-list .widget-row').first().waitFor();
    await click('Arrange dashboard');await page.locator('.card-label').first().click();await page.getByText('Advanced placement',{exact:true}).first().click();
    for(const [label,value]of [['Width','6'],['Column','10'],['Row','5'],['Height','2']]){
     await page.getByLabel(label,{exact:true}).fill(value);await page.getByLabel(label,{exact:true}).press('Tab');
    }
    await tv.until(()=>{const w=tv.state.draft.widgets.find(w=>w.type==='rain');return w.column===9&&w.row===4&&w.width===6&&w.height===2;});
    const moved=tv.state.draft.widgets.find(w=>w.type==='rain');assert.deepEqual([moved.column,moved.row,moved.width,moved.height],[9,4,6,2]);
    assert.equal(tv.state.draft.columns,16);assert.equal(tv.state.draft.rows,8);assert.equal(tv.state.dashboardScale,50);
    fs.mkdirSync(ROOT+'/docs/testing/2026-11-26-dashboard-scale',{recursive:true});
    await page.screenshot({path:ROOT+'/docs/testing/2026-11-26-dashboard-scale/'+name+'-phone-moved.png',fullPage:true});
    for(let left=tv.history.length-1;left>=0;left--){await click('Undo');await tv.until(()=>tv.history.length===left);}
    assert.deepEqual(tv.state.draft,baseline);assert.equal(tv.state.dashboardScale,50);assert.deepEqual(errors,[]);
    assert(await page.locator('body').evaluate(b=>b.scrollWidth<=innerWidth),'Phone viewport overflow');
    await page.screenshot({path:ROOT+'/docs/testing/2026-11-26-dashboard-scale/'+name+'-phone-undone.png',fullPage:true});
    console.log(name+': 16×8 UI move/resize beyond old grid, live saving and Undo passed');
   }finally{await browser.close();}
  }
 }finally{tv.server.closeAllConnections();tv.server.close();}
})().catch(e=>{console.error(e);process.exit(1)});
