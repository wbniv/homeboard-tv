const fs=require('node:fs');
const {chromium}=require('/workspace/artifacts/phone-browser/node_modules/playwright');
const root='/workspace/docs/plans/2026-12-07-native-podcast-widget';
(async()=>{
 const browser=await chromium.launch();
 const page=await browser.newPage({viewport:{width:1440,height:1000}});
 const errors=[];
 page.on('pageerror',e=>errors.push(e.message));
 page.on('request',r=>{if(!/^(file:|data:)/.test(r.url()))errors.push(r.url());});
 await page.goto('file://'+root+'/index.html');
 for(const [device,scene,name] of [['tv','dashboard','dashboard'],['tablet','library','library'],['phone','preview','subscribe-phone']]){
  await page.evaluate(([d,s])=>{size(d);go(s)},[device,scene]);
  await page.locator('#screen').screenshot({path:root+'/'+name+'.png'});
 }
 let checks=0;
 for(const width of [1440,768,390]){
  await page.setViewportSize({width,height:1000});
  for(const d of ['tv','tablet','phone'])for(const s of ['dashboard','library','add','preview','queue','error']){
   await page.evaluate(([d,s])=>{size(d);go(s)},[d,s]);
   const result=await page.evaluate(()=>({scroll:document.documentElement.scrollWidth,bad:[...document.querySelectorAll('#screen button,#screen input,#screen .controls,#screen .row')].filter(e=>e.scrollWidth>e.clientWidth+2).map(e=>e.tagName+':'+e.textContent)}));
   if(result.scroll>width+1||result.bad.length)throw Error(JSON.stringify({width,d,s,...result}));
   checks++;
  }
 }
 await page.evaluate(()=>{size('phone');go('dashboard')});
 await page.locator('#screen .play').click();
 if(!await page.locator('#screen .play').innerText().then(s=>s.includes('Pause')))throw Error('Direct play state failed');
 if(!await page.locator('#screen .dashboard').count())throw Error('Play expanded card');
 await page.locator('.title-action').click();
 await page.getByRole('button',{name:'+ Add podcast',exact:true}).click();
 await page.getByLabel('Podcast feed address').fill('broken');
 await page.getByRole('button',{name:'Preview podcast',exact:true}).click();
 if(await page.getByLabel('Podcast feed address').inputValue()!=='broken')throw Error('Invalid input lost');
 await page.getByLabel('Podcast feed address').fill('https://example.org/podcast.xml');
 await page.getByRole('button',{name:'Preview podcast',exact:true}).click();
 await page.getByRole('button',{name:'Subscribe',exact:true}).click();
 await page.getByRole('button',{name:'✓ Subscribed — view episodes',exact:true}).click();
 await page.locator('.episode .primary').first().click();
 if(!(await page.locator('.player').innerText()).toLowerCase().includes('field notes'))throw Error('Selected show playback mismatch');
 await page.getByRole('button',{name:'↩ Restore dashboard',exact:true}).click();
 if(!(await page.locator('.podcast-card').innerText()).includes('Field Notes'))throw Error('Restore lost player identity');
 await page.evaluate(()=>go('error'));
 await page.getByRole('button',{name:'Retry playback',exact:true}).click();
 if(!await page.locator('.columns').count())throw Error('Retry route failed');
 await page.evaluate(()=>go('queue'));
 await page.locator('#queue-0 button').last().click();
 if(await page.locator('#queue-0').count())throw Error('Remove failed');
 await page.getByRole('button',{name:'Undo',exact:true}).click();
 if(!await page.locator('#queue-0').count())throw Error('Undo failed');
 if(errors.length)throw Error(errors.join('\n'));
 const receipt={status:'passed',scope:'Design prototype only; no Android/feed/audio acceptance',layoutChecks:checks,viewportWidths:[1440,768,390],formFactors:['tv','tablet','phone'],scenarios:6,flows:['direct transport without expansion','feed validation retains input','preview and explicit subscribe','selected-show player identity','dashboard restore','network retry','queue remove and undo'],externalRequests:0,pageErrors:errors,captures:['dashboard.png','library.png','subscribe-phone.png']};
 fs.writeFileSync(root+'/validation.json',JSON.stringify(receipt,null,2)+'\n');
 console.log(JSON.stringify(receipt));await browser.close();
})().catch(e=>{console.error(e);process.exit(1)});
