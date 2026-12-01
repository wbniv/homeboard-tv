"use strict";
(() => {
  const status = document.querySelector("#status"), authorize = document.querySelector("#authorize"), choose = document.querySelector("#choose"), input = document.querySelector("#board"), send = document.querySelector("#send"), boards=document.querySelector("#boards"), chooseLabel=document.querySelector("#choose-label"), listStatus=document.querySelector("#board-list-status");
  const th=(navigator.language||"").toLowerCase().startsWith("th");
  const tr=(en,thai)=>th?thai:en;
  document.documentElement.lang=th?"th":"en";
  document.querySelector("#title").textContent=tr("Connect Trello","เชื่อมต่อ Trello");
  document.querySelector("#intro").textContent=tr("Show one board on your TV. Trello will ask for read access to your account’s boards until you revoke it.","แสดงหนึ่งบอร์ดบนทีวี Trello จะขอสิทธิ์อ่านบอร์ดในบัญชีของคุณจนกว่าคุณจะเพิกถอน");
  document.querySelector("#board-label").textContent=tr("Or enter a board URL or ID","หรือป้อนลิงก์หรือรหัสบอร์ด");
  chooseLabel.textContent=tr("Choose a board","เลือกบอร์ด");
  document.querySelector("#hint").textContent=tr("Your TV will ask you to confirm. Trello access remains until revoked, even if you cancel setup.","ทีวีจะให้คุณยืนยัน สิทธิ์ Trello ยังคงอยู่จนกว่าจะเพิกถอน แม้ยกเลิกการตั้งค่า");
  authorize.textContent=tr("Continue to Trello","ไปที่ Trello");send.textContent=tr("Connect this board","เชื่อมต่อบอร์ดนี้");
  const appKey = window.HOMEBOARD_TRELLO_API_KEY;
  const b64 = bytes => btoa(String.fromCharCode(...bytes)).replace(/\+/g,"-").replace(/\//g,"_").replace(/=+$/,"");
  const decode = text => Uint8Array.from(atob(text.replace(/-/g,"+").replace(/_/g,"/")+"===".slice((text.length+3)%4)), c => c.charCodeAt(0));
  const saved = "homeboard-trello-enrollment";
  const fragment = new URLSearchParams(location.hash.slice(1));
  let pair, token = "";
  const fail = message => { status.textContent = message; };
  function localAddress(value) {
    try {
      const u = new URL(value), parts = u.hostname.split(".").map(Number);
      return u.protocol === "http:" && !u.username && !u.password && u.pathname === "/enroll" && !u.search && !u.hash && parts.length === 4 && parts.every(n=>Number.isInteger(n)&&n>=0&&n<=255) && (parts[0]===10 || parts[0]===192&&parts[1]===168 || parts[0]===172&&parts[1]>=16&&parts[1]<=31);
    } catch { return false; }
  }
  try {
    if(fragment.has("session") && fragment.has("secret") && fragment.has("device")) {
      pair = {session:fragment.get("session"), secret:fragment.get("secret"), device:fragment.get("device")};
      if (!localAddress(pair.device) || decode(pair.session).length!==16 || decode(pair.secret).length!==32) throw Error(tr("Invalid pairing code","รหัสจับคู่ไม่ถูกต้อง"));
      sessionStorage.setItem(saved,JSON.stringify(pair));
    } else if(fragment.has("token") || fragment.has("error")) {
      pair=JSON.parse(sessionStorage.getItem(saved));token=fragment.get("token")||"";
      if(fragment.has("error"))throw Error(tr("Trello authorization was cancelled.","ยกเลิกการอนุญาต Trello แล้ว"));
    }
    history.replaceState(null,"",location.pathname);
    if(!pair || !localAddress(pair.device) || decode(pair.session).length!==16 || decode(pair.secret).length!==32)throw Error(tr("Scan the code on your TV to start.","สแกนรหัสบนทีวีเพื่อเริ่ม"));
    if(!/^[A-Za-z0-9_-]{8,256}$/.test(appKey||"") || appKey === "REPLACE_WITH_REGISTERED_APPLICATION_KEY")throw Error(tr("Trello setup is not configured yet.","ยังไม่ได้ตั้งค่าการเชื่อมต่อ Trello"));
    if(!token){status.textContent=tr("Continue to Trello to authorize read access.","ไปที่ Trello เพื่ออนุญาตสิทธิ์อ่าน");authorize.hidden=false;}
    else if(!/^[A-Za-z0-9_-]{8,256}$/.test(token))throw Error(tr("Trello did not return a valid authorization.","Trello ไม่ได้ส่งการอนุญาตที่ถูกต้อง"));
    else {status.textContent=tr("Trello authorization granted. Choose the board for your TV.","อนุญาต Trello แล้ว เลือกบอร์ดสำหรับทีวี");choose.hidden=false;loadBoards();}
  } catch(e){history.replaceState(null,"",location.pathname);fail(e.message||"Unable to start setup.");return;}
  async function loadBoards(){
    listStatus.textContent=tr("Loading boards…","กำลังโหลดบอร์ด…");
    try{
      const r=await fetch("https://api.trello.com/1/members/me/boards?filter=open&fields=id,name",{headers:{Authorization:`OAuth oauth_consumer_key="${appKey}", oauth_token="${token}"`}});
      if(!r.ok)throw Error();const list=await r.json();if(!Array.isArray(list))throw Error();
      const first=document.createElement("option");first.value="";first.textContent=tr("Select a board","เลือกบอร์ด");boards.append(first);
      for(const item of list){if(!item||!/^[A-Za-z0-9]{24}$/.test(item.id)||typeof item.name!=="string")continue;const option=document.createElement("option");option.value=item.id;option.textContent=item.name;boards.append(option);}
      boards.hidden=false;chooseLabel.hidden=false;listStatus.textContent="";
    }catch{listStatus.textContent=tr("Couldn’t load the board list. Enter its URL below.","โหลดรายชื่อบอร์ดไม่ได้ ป้อนลิงก์บอร์ดด้านล่าง");}
  }
  authorize.addEventListener("click",()=>{
    const url=new URL("https://trello.com/1/authorize");
    for(const [key,value] of Object.entries({key:appKey,name:"Homeboard TV",scope:"read",expiration:"never",response_type:"token",callback_method:"fragment",return_url:location.origin+location.pathname}))url.searchParams.set(key,value);
    location.assign(url.href);
  });
  boards.addEventListener("change",()=>{if(boards.value)input.value="";});
  input.addEventListener("input",()=>{if(input.value)boards.value="";});
  async function pollResult(connection){
    const encoder=new TextEncoder();
    try {
      const root=await crypto.subtle.importKey("raw",decode(connection.secret),{name:"HMAC",hash:"SHA-256"},false,["sign"]);
      const derived=await crypto.subtle.sign("HMAC",root,encoder.encode("homeboard-trello-status-v1"));
      const key=await crypto.subtle.importKey("raw",derived,{name:"HMAC",hash:"SHA-256"},false,["sign","verify"]);
      const endpoint=new URL(connection.device);endpoint.pathname="/status";
      const deadline=Date.now()+120000;
      while(Date.now()<deadline){
        const nonce=b64(crypto.getRandomValues(new Uint8Array(16)));
        const signature=b64(new Uint8Array(await crypto.subtle.sign("HMAC",key,encoder.encode(`query|${connection.session}|${nonce}`))));
        const controller=new AbortController(),timer=setTimeout(()=>controller.abort(),5000);
        let response;
        try{response=await fetch(endpoint.href,{method:"POST",mode:"cors",targetAddressSpace:"local",headers:{"Content-Type":"application/json"},signal:controller.signal,body:JSON.stringify({session:connection.session,nonce,signature})});}finally{clearTimeout(timer);}
        if(!response.ok)throw Error();const result=await response.json();
        if(!["pending","connected","failed","cancelled"].includes(result.state)||!await crypto.subtle.verify("HMAC",key,decode(result.signature),encoder.encode(`reply|${connection.session}|${nonce}|${result.state}`)))throw Error();
        if(result.state==="connected"){fail(tr("Connected. Your board is ready on the TV.","เชื่อมต่อแล้ว บอร์ดพร้อมแสดงบนทีวี"));return;}
        if(result.state==="failed"){fail(tr("The TV could not connect. Check the TV and try again.","ทีวีเชื่อมต่อไม่ได้ ตรวจสอบทีวีแล้วลองอีกครั้ง"));return;}
        if(result.state==="cancelled"){fail(tr("Setup was cancelled on the TV.","ยกเลิกการตั้งค่าบนทีวีแล้ว"));return;}
        await new Promise(resolve=>setTimeout(resolve,2000));
      }
      throw Error();
    }catch{fail(tr("Couldn’t confirm the result. Check your TV.","ยืนยันผลไม่ได้ โปรดตรวจสอบทีวี"));}
  }
  send.addEventListener("click",async()=>{
    const value=input.value.trim()||boards.value;let board=value;
    try { const url=new URL(value);if(url.hostname!=="trello.com"||url.protocol!=="https:"||url.pathname.split("/")[1]!=="b")throw Error();board=url.pathname.split("/")[2]||""; } catch { if(value.includes("/")){fail(tr("Enter a Trello board URL or ID.","ป้อนลิงก์หรือรหัสบอร์ด Trello"));return;} }
    if(!/^(?:[A-Za-z0-9]{8}|[A-Za-z0-9]{24})$/.test(board)){fail(tr("Enter a Trello board URL or ID.","ป้อนลิงก์หรือรหัสบอร์ด Trello"));return;}
    send.disabled=true;fail(tr("Sending securely to your TV…","กำลังส่งไปยังทีวีอย่างปลอดภัย…"));
    try {
      const key=await crypto.subtle.importKey("raw",decode(pair.secret),"AES-GCM",false,["encrypt"]),iv=crypto.getRandomValues(new Uint8Array(12));
      const plaintext=new TextEncoder().encode(JSON.stringify({board,key:appKey,token}));
      const ciphertext=await crypto.subtle.encrypt({name:"AES-GCM",iv,additionalData:decode(pair.session),tagLength:128},key,plaintext);
      plaintext.fill(0);
      const response=await fetch(pair.device,{method:"POST",mode:"cors",targetAddressSpace:"local",headers:{"Content-Type":"application/json"},body:JSON.stringify({session:pair.session,iv:b64(iv),ciphertext:b64(new Uint8Array(ciphertext))})});
      if(!response.ok)throw Error();
      token="";sessionStorage.removeItem(saved);choose.hidden=true;fail(tr("Sent to your TV. Confirm the board there to finish.","ส่งไปยังทีวีแล้ว ยืนยันบอร์ดบนทีวีเพื่อเสร็จสิ้น"));
      pollResult(pair);pair=null;
    }catch{send.disabled=false;fail(tr("No confirmation from the TV. Check for a board prompt; if there is none, check local-network permission and retry. Some browsers cannot connect directly.","ไม่ได้รับการยืนยันจากทีวี ตรวจสอบว่ามีหน้าต่างบอร์ดหรือไม่ หากไม่มีให้ตรวจสอบสิทธิ์เครือข่ายภายในแล้วลองอีกครั้ง บางเบราว์เซอร์เชื่อมต่อโดยตรงไม่ได้"));}
  });
})();
