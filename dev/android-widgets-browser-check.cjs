/* An Android app widget in the real editor: label, setup guidance, a disabled resize axis, the provider's minimum span, and the
   change reaching the TV as it is made (no Update button). Container: node dev/android-widgets-browser-check.cjs
   Host: ROOT=$PWD CHROME=/usr/bin/google-chrome node dev/android-widgets-browser-check.cjs */
const {createTV,ROOT,playwright,launch,only}=require('./phone-live-fixture.cjs');
const {chromium,webkit,devices}=playwright();
const assert=require('assert'),fs=require('fs'),initial=require('./phone-fixture.cjs');
const widget={key:'widget:android:12345678-1234-1234-1234-123456789abc',type:'android',page:0,column:0,row:0,width:3,height:2,settings:{},presentation:{label:'Provider Agenda',minWidth:2,minHeight:2,horizontal:true,vertical:false,width:3,height:2,columns:8,rows:4,available:true}};
const tv=createTV();
(async()=>{const url=await tv.listen();try{
 for(const [engine,profile,name]of only([[chromium,devices['Pixel 7'],'Chromium'],[webkit,devices['iPhone 13'],'WebKit']])){
  const state=structuredClone(initial);state.tvId='android-widget-test-tv';state.draft.widgets=[structuredClone(widget)];state.draft.columns=8;state.draft.rows=4;state.instances={[widget.key]:1};tv.reset(state);
  const browser=await launch(engine),page=await browser.newPage({...profile}),errors=[];page.setDefaultTimeout(7000);page.on('pageerror',e=>errors.push(e.message));
  try{await page.goto(url+'/#fixture');await page.locator('.widget-list .widget-row').filter({hasText:'Provider Agenda'}).click();
   await page.getByText(/Add and configure Android widgets on the TV\/device/).waitFor();
   await page.getByRole('button',{name:'Arrange dashboard',exact:true}).click();
   await page.locator('summary').filter({hasText:'Advanced'}).first().click();
   assert(await page.getByLabel('Height',{exact:true}).isDisabled());assert.equal(await page.getByLabel('Width',{exact:true}).getAttribute('min'),'2');
   await page.getByLabel('Width',{exact:true}).fill('2');
   await tv.until(()=>tv.state.draft.widgets[0].width===2);assert.equal(tv.state.draft.widgets[0].height,2);assert.deepEqual(errors,[]);
   fs.mkdirSync(ROOT+'/artifacts/android-widgets',{recursive:true});await page.screenshot({path:ROOT+'/artifacts/android-widgets/phone-'+name.toLowerCase()+'.png',fullPage:true});
   console.log(name+': real editor label, host setup guidance, disabled resize axis, minimum span and live save passed');
  }catch(e){console.error(await page.locator('body').innerText());throw e;}finally{await browser.close();}
 }
}finally{tv.server.closeAllConnections();tv.server.close();}})().catch(e=>{console.error(e);process.exitCode=1;});
