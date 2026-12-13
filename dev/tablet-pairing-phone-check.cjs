/* Browser fixture: tablet arrangement stays a draft until Update and uses the touch model. */
const ROOT=process.env.ROOT||'/workspace';
const {chromium,devices}=require(ROOT+'/artifacts/phone-browser/node_modules/playwright');
const assert=require('assert'),{createTV}=require('./phone-live-fixture.cjs');
(async()=>{
 const tv=createTV();const keys=tv.state.draft.widgets.map(w=>w.key);
 tv.state.draft.touchLayout={order:keys,pages:Object.fromEntries(keys.map(k=>[k,0])),sizes:Object.fromEntries(keys.map(k=>[k,1]))};
 const url=await tv.listen(),browser=await chromium.launch();
 try{
  const page=await browser.newPage({...devices['Pixel 7']});page.setDefaultTimeout(8000);
  const errors=[];page.on('pageerror',e=>errors.push(e.message));
  await page.goto(url+'/#fixture');await page.getByRole('button',{name:'Arrange dashboard',exact:true}).waitFor();
  await page.getByRole('button',{name:'Arrange dashboard',exact:true}).click();
  const size=page.getByLabel('Size').first();await size.selectOption('2');
  assert.equal(tv.calls.ops,0,'draft is not sent before Update');
  await page.getByRole('button',{name:'Update tablet',exact:true}).click();
  await tv.until(()=>tv.state.draft.touchLayout.sizes[keys[0]]===2);
  assert.equal(tv.calls.ops,1);assert.deepEqual(errors,[]);
  console.log('Tablet arrangement remains a draft until Update and then saves the touch size.');
 }finally{await browser.close();tv.server.closeAllConnections();await new Promise(resolve=>tv.server.close(resolve));}
})().catch(e=>{console.error(e);process.exitCode=1;});
