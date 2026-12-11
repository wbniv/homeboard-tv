// Renders each mockup to a same-basename PNG at 1440x900 and fails on external requests,
// page errors, a page larger than 1440x900, text that overflows its box, or a clipped panel.
// Host, no image pull:  CHROME=/usr/bin/google-chrome node docs/plans/2026-12-11-audio-reactive-screensaver/check.cjs
// (Playwright comes from artifacts/phone-browser/node_modules, as in the VLC parity extras bundle.)
const path=require('path');
const root=__dirname;
const {chromium}=require(path.join(root,'../../../artifacts/phone-browser/node_modules/playwright'));
const pages=['calm-playing','calm-quiet','spectrum','scope','list','options','preview-demo','reduced-motion','fade'];
(async()=>{
 const browser=await chromium.launch(process.env.CHROME?{executablePath:process.env.CHROME}:{});
 const errors=[];
 for(const name of pages){
  const page=await browser.newPage({viewport:{width:1440,height:900}});
  page.on('pageerror',e=>errors.push(name+': '+e.message));
  page.on('request',r=>{if(!/^(file:|data:)/.test(r.url()))errors.push(name+': external '+r.url());});
  await page.goto('file://'+path.join(root,name+'.html'));
  await page.evaluate(()=>document.fonts.ready);
  const bad=await page.evaluate(()=>{
   const out=[];
   if(document.documentElement.scrollHeight>900||document.documentElement.scrollWidth>1440)out.push('page larger than 1440x900');
   for(const e of document.querySelectorAll('button,.opt,.chip,.seg span,.cap .n,.frame p'))
    if(getComputedStyle(e).textOverflow!=='ellipsis'&&e.scrollWidth>e.clientWidth+2)out.push('overflow: '+e.textContent.trim().slice(0,40));
   for(const e of document.querySelectorAll('.pane,.card,.row,.cap,.frame,.line,main'))
    if(e.scrollHeight>e.clientHeight+2)out.push('clipped: '+e.className+' '+e.textContent.trim().slice(0,30));
   for(const r of document.querySelectorAll('.row')){
    const box=r.getBoundingClientRect();
    for(const b of r.children){const c=b.getBoundingClientRect();if(c.left<box.left-1||c.right>box.right+1)out.push('row overflow: '+b.textContent.trim().slice(0,20));}
   }
   const f=document.querySelector('footer');
   if(f){const fr=f.getBoundingClientRect();for(const p of document.querySelectorAll('.pane')){if(p.getBoundingClientRect().bottom>fr.top)out.push('pane under footer: '+p.textContent.trim().slice(0,20));}}
   return out;
  });
  bad.forEach(b=>errors.push(name+' '+b));
  await page.screenshot({path:path.join(root,name+'.png')});
  await page.close();
 }
 await browser.close();
 if(errors.length){console.error(errors.join('\n'));process.exit(1)}
 console.log('mockups rendered:',pages.join(', '));
})();
