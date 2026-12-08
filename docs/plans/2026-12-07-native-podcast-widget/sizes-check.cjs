const fs=require('node:fs');
const {chromium}=require('/workspace/artifacts/phone-browser/node_modules/playwright');
const root='/workspace/docs/plans/2026-12-07-native-podcast-widget';
(async()=>{
 const browser=await chromium.launch();
 const page=await browser.newPage({viewport:{width:1440,height:1000}});
 const errors=[];
 page.on('pageerror',e=>errors.push(e.message));
 page.on('request',r=>{if(!/^(file:|data:)/.test(r.url()))errors.push(r.url());});
 await page.goto('file://'+root+'/sizes.html');
 for(let h=1;h<=4;h++)await page.locator('#sheet-'+h).screenshot({path:root+'/sizes-row-'+h+'.png'});
 const coverage=await page.evaluate(()=>{
  const failures=[];let checks=0;const modes=new Set();
  longTitle=true;
  for(const den of ['roomy','dense'])for(const st of ['paused','playing','error','empty']){
   density=den;state=st;
   for(let h=1;h<=24;h++)for(let w=1;w<=24;w++){
    element('selected').innerHTML=card(w,h,'test');
    const widget=element('selected').firstElementChild,r=widget.getBoundingClientRect();
    modes.add(widget.dataset.mode);
    const bad=[...widget.querySelectorAll('button')].filter(b=>{
     const t=b.getBoundingClientRect();
     // Upcoming list is deliberately scrollable; its lower controls need not be in view.
     if(b.closest('.upcoming'))return t.width<47.5||t.height<47.5;
     return t.width<47.5||t.height<47.5||t.left<r.left||t.right>r.right+1||t.top<r.top||t.bottom>r.bottom+1;
    });
    if(bad.length||widget.scrollWidth>widget.clientWidth+1||widget.scrollHeight>widget.clientHeight+1)
     failures.push({den,st,w,h,mode:widget.dataset.mode,scroll:[widget.scrollWidth,widget.scrollHeight],client:[widget.clientWidth,widget.clientHeight],bad:bad.map(b=>b.textContent)});
    checks++;
   }
  }
  return {checks,modes:[...modes],failures:failures.slice(0,20),failureCount:failures.length};
 });
 if(coverage.failureCount)throw Error(JSON.stringify(coverage,null,2));
 await page.evaluate(()=>{density='roomy';state='paused';longTitle=false;spanW=1;spanH=1;render()});
 await page.locator('#selected .transport').click();
 if(await page.locator('dialog[open]').count())throw Error('Transport expanded');
 await page.locator('#selected .open').click();
 if(!await page.locator('dialog[open]').count())throw Error('Expand failed');
 await page.getByRole('button',{name:'↩ Restore dashboard',exact:true}).click();
 if(!await page.locator('#selected [data-span="1x1"]').count())throw Error('Size lost');
 await page.selectOption('#grid','24,24');
 if(await page.locator('#matrix button').count()!==576)throw Error('Incomplete matrix');
 for(const width of [1440,768,390]){
  await page.setViewportSize({width,height:1000});
  const tooWide=await page.evaluate(()=>document.documentElement.scrollWidth>innerWidth+1);
  if(tooWide)throw Error('Page overflow at '+width);
 }
 if(errors.length)throw Error(errors.join('\n'));
 const receipt={status:'passed',scope:'HTML design only; no Android size/input/playback acceptance',spanRange:'1x1 through 24x24',spanCount:576,densities:['160x144','96x80'],states:['paused','playing','error','empty'],longTitle:'English/Thai fixture in every size/state/density check',...coverage,flows:['direct transport without expansion','expand and restore same size','all 576 matrix choices'],viewportWidths:[1440,768,390],externalRequests:0,pageErrors:errors,captures:[1,2,3,4].map(h=>'sizes-row-'+h+'.png')};
 fs.writeFileSync(root+'/sizes-validation.json',JSON.stringify(receipt,null,2)+'\n');console.log(JSON.stringify(receipt));
 await browser.close();
})().catch(e=>{console.error(e);process.exit(1)});
