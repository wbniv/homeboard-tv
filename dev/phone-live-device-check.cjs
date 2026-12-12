/* Live phone editor against a real TV, in a coordinator-owned remote session (docs/plans/2026-12-12-live-sync-multi-client.md,
   verification step 10). Host Chrome plays the phones and the tablet over the LAN; the TV's remote keys approve each device and
   its screen is captured at each stage, so the TV can be seen not to move.
   Usage: ROOT=$PWD CHROME=/usr/bin/google-chrome node dev/phone-live-device-check.cjs JOB URL OUTDIR
   (JOB from `task chromecast:remote-start`; URL is the address in the TV's Configure from phone dialog, with its #invitation.) */
const ROOT=process.env.ROOT||'/workspace',CHROME=process.env.CHROME;
const {chromium,devices}=require(ROOT+'/artifacts/phone-browser/node_modules/playwright');
const {execFileSync}=require('child_process'),assert=require('assert'),fs=require('fs'),path=require('path');
const [job,url,out]=process.argv.slice(2);fs.mkdirSync(out,{recursive:true});
const remote=(...keys)=>execFileSync('task',['chromecast:remote-sequence','JOB='+job,'KEYS='+keys.join(',')],{cwd:ROOT,encoding:'utf8'});
const frame=name=>{const r=execFileSync('task',['chromecast:remote-frame','JOB='+job],{cwd:ROOT,encoding:'utf8'}),file=/"path": "([^"]+)"/.exec(r)[1];fs.copyFileSync(file,path.join(out,name+'.png'));return path.join(out,name+'.png');};
const saved=p=>p.waitForFunction(()=>/Saved on/.test(document.querySelector('#actions .live-status')?.textContent||''),null,{timeout:15000});
const pressed=p=>p.locator('.segments button[aria-pressed="true"]').first().textContent();
const clock=()=>Number(process.hrtime.bigint()/1000000n);
(async()=>{
 const browser=await chromium.launch(CHROME?{executablePath:CHROME}:{}),errors=[];
 const pair=async(profile,label)=>{const page=await browser.newPage({...profile});page.setDefaultTimeout(20000);if(process.env.TRACE)page.on('response',async r=>{if(/\/api\/(ops|live-)/.test(r.url())){let b='';try{b=(await r.text()).slice(0,260);}catch(_){}console.log('  ['+label+'] '+r.request().url().split('/api/')[1]+' '+r.status()+' '+(r.request().postData()||'').slice(0,180)+' → '+b);}});page.on('pageerror',e=>errors.push(label+': '+e.message));
  await page.goto(url);await page.locator('.pair-code').waitFor();const code=await page.locator('.pair-code').innerText();
  remote('DPAD_CENTER');   // Allow is focused when the dialog opens
  await page.locator('.widget-list .widget-row').first().waitFor();console.log('paired',label,'code',code,'as',await page.locator('#target summary').innerText());return page;};
 const phone=await pair(devices['Pixel 7'],'Pixel'),tablet=await pair(devices['Galaxy Tab S4'],'Tablet');
 console.log('TV after pairing:',frame('01-two-devices-paired'));
 let restore=async()=>{};
 const rainRow=p=>p.locator('.widget-list .widget-row').filter({hasText:'Rain'}).first();
 await rainRow(phone).click();await rainRow(tablet).click();
 const hours=async p=>Number(await pressed(p));const start=await hours(phone),startDays=await phone.getByLabel('Following days',{exact:true}).inputValue();const pick=[6,12,24,48].filter(h=>h!==start);
 restore=async()=>{await phone.getByRole('button',{name:process.env.HOURS_REST||String(start),exact:true}).click();await phone.getByLabel('Following days',{exact:true}).selectOption(startDays);await saved(phone);};
 // 1. The Pixel edits; the tablet shows it with no tap.
 const t0=clock();await phone.getByRole('button',{name:String(pick[0]),exact:true}).click();await saved(phone);const tSaved=clock();
 await tablet.waitForFunction(h=>document.querySelector('.segments button[aria-pressed="true"]')?.textContent===String(h),pick[0],{timeout:8000});
 console.log('1. Pixel changed Rain hours',start,'→',pick[0],': saved after',tSaved-t0,'ms; the tablet showed it',clock()-tSaved,'ms later; tablet says:',JSON.stringify(await tablet.locator('#message').innerText()));
 console.log('TV after the Pixel edit:',frame('02-after-pixel-edit'));
 // 3. Both change the same field at nearly the same time: they end up agreeing.
 await Promise.all([phone.getByRole('button',{name:String(pick[1]),exact:true}).click(),tablet.getByRole('button',{name:String(pick[2]),exact:true}).click()]);
 await Promise.all([saved(phone),saved(tablet)]);
 const agree=async()=>{for(let i=0;i<40;i++){if(await pressed(phone)===await pressed(tablet))return;await phone.waitForTimeout(250);}throw new Error('the two devices never agreed');};   // a failure guard, not a success path
 await agree();console.log('3. same field changed together: both devices show',await pressed(phone));
 // 6. Undo is per device: the Pixel changes the days, the tablet changes the hours; the Pixel's Undo takes back only the days.
 const daysOf=p=>p.getByLabel('Following days',{exact:true}).inputValue();
 const days0=await daysOf(phone),days1=String((Number(days0)+1)%7),hoursNow=await pressed(phone),hoursTablet=String([6,12,24,48].find(h=>String(h)!==hoursNow));
 await phone.getByLabel('Following days',{exact:true}).selectOption(days1);await saved(phone);
 await tablet.getByRole('button',{name:hoursTablet,exact:true}).click();if(process.env.TRACE){await tablet.waitForTimeout(1500);console.log('  tablet after click: pressed',await pressed(tablet),'status',JSON.stringify(await tablet.locator('#actions').innerText()),'message',JSON.stringify(await tablet.locator('#message').innerText()));}
 await saved(tablet);
 await phone.waitForFunction(h=>document.querySelector('.segments button[aria-pressed="true"]')?.textContent===h,hoursTablet,{timeout:8000}).catch(async e=>{console.log('PHONE DID NOT FOLLOW. phone pressed:',await pressed(phone),'tablet pressed:',await pressed(tablet),'phone message:',JSON.stringify(await phone.locator('#message').innerText()),'phone actions:',JSON.stringify(await phone.locator('#actions').innerText()),'tablet actions:',JSON.stringify(await tablet.locator('#actions').innerText()),'tablet message:',JSON.stringify(await tablet.locator('#message').innerText()));throw e;});
 await phone.getByRole('button',{name:'Undo',exact:true}).click();
 await phone.waitForFunction(d=>document.querySelector('[aria-label="Following days"]')?.value===d,days0,{timeout:10000});
 assert.equal(await pressed(phone),hoursTablet,'the tablet\'s hours change stays');
 await tablet.waitForFunction(d=>document.querySelector('[aria-label="Following days"]')?.value===d,days0,{timeout:8000});
 console.log('6. Pixel Undo took back its days change',days1,'→',days0,'only; the tablet\'s hours',hoursTablet,'stayed, and the tablet showed the undo. Message:',JSON.stringify(await phone.locator('#message').innerText()));
 // 2. A change made on the TV itself reaches the phones: the TV's Undo history takes back the newest phone change.
 const days2=String((Number(days0)+2)%7);await phone.getByLabel('Following days',{exact:true}).selectOption(days2);await saved(phone);
 await tablet.waitForFunction(d=>document.querySelector('[aria-label="Following days"]')?.value===d,days2,{timeout:8000});
 const tTV=clock();
 remote('DPAD_UP','DPAD_UP','DPAD_UP','DPAD_RIGHT','DPAD_RIGHT','DPAD_RIGHT','DPAD_RIGHT','DPAD_RIGHT','DPAD_RIGHT','DPAD_RIGHT','DPAD_CENTER','DPAD_CENTER','DPAD_DOWN');
 console.log('TV Undo history:',frame('03-tv-undo-history'));
 // The TV lists one Redo row first when anyone has something to redo; the newest phone change is then the second row.
 const listed=phone.waitForResponse(r=>r.url().endsWith('/api/live-history'));await phone.getByRole('button',{name:'History',exact:true}).click();
 const history=await(await listed).json();await phone.getByRole('button',{name:'‹ Back',exact:true}).click();await rainRow(phone).click();   // History is a page of its own: come back to the widget
 remote(history.redo.length?'DPAD_RIGHT':'DPAD_UP');
 await Promise.all([phone,tablet].map(p=>p.waitForFunction(d=>document.querySelector('[aria-label="Following days"]')?.value===d,days0,{timeout:10000})));
 console.log('2. TV Undo history took back the days change: both phones showed days',days0,'within',clock()-tTV,'ms of the first key (most of it is the remote\'s key presses)');
 console.log('TV after its own undo:',frame('04-tv-after-undo'));
 // Leave the TV as found.
 await restore();
 // 8. FULL=1: three more devices make five, and a sixth is turned away at once, with the reason on its page.
 const more=[];
 if(process.env.FULL){
  for(const [profile,label] of [[devices['iPhone 13'],'iPhone'],[devices['iPad Mini'],'iPad'],[devices['Pixel 5'],'Pixel 5']]){await new Promise(r=>setTimeout(r,3500));more.push(await pair(profile,label));}   // the TV spaces requests 3 s apart
  await new Promise(r=>setTimeout(r,3500));
  const sixth=await browser.newPage({...devices['Pixel 7']});await sixth.goto(url);
  await sixth.locator('#message').getByText(/already has 5 devices/).waitFor({timeout:15000});
  console.log('8. sixth device:',JSON.stringify(await sixth.locator('#message').innerText()));console.log('TV with five devices:',frame('05-tv-full'));
  more.push(sixth);
 }
 // Each device says it is done: only that device leaves, and the TV's list shrinks.
 for(const p of [phone,tablet,...more]){if(!(await p.locator('#target summary').count()))continue;await p.locator('#target summary').click();await p.getByRole('button',{name:'Done editing',exact:true}).click();await p.locator('#message').getByText(/ended|expired|session/i).waitFor().catch(()=>{});}
 assert.deepEqual(errors,[]);
 await browser.close();console.log('device check finished');
})().catch(e=>{console.error(e);process.exit(1);});
