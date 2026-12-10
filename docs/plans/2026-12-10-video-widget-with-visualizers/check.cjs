// Renders each scene to a PNG and fails on external requests, page errors or overflowing controls.
const {chromium}=require('/workspace/artifacts/phone-browser/node_modules/playwright');
const root='/workspace/docs/plans/2026-12-10-video-widget-with-visualizers';
(async()=>{
 const browser=await chromium.launch();
 const page=await browser.newPage({viewport:{width:1440,height:900}});
 const errors=[];
 page.on('pageerror',e=>errors.push(e.message));
 page.on('request',r=>{if(!/^(file:|data:)/.test(r.url()))errors.push(r.url());});
 await page.goto('file://'+root+'/index.html');
 const ids=await page.evaluate(()=>[...document.querySelectorAll('.scene')].map(s=>s.dataset.id));
 for(const id of ids){
  await page.evaluate(i=>go(i),id);
  const bad=await page.evaluate(()=>[...document.querySelectorAll('.scene.on .btn,.scene.on .row,.scene.on .opt')].filter(e=>e.scrollWidth>e.clientWidth+2).map(e=>e.textContent.trim().slice(0,40)));
  if(bad.length)errors.push(id+' overflow: '+bad.join(' | '));
  await page.locator('#screen').screenshot({path:root+'/'+id+'.png'});
 }
 await page.evaluate(()=>go('library'));
 await page.screenshot({path:root+'/index.png'});
 await browser.close();
 if(errors.length){console.error(errors.join('\n'));process.exit(1)}
 console.log('scenes rendered:',ids.join(', '));
})();
