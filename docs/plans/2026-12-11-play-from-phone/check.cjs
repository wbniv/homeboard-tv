// Renders each mockup to a same-basename PNG at 1440x900 and fails on external requests,
// page errors, or text that overflows its box.
// docker run --rm -v "$PWD:/workspace" -w /workspace mcr.microsoft.com/playwright:v1.59.1-noble node docs/plans/2026-12-11-play-from-phone/check.cjs
const {chromium}=require('/workspace/artifacts/phone-browser/node_modules/playwright');
const root='/workspace/docs/plans/2026-12-11-play-from-phone';
const pages=['phone-page','phone-page-errors','share-sheet','tv-states'];
(async()=>{
 const browser=await chromium.launch();
 const errors=[];
 for(const name of pages){
  const page=await browser.newPage({viewport:{width:1440,height:900}});
  page.on('pageerror',e=>errors.push(name+': '+e.message));
  page.on('request',r=>{if(!/^(file:|data:)/.test(r.url()))errors.push(name+': external '+r.url());});
  await page.goto('file://'+root+'/'+name+'.html');
  const bad=await page.evaluate(()=>{
   const out=[];
   if(document.documentElement.scrollHeight>900||document.documentElement.scrollWidth>1440)out.push('page larger than 1440x900');
   for(const e of document.querySelectorAll('.btn,.b,.opt,.cap,.t,.nt'))
    if(getComputedStyle(e).textOverflow!=='ellipsis'&&e.scrollWidth>e.clientWidth+2)out.push('overflow: '+e.textContent.trim().slice(0,40));
   for(const e of document.querySelectorAll('.phone,.tv,.card,.dialog'))
    if(e.scrollHeight>e.clientHeight+2)out.push('clipped: '+(e.className)+' '+e.textContent.trim().slice(0,30));
   return out;
  });
  bad.forEach(b=>errors.push(name+' '+b));
  await page.screenshot({path:root+'/'+name+'.png'});
  await page.close();
 }
 await browser.close();
 if(errors.length){console.error(errors.join('\n'));process.exit(1)}
 console.log('mockups rendered:',pages.join(', '));
})();
