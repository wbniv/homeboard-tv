const assert=require('assert'),fs=require('fs'),vm=require('vm'),{webcrypto,createDecipheriv,createHmac}=require('crypto');
const src=fs.readFileSync('/workspace/enrollment/trello/setup.js','utf8');
const secret=Buffer.alloc(32,42),session=Buffer.alloc(16,21),base64=b=>b.toString('base64url');
const storage=new Map(),fields={};for(const id of ['status','authorize','choose','board','send','title','intro','board-label','hint','boards','choose-label','board-list-status'])fields[id]={hidden:false,disabled:false,value:'',textContent:'',children:[],append(item){this.children.push(item);},addEventListener(_,fn){this.click=fn;}};
let received, resultMode='connected';
function run(hash){
 const location={hash,pathname:'/setup/',origin:'https://setup.example',assign(url){this.destination=url;}};
 const context={window:{HOMEBOARD_TRELLO_API_KEY:'abcdefgh'},document:{querySelector:s=>fields[s.slice(1)],createElement:()=>({}),documentElement:{}},navigator:{language:"en"},location,history:{replaceState(){}},URL,URLSearchParams,Uint8Array,TextEncoder,crypto:webcrypto,btoa,atob,AbortController,setTimeout,clearTimeout,
 sessionStorage:{setItem:(k,v)=>storage.set(k,v),getItem:k=>storage.get(k)||null,removeItem:k=>storage.delete(k)},fetch:async(url,opts)=>{if(url.startsWith("https://api.trello.com/"))return {ok:true,json:async()=>[{id:"123456789012345678901234",name:"Fixture"}]};if(url.endsWith('/status')){if(resultMode==='network')throw Error('offline');const q=JSON.parse(opts.body),key=createHmac('sha256',secret).update('homeboard-trello-status-v1').digest();assert.equal(q.signature,base64(createHmac('sha256',key).update(`query|${q.session}|${q.nonce}`).digest()));const state=['failed','cancelled'].includes(resultMode)?resultMode:'connected',nonce=resultMode==='replay'?base64(Buffer.alloc(16)):q.nonce,signature=resultMode==='forged'?base64(Buffer.alloc(32)):base64(createHmac('sha256',key).update(`reply|${q.session}|${nonce}|${state}`).digest());return {ok:true,json:async()=>({state,signature})};}received={url,opts};return {ok:true};}};
 vm.runInNewContext(src,context);return location;
}
(async()=>{
 const device='http://192.168.1.10:8765/enroll';
 let loc=run('#'+new URLSearchParams({session:base64(session),secret:base64(secret),device}));assert.equal(fields.authorize.hidden,false);
 fields.authorize.click();assert.match(loc.destination,/scope=read/);assert(!loc.destination.includes(base64(secret)));
 run('#token=12345678');fields.board.value='https://trello.com/b/FqLtsSHz/test';await fields.send.click();
 assert.equal(received.url,device);const envelope=JSON.parse(received.opts.body);assert(!received.opts.body.includes('12345678'));
 const bytes=Buffer.from(envelope.ciphertext,'base64url'),decipher=createDecipheriv('aes-256-gcm',secret,Buffer.from(envelope.iv,'base64url'));decipher.setAAD(session);decipher.setAuthTag(bytes.subarray(-16));
 const plain=JSON.parse(Buffer.concat([decipher.update(bytes.subarray(0,-16)),decipher.final()]).toString());assert.equal(plain.board,'FqLtsSHz');assert.equal(plain.token,'12345678');assert.equal(storage.size,0);
 for(let i=0;i<100&&!fields.status.textContent.includes('Connected.');i++)await new Promise(r=>setTimeout(r,10));
 assert.match(fields.status.textContent,/Connected\./);
 for(const [mode,expected] of [['forged','Couldn’t confirm'],['replay','Couldn’t confirm'],['network','Couldn’t confirm'],['failed','could not connect'],['cancelled','cancelled on the TV']]){
  resultMode=mode;fields.send.disabled=false;run('#'+new URLSearchParams({session:base64(session),secret:base64(secret),device}));run('#token=12345678');fields.board.value='FqLtsSHz';await fields.send.click();
  for(let i=0;i<100&&!fields.status.textContent.includes(expected);i++)await new Promise(r=>setTimeout(r,10));
  assert(fields.status.textContent.includes(expected),`${mode}: ${fields.status.textContent}`);
 }
 console.log('PASS phone authorization state and authenticated encrypted handoff');
})().catch(e=>{console.error(e);process.exit(1)});
