(function(){
"use strict";
if(window.__finUniQBillScannerLoaded)return;
window.__finUniQBillScannerLoaded=true;
const KEY="pr_finance_data_v3";
const expenseCats=["Recharge","Bill","Credit Card","Loan EMI","Daily Expenses"];
const incomeCats=["Salary","Business Income","Rental Income","Pension","Other"];
const investmentCats=["Mutual Funds","Stocks","ETFs","Fixed Deposits (FD)","Recurring Deposits (RD)","PPF / EPF / VPF","NPS","Gold","Bonds & Debentures","Real Estate","Other"];
const subcats={"Recharge":["Mobile Recharge","DTH Recharge","Data Pack"],"Bill":["Electricity Bill","Internet Bill","Water Bill","Gas Bill","Insurance Bill","Other Bill"],"Credit Card":["Credit Card Payment","Credit Card Purchase","Credit Card Refund"],"Loan EMI":["Home Loan EMI","Personal Loan EMI","Gold Loan EMI","Other Loan EMI"],"Daily Expenses":["Household","Food","Fuel","Transportation","Vehicle Maintenance","Utilities","Rent","Insurance","Medical","Shopping","Education","Travel","Entertainment","Personal Care","Other"]};
const $=id=>document.getElementById(id);let queue=[],file=null,parsed=null,pending={},seq=0,savedCount=0;
const style=document.createElement("style");
style.textContent=`
#fuqBillFab{position:fixed;right:14px;bottom:88px;z-index:9998;border:0;border-radius:999px;padding:13px 17px;background:linear-gradient(135deg,#7654c8,#9878df);color:#fff;font-weight:800;box-shadow:0 7px 22px #50358a40;font-size:13px}
#fuqBillOverlay{position:fixed;inset:0;z-index:10000;background:#1c1730a8;display:none;align-items:flex-end;justify-content:center}
#fuqBillOverlay.open{display:flex}#fuqBillPanel{width:100%;max-width:720px;max-height:94vh;overflow:auto;background:#f7f4fc;color:#30294a;border-radius:22px 22px 0 0;padding:17px 15px calc(22px + env(safe-area-inset-bottom));font:14px Arial,sans-serif}
#fuqBillPanel *{box-sizing:border-box}#fuqBillPanel h2{font-size:20px;margin:0;color:#30234f}#fuqBillPanel p{font-size:11px;line-height:1.5;color:#77718a}
#fuqBillPanel .top{display:flex;align-items:center;justify-content:space-between;margin-bottom:12px}#fuqBillPanel .close{border:0;background:#eee8f8;color:#5d438f;border-radius:10px;width:38px;height:38px;font-size:23px}
#fuqBillPanel .drop{border:2px dashed #cbbce7;border-radius:15px;background:#fff;padding:20px;text-align:center;margin:12px 0}#fuqBillPanel .drop input{display:none}
#fuqBillPanel button.action{border:0;border-radius:10px;padding:11px 14px;background:#7654c8;color:#fff;font-weight:750;font-size:12px}
#fuqBillPanel button.alt{background:#eee8f8;color:#604697;border:1px solid #e1d8f1}
#fuqBillPanel .grid{display:grid;grid-template-columns:1fr 1fr;gap:9px}
#fuqBillPanel label{display:block;color:#716a84;font-size:11px;font-weight:700;margin:8px 0 4px}
#fuqBillPanel input,#fuqBillPanel select,#fuqBillPanel textarea{width:100%;padding:10px;border:1px solid #ded6eb;border-radius:9px;background:#fff;color:#30294a;font:13px Arial,sans-serif;margin:0}
#fuqBillPanel textarea{min-height:65px;resize:vertical}#fuqBillPanel .wide{grid-column:1/-1}
#fuqBillPanel .status{padding:10px;border-radius:10px;background:#f0ebfa;color:#65518b;font-size:11px;margin:10px 0}
#fuqBillPanel .warn{background:#fff5e7;color:#875b1b}#fuqBillPanel .actions{display:flex;gap:8px;margin-top:12px}#fuqBillPanel .actions button{flex:1}
`;
document.head.appendChild(style);
const overlay=document.createElement("div");overlay.id="fuqBillOverlay";
overlay.innerHTML=`<div id="fuqBillPanel" role="dialog" aria-modal="true"><div class="top"><div><small style="color:#856cb3;font-weight:800;letter-spacing:1px">FIN UNIQ · SMART SCAN</small><h2>Bill to Transaction</h2></div><button class="close" id="fuqBillClose">×</button></div>
<div id="fuqBillUpload"><p>Scan a paper receipt with your camera or choose images, PDFs and supported data files. Processing stays on this phone.</p>
<div class="drop"><div style="font-size:28px">📷　🧾</div><b>Choose bills or take a photo</b><p>JPG · PNG · WEBP · PDF · CSV · TXT · JSON · XML · OFX · QIF</p><input id="fuqBillFiles" type="file" accept="image/*,application/pdf,.pdf,text/csv,.csv,text/plain,.txt,application/json,.json,.xml,.ofx,.qif" multiple><button class="action" id="fuqBillBrowse">Select files</button><button class="action alt" id="fuqBillCamera">Take photo</button><input id="fuqBillCameraInput" type="file" accept="image/*" capture="environment" style="display:none"></div>
<div class="status">Images use on-device OCR. PDFs: up to 50 pages are checked and up to 8 relevant pages are used. CSV, TXT, JSON, XML, OFX and QIF are read locally. Excel workbooks must be exported as CSV first.</div><div class="status" id="fuqBillProgress">No file selected.</div></div>
<div id="fuqBillReview" style="display:none"><div class="status" id="fuqBillSource"></div><div class="grid">
<div class="wide"><label>Transaction name</label><input id="fuqBillMerchant" autocomplete="off" placeholder="Merchant or payment description"></div>
<div><label>Transaction date</label><input id="fuqBillDate" type="date"></div><div><label>Final amount (₹)</label><input id="fuqBillAmount" type="number" min="0" step=".01" inputmode="decimal"></div>
<div><label>Payment method</label><select id="fuqBillPayment"><option value="">Not detected</option><option>Credit Card</option><option>Debit Card</option><option>UPI</option><option>Cash</option><option>Bank Transfer</option><option>Wallet</option><option>Cheque</option></select></div><div><label>Account / transaction reference (optional)</label><input id="fuqBillCard" autocomplete="off" placeholder="Bank account / UPI reference"></div><div><label>Type</label><select id="fuqBillType"><option>Expense</option><option>Income</option></select></div>
<div><label>Category</label><select id="fuqBillCategory"></select></div><div><label>Subcategory</label><select id="fuqBillSubcategory"></select></div></div>
<div class="status" id="fuqBillDuplicate">Check the transaction name, date and final amount. Nothing is saved until you confirm.</div>
<div class="actions"><button class="action alt" id="fuqBillBack">Back</button><button class="action" id="fuqBillSave">Confirm & add</button></div><p id="fuqBillQueue"></p></div>`;
document.body.appendChild(overlay);
const smsStyle=document.createElement("style");
smsStyle.textContent=`
#fuqSmsOverlay{position:fixed;inset:0;z-index:10002;background:#1c1730a8;display:none;align-items:flex-end;justify-content:center}
#fuqSmsOverlay.open{display:flex}#fuqSmsPanel{width:100%;max-width:720px;max-height:90vh;overflow:auto;background:#f7f4fc;color:#30294a;border-radius:22px 22px 0 0;padding:17px 15px calc(22px + env(safe-area-inset-bottom));font:14px Arial,sans-serif}
#fuqSmsPanel h2{font-size:19px;margin:0;color:#30234f}#fuqSmsPanel p{font-size:11px;line-height:1.5;color:#77718a}
#fuqSmsPanel textarea{width:100%;min-height:145px;padding:12px;border:1px solid #ded6eb;border-radius:11px;background:#fff;color:#30294a;font:13px Arial,sans-serif;resize:vertical}
#fuqSmsPanel .sms-top{display:flex;justify-content:space-between;align-items:center;margin-bottom:12px}
#fuqSmsPanel button{border:0;border-radius:10px;padding:11px 14px;background:#7654c8;color:#fff;font-weight:750;font-size:12px}
#fuqSmsPanel button.alt{background:#eee8f8;color:#604697;border:1px solid #e1d8f1}
#fuqSmsPanel .sms-actions{display:flex;gap:8px;margin-top:10px}#fuqSmsPanel .sms-actions button{flex:1}
`;
document.head.appendChild(smsStyle);
const smsOverlay=document.createElement("div");smsOverlay.id="fuqSmsOverlay";
smsOverlay.innerHTML=`<div id="fuqSmsPanel" role="dialog" aria-modal="true"><div class="sms-top"><div><small style="color:#856cb3;font-weight:800;letter-spacing:1px">FIN UNIQ · MESSAGE IMPORT</small><h2>Import SMS / Payment Message</h2></div><button class="alt" id="fuqSmsClose" aria-label="Close">×</button></div><p>Paste a bank, UPI or wallet transaction message, or share one from your messaging app. Extraction happens on this device. Review every field before saving.</p><textarea id="fuqSmsText" placeholder="Paste the complete payment SMS here…"></textarea><div class="sms-actions"><button class="alt" id="fuqSmsClear">Clear</button><button id="fuqSmsExtract">Extract details</button></div><p id="fuqSmsStatus" aria-live="polite"></p></div>`;
document.body.appendChild(smsOverlay);
function openSms(text){smsOverlay.classList.add("open");document.body.style.overflow="hidden";if(typeof text==="string"&&text.trim())$("fuqSmsText").value=text.trim();$("fuqSmsStatus").textContent="No SMS is saved automatically. Extract and review the detected details."}
function closeSms(){smsOverlay.classList.remove("open");document.body.style.overflow="";}
$("fuqSmsClose").onclick=closeSms;smsOverlay.onclick=e=>{if(e.target===smsOverlay)closeSms()};
$("fuqSmsClear").onclick=()=>{$("fuqSmsText").value="";$("fuqSmsStatus").textContent="Message cleared."};
$("fuqSmsExtract").onclick=()=>{const message=$("fuqSmsText").value.trim();if(message.length<12){$("fuqSmsStatus").textContent="Paste a complete transaction message first.";return;}try{parsed=parseText(message,"SMS message","txt");file={name:"SMS message"};queue=[];closeSms();open();showReview();}catch(e){$("fuqSmsStatus").textContent="Could not extract this message. Check the text and try again."}};
window.FinUniQReceiveSharedText=function(text){openSms(String(text||""));};
const fab=document.createElement("button");fab.id="fuqBillFab";fab.textContent="▧  Scan a bill";fab.style.display="none";document.body.appendChild(fab);
function addHeaderScannerActions(){
 const heading=document.querySelector("#transactions .tx-entry-heading");
 if(!heading||document.getElementById("fuqHeaderScanButton"))return;
 const actions=document.createElement("div");
 actions.className="fuq-transaction-scan-actions";
 actions.style.cssText="display:flex;align-items:center;justify-content:flex-end;gap:7px;flex:0 0 auto;";
 const make=(id,label,svg,bg,color)=>{const b=document.createElement("button");b.id=id;b.type="button";b.setAttribute("aria-label",label);b.setAttribute("title",label);b.innerHTML=svg;b.style.cssText="width:36px;height:36px;min-width:36px;display:inline-flex;align-items:center;justify-content:center;border:1px solid #E1D7F0;border-radius:10px;background:"+bg+";color:"+color+";padding:7px;cursor:pointer;";return b};
 const scan=make("fuqHeaderScanButton","Scan a bill",'<svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M4 7V5a1 1 0 0 1 1-1h2M17 4h2a1 1 0 0 1 1 1v2M20 17v2a1 1 0 0 1-1 1h-2M7 20H5a1 1 0 0 1-1-1v-2"/><rect x="7" y="7" width="10" height="10" rx="2"/><circle cx="12" cy="12" r="2"/></svg>',"#F0EBFC","#65409A");
 const sms=make("fuqHeaderSmsButton","Import SMS or payment message",'<svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M4 5.5A2.5 2.5 0 0 1 6.5 3h11A2.5 2.5 0 0 1 20 5.5v9a2.5 2.5 0 0 1-2.5 2.5H10l-5 4v-4.7a2.5 2.5 0 0 1-1-1.8z"/><path d="M8 8h8M8 12h5"/></svg>',"#F3EDFF","#7654C8");
 const upload=make("fuqHeaderUploadButton","Upload bill image or file",'<svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M12 16V4m-5 5 5-5 5 5"/><path d="M5 14v5a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1v-5"/></svg>',"#EAF2FF","#2864A0");
 actions.append(scan,upload,sms);
 heading.appendChild(actions);
 scan.addEventListener("click",()=>{open();setTimeout(()=>$("fuqBillCameraInput").click(),180)});
 upload.addEventListener("click",()=>{open();setTimeout(()=>$("fuqBillBrowse").click(),100)});
 sms.addEventListener("click",()=>openSms());
}
addHeaderScannerActions();
function updateCategories(selected,subselected){const type=$("fuqBillType").value;const list=type==="Income"?incomeCats:expenseCats;$("fuqBillCategory").innerHTML=list.map(c=>'<option>'+c+'</option>').join("");if(selected&&list.includes(selected))$("fuqBillCategory").value=selected;updateSubcategories(subselected)}
function updateSubcategories(selected){const cat=$("fuqBillCategory").value;const list=subcats[cat]||[];$("fuqBillSubcategory").innerHTML=list.length?list.map(c=>'<option>'+c+'</option>').join(""):'<option value="">Not applicable</option>';if(selected&&list.includes(selected))$("fuqBillSubcategory").value=selected}
$("fuqBillType").onchange=()=>updateCategories();$("fuqBillCategory").onchange=()=>updateSubcategories();
function open(){overlay.classList.add("open");document.body.style.overflow="hidden";$("fuqBillProgress").textContent="Choose a clear bill photo, PDF, or supported file. Processing stays on this phone.";$("fuqBillProgress").classList.remove("warn")}
function close(){overlay.classList.remove("open");document.body.style.overflow="";queue=[];file=null}
fab.onclick=open;$("fuqBillClose").onclick=close;overlay.onclick=e=>{if(e.target===overlay)close()};
$("fuqBillBrowse").onclick=()=>$("fuqBillFiles").click();
$("fuqBillCamera").onclick=()=>$("fuqBillCameraInput").click();
$("fuqBillCameraInput").onchange=e=>{queue=Array.from(e.target.files||[]);processNext();e.target.value=""};
$("fuqBillBack").onclick=()=>{$("fuqBillReview").style.display="none";$("fuqBillUpload").style.display="block"};
$("fuqBillFiles").onchange=e=>{queue=Array.from(e.target.files||[]);processNext();e.target.value=""};
function readAsDataURL(f){return new Promise((res,rej)=>{const r=new FileReader();r.onload=()=>res(String(r.result));r.onerror=()=>rej(Error("Could not read file"));r.readAsDataURL(f)})}
function ocr(f,pdf){return readAsDataURL(f).then(data=>new Promise((resolve,reject)=>{if(!window.FinUniQBillScannerNative){reject(Error("On-device OCR is unavailable. Build the latest Version-Beta APK."));return}const id="bill-"+(++seq);pending[id]={resolve,reject};try{if(pdf)FinUniQBillScannerNative.recognizePdf(data,id);else FinUniQBillScannerNative.recognizeImage(data,id)}catch(e){delete pending[id];reject(e)}}))}
async function processNext(){if(!queue.length){$("fuqBillProgress").textContent="All selected files reviewed.";file=null;$("fuqBillReview").style.display="none";$("fuqBillUpload").style.display="block";if(savedCount>0){savedCount=0;setTimeout(()=>location.reload(),900)}return}
file=queue.shift();$("fuqBillUpload").style.display="block";$("fuqBillReview").style.display="none";$("fuqBillProgress").textContent="Reading "+file.name+"…";
try{const ext=(file.name.split(".").pop()||"").toLowerCase();let text;
const imageFile=file.type.startsWith("image/")||["jpg","jpeg","png","webp","heic","heif"].includes(ext);
const pdfFile=ext==="pdf"||file.type==="application/pdf";
if(imageFile&&file.size>18*1024*1024)throw Error("This image is larger than 18 MB. Choose a smaller image or take a new photo.");
if(pdfFile&&file.size>60*1024*1024)throw Error("This PDF is larger than 60 MB. Split it into smaller files and try again.");
if(!imageFile&&!pdfFile&&file.size>25*1024*1024)throw Error("This file is larger than 25 MB. Choose a smaller file.");
if(imageFile)text=await ocr(file,false);else if(pdfFile)text=await ocr(file,true);else if(["csv","txt","json","xml","ofx","qif"].includes(ext)||file.type.startsWith("text/")||file.type==="application/json"){if(file.size>25*1024*1024)throw Error("Text file is larger than 25 MB. Split it into smaller files and scan the relevant bill.");text=await file.text();}else throw Error("Unsupported format. Export Excel as CSV and try again.");
parsed=parseText(text,file.name,ext);showReview()}catch(e){$("fuqBillProgress").textContent=file.name+": "+(e.message||"Could not read file");$("fuqBillProgress").classList.add("warn");file=null}}
function onNativeText(id,text,error){const p=pending[id];if(!p)return;delete pending[id];error?p.reject(Error(error)):p.resolve(text||"")}
function csvSplit(line){const out=[];let value="",quoted=false;for(let i=0;i<line.length;i++){const c=line[i];if(c==='"'){if(quoted&&line[i+1]==='"'){value+='"';i++}else quoted=!quoted}else if(c===","&&!quoted){out.push(value.trim());value=""}else value+=c}out.push(value.trim());return out}
function readStructured(text,ext){try{
 if(ext==="csv"){const rows=String(text).split(/\r?\n/).filter(x=>x.trim());if(rows.length<2)return {};if(rows.length>2)throw Error("This CSV contains multiple rows. To avoid importing the wrong amount, use transaction import or upload one bill at a time.");const keys=csvSplit(rows[0]).map(x=>x.toLowerCase().replace(/[^a-z0-9]+/g,""));const vals=csvSplit(rows[1]);const obj={};keys.forEach((k,i)=>obj[k]=vals[i]||"");const pick=(...names)=>{for(const n of names){const v=obj[n.replace(/[^a-z0-9]+/gi,"").toLowerCase()];if(v)return v}return ""};return {merchant:pick("merchant","payee","vendor","description","name","particulars"),date:pick("date","transaction date","invoice date"),amount:pick("amount","total","grand total","net amount","value"),tax:pick("tax","gst","tax amount"),ref:pick("invoice number","invoice no","reference","ref"),payment:pick("payment method","payment","mode"),notes:pick("items","notes","narration","description")}}
 if(ext==="json"){let root=JSON.parse(text);if(Array.isArray(root)&&root.length>1)throw Error("This JSON contains multiple records. Use transaction import or upload one bill at a time.");let row=Array.isArray(root)?root[0]:root;if(row&&Array.isArray(row.transactions)){if(row.transactions.length>1)throw Error("This JSON contains multiple transactions. Use transaction import instead of bill scanning.");row=row.transactions[0];}if(!row||typeof row!=="object")return {};const obj={};Object.keys(row).forEach(k=>obj[k.toLowerCase().replace(/[^a-z0-9]+/g,"")]=row[k]);const pick=(...names)=>{for(const n of names){const v=obj[n.replace(/[^a-z0-9]+/gi,"").toLowerCase()];if(v!==undefined&&v!==null&&v!=="")return String(v)}return ""};return {merchant:pick("merchant","payee","vendor","description","name"),date:pick("date","transaction date","invoice date"),amount:pick("amount","total","grand total","net amount","value"),tax:pick("tax","gst","tax amount"),ref:pick("invoice number","invoice no","reference","ref"),payment:pick("payment method","payment","mode"),notes:pick("items","notes","narration")}}
}catch(e){throw Error("Could not parse the structured file: "+e.message)}return {}}
function selectRelevantPages(raw){
 const pages=raw.split(/(?=--- Page \d+ ---)/i);
 if(pages.length<=1)return raw;
 const ranked=pages.map((value,index)=>{const s=value.toLowerCase();let score=0;
  ["grand total","net payable","amount payable","total amount","invoice","receipt","bill no","gstin","date","paid amount","payment method"].forEach(k=>{if(s.includes(k))score+=3});
  if(/[₹]|\binr\b|\brs\.?\s/i.test(s))score+=2;
  return {value,index,score};
 }).sort((a,b)=>b.score-a.score||a.index-b.index).slice(0,8).sort((a,b)=>a.index-b.index);
 return ranked.map(p=>p.value).join("\n");
}
function parseText(text,name,ext){
 const structured=readStructured(text,ext),raw=selectRelevantPages(String(text||""));
 const lines=raw.replace(/\u00a0/g," ").split(/\r?\n/).map(x=>x.replace(/\s+/g," ").trim()).filter(Boolean);
 if(!lines.length)throw Error("No readable receipt text found. Try a clearer, well-lit photo with the full receipt visible.");
 const all=lines.join("\n"),lower=all.toLowerCase();
 const parseAmount=value=>{
  let x=String(value||"").replace(/[₹\s]/g,"").replace(/^(?:rs\.?|inr)/i,"").replace(/[^0-9,.\-+]/g,"");
  if(!x)return "";
  x=x.replace(/^[+]/,"");
  const comma=x.lastIndexOf(","),dot=x.lastIndexOf(".");
  if(comma>=0&&dot>=0){
   const decimalAt=Math.max(comma,dot),digits=x.length-decimalAt-1;
   if(digits===1||digits===2){const whole=x.slice(0,decimalAt).replace(/[,.]/g,""),fraction=x.slice(decimalAt+1);x=whole+"."+fraction;}
   else x=x.replace(/[,.]/g,"");
  }else if(comma>=0||dot>=0){
   const at=Math.max(comma,dot),digits=x.length-at-1,sep=x[at];
   if(digits===3)x=x.replace(/[,.]/g,"");
   else if(digits===1||digits===2)x=x.slice(0,at).replace(/[,.]/g,"")+"."+x.slice(at+1);
   else x=x.replace(/[,.]/g,"");
  }
  const n=Number(x);return Number.isFinite(n)&&n>0?String(n):"";
 };
 const amountMatches=value=>[...String(value||"").matchAll(/(?:₹|rs\.?\s*|inr\s*)?([+]?\d[\d,.]*\d|[+]?\d)/ig)].map(m=>parseAmount(m[1])).filter(Boolean);
 const dt=value=>{
  const x=String(value||"");let m;
  if((m=x.match(/\b(\d{1,2})-(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)-(\d{2})\b/i))){const months=["jan","feb","mar","apr","may","jun","jul","aug","sep","oct","nov","dec"];return "20"+m[3]+"-"+String(months.indexOf(m[2].slice(0,3).toLowerCase())+1).padStart(2,"0")+"-"+String(m[1]).padStart(2,"0");}
  if((m=x.match(/\b(20\d{2})[-/.](\d{1,2})[-/.](\d{1,2})\b/)))return m[1]+"-"+String(m[2]).padStart(2,"0")+"-"+String(m[3]).padStart(2,"0");
  if((m=x.match(/\b(\d{1,2})[-/.](\d{1,2})[-/.](20\d{2})\b/)))return m[3]+"-"+String(m[2]).padStart(2,"0")+"-"+String(m[1]).padStart(2,"0");
  if((m=x.match(/\b(\d{1,2})[-\s](Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*[,]?[-\s]+(20\d{2})\b/i))){const months=["jan","feb","mar","apr","may","jun","jul","aug","sep","oct","nov","dec"];return (m[3].length===2?"20"+m[3]:m[3])+"-"+String(months.indexOf(m[2].slice(0,3).toLowerCase())+1).padStart(2,"0")+"-"+String(m[1]).padStart(2,"0");}
  if((m=x.match(/\b(\d{1,2})\s+(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*[,]?\s+(20\d{2})\b/i))){const months=["jan","feb","mar","apr","may","jun","jul","aug","sep","oct","nov","dec"];return (m[3].length===2?"20"+m[3]:m[3])+"-"+String(months.indexOf(m[2].slice(0,3).toLowerCase())+1).padStart(2,"0")+"-"+String(m[1]).padStart(2,"0");}
  return "";
 };
 const confidence={merchant:"low",date:"low",amount:"low",payment:"low",category:"low"};
 let payment=String(structured.payment||"").trim();
 if(payment)confidence.payment="high";
 if(!payment&&/\b(?:visa|mastercard|rupay)\s+credit\b|\bcard\s*type\s*[:\-]?\s*credit\b|\bcredit\s+card\b/i.test(all)){payment="Credit Card";confidence.payment="high";}
 else if(!payment&&/\b(?:visa|mastercard|rupay)\s+debit\b|\bcard\s*type\s*[:\-]?\s*debit\b|\bdebit\s+card\b/i.test(all)){payment="Debit Card";confidence.payment="high";}
 else if(!payment&&/\bcheque\b|\bcheck\s+payment\b/i.test(all)){payment="Cheque";confidence.payment="high";}
 else if(!payment&&/\bwallet\b|amazon\s*pay\s*balance|paytm\s*wallet|phonepe\s*wallet/i.test(all)){payment="Wallet";confidence.payment="high";}
 else if(!payment&&/\bupi\b/i.test(all)){payment="UPI";confidence.payment="high";}
 else if(!payment&&/paytm|phonepe|google\s*pay|gpay|bhim/i.test(all)){payment="UPI";confidence.payment="medium";}
 else if(!payment&&/\bcash\s+(?:payment|received|paid)\b|\bpaid\s+in\s+cash\b/i.test(all)){payment="Cash";confidence.payment="medium";}
 else if(!payment&&/\bNEFT\b|\bRTGS\b|\bIMPS\b|\bbank\s+transfer\b|\baccount\s+transfer\b|\bnet\s*banking\b/i.test(all)){payment="Bank Transfer";confidence.payment="high";}
 let date=dt(structured.date);
 if(date)confidence.date="high";
 if(!date){
  const preferred=lines.filter(x=>/(payment\s*date|paid\s*(?:at|on)|invoice\s*date|booking\s*date|transaction\s*date|date\s*time|txn\s*date)/i.test(x)&&!/(due|expiry|valid\s*till|service\s*date)/i.test(x));
  for(const line of preferred){date=dt(line);if(date){confidence.date="high";break;}}
 }
 if(!date){
  for(const line of lines){if(/darshan date|service date|next service|due date|delivery date|valid till|expiry|date of birth/i.test(line))continue;date=dt(line);if(date){confidence.date="medium";break;}}
 }
 let amount=parseAmount(structured.amount);
 if(amount)confidence.amount="high";
 if(!amount){
  const labels=[/\bgrand\s+total\b/i,/\bnet\s+payable\b/i,/\bamount\s+payable\b/i,/\btotal\s+payable\b/i,/\binvoice\s+amount\b/i,/\btotal\s+invoice\s+(?:value|amount)\b/i,/\bamount\s+received\b/i,/\bamount\s+credited\b/i,/\bsalary\s+(?:received|credited)\b/i,/\bcredited\s+amount\b/i,/\bpaid\s+amount\b/i,/\btotal\s+paid\b/i,/\binvoice\s+value\b/i,/\btotal\s+amount\b/i,/\bamount\b/i,/\btotal\b/i];
  for(const label of labels){
   const idx=lines.findIndex(line=>label.test(line)&&!/(taxable amount|total tax|total discount|total labour|total parts|total persons|amount in words|amount saved|balance amount|previous balance)/i.test(line));
   if(idx<0)continue;
   let found=amountMatches(lines[idx]);
   if(!found.length){for(let step=1;step<=2&&!found.length;step++){const next=lines[idx+step]||"";if(/^\s*(?:₹|rs\.?|inr)?\s*[+\-]?\d[\d,.]*\s*$/i.test(next))found=amountMatches(next);}}
   if(found.length){amount=found[found.length-1];confidence.amount="high";break;}
  }
 }
 if(!amount){
  const currencyLines=lines.filter(line=>/(₹|rs\.?\s|inr\s)/i.test(line)&&!/(gstin|phone|mobile|invoice\s*(?:no|number)|taxable|discount|hsn|sac|account|card\s*no)/i.test(line));
  const candidates=currencyLines.flatMap(amountMatches);
  if(candidates.length===1){amount=candidates[0];confidence.amount="medium";}
 }
 if(!amount){
  const smsAmountPatterns=[
   /\b(?:debited|credited|paid|spent|received|transferred)\b[^\n]{0,45}?(?:INR|Rs\.?|₹)\s*([0-9][0-9,.]*)/i,
   /(?:INR|Rs\.?|₹)\s*([0-9][0-9,.]*)[^\n]{0,35}\b(?:debited|credited|paid|spent|received|transferred)\b/i,
   /\b(?:amount|amt)\s*[:\-]?\s*(?:INR|Rs\.?|₹)?\s*([0-9][0-9,.]*)/i
  ];
  for(const pattern of smsAmountPatterns){const match=all.match(pattern);if(match){amount=parseAmount(match[1]);if(amount){confidence.amount="medium";break;}}}
 }
 if(!amount){
  const positives=lines.flatMap(line=>[...line.matchAll(/(?:^|\s)\+\s*([0-9][0-9,.]*)/g)].map(m=>parseAmount(m[1]))).filter(Boolean);
  if(positives.length===1){amount=positives[0];confidence.amount="medium";}
 }
 let merchant=String(structured.merchant||"").trim();
 let cardReference="";
 // ICICI savings-account UPI debit SMS: capture only the debit, credited party, date and UPI reference.
 const iciciUpiSms=all.match(/\\bICICI\\s+Bank\\s+Acct\\s+XX(\\d{2,4})\\s+debited\\s+for\\s+Rs\\.?\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)\\s+on\\s+(\\d{1,2}-[A-Za-z]{3}-\\d{2,4})\\s*;\\s*(.+?)\\s+credited\\.\\s*UPI\\s*:\\s*(\\d{6,})/i);
 if(iciciUpiSms){
  amount=parseAmount(iciciUpiSms[2]);if(amount)confidence.amount="high";
  date=dt(iciciUpiSms[3]);if(date)confidence.date="high";
  merchant=iciciUpiSms[4].trim().replace(/[.,;]+$/,"");if(merchant)confidence.merchant="high";
  cardReference="ICICI Bank account ending "+iciciUpiSms[1]+" · UPI ref "+iciciUpiSms[5];
  payment="UPI";confidence.payment="high";
 }
 // Bill reminders are not completed transactions: do not mistake the due date for a payment date.
 const actBillSms=all.match(/\\bYour\\s+bill\\s+for\\s+([A-Z]{3}-\\d{2})\\s+on\\s+A\\/C\\s+(\\d{4,})\\s+is\\s+INR\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)\\.\\s*Due\\s+date\\s*:\\s*(\\d{1,2}-[A-Za-z]{3}-\\d{2,4})/i);
 if(actBillSms){
  amount=parseAmount(actBillSms[3]);if(amount)confidence.amount="high";
  date="";confidence.date="low";
  merchant="ACT Fibernet";confidence.merchant="high";
  payment="";confidence.payment="low";
  cardReference="Bill due "+actBillSms[4]+" · Account ending "+actBillSms[2].slice(-4);
 }
 // Prioritise the card purchase amount; ignore the separate available-limit amount and security footer.
 const iciciCardSms=all.match(/\bINR\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)\s+spent\s+using\s+ICICI\s+Bank\s+Card\s+XX([0-9]{4})\s+on\s+(\d{1,2}-[A-Za-z]{3}-\d{2,4})\s+on\s+(.+?)(?=\.\s*(?:Avl\s*Limit|Available\s*Limit)\b|$)/i);
 if(iciciCardSms){
  amount=parseAmount(iciciCardSms[1]);if(amount)confidence.amount="high";
  date=dt(iciciCardSms[3]);if(date)confidence.date="high";
  merchant=iciciCardSms[4].trim().replace(/[.,;]+$/,"");if(merchant)confidence.merchant="high";
  cardReference="ICICI Bank Card ending "+iciciCardSms[2];
  payment="Credit Card";confidence.payment="high";
 }
 if(!merchant&&/\b(?:debited|credited|paid|spent|received|transferred)\b/i.test(all)){
  const smsPayee=all.match(/\b(?:at|to)\s+(?!your\s+account\b|the\s+account\b|account\b)([A-Z][A-Z0-9 &.'_-]{2,70}?)(?=\s+(?:on|via|using|from|for|ref|rrn|upi|txn|transaction|a\/c|account)\b|[.,;]|$)/i);
  const smsSender=all.match(/\bfrom\s+(?!a\/?c\b|account\b)([A-Z][A-Z0-9 &.'_-]{2,70}?)(?=\s+(?:on|via|using|ref|rrn|upi|txn|transaction|a\/c|account)\b|[.,;]|$)/i);
  const match=smsPayee||smsSender;
  if(match){merchant=match[1].trim();confidence.merchant="medium";}
 }

 if(merchant)confidence.merchant="high";
 const paidLine=lines.find(line=>/\bpaid\s+at\b/i.test(line));
 if(!merchant&&paidLine){merchant=paidLine.replace(/^.*?\bpaid\s+at\b\s*/i,"").replace(/\s+\b(?:from|using|via)\b.*$/i,"").trim();if(merchant)confidence.merchant="high";}
 if(!merchant){
  const payeeLine=lines.find(line=>/^\s*(?:paid\s+to|sent\s+to|transferred\s+to|merchant|payee|vendor|billed\s+by|sold\s+by)\s*[:\-]?/i.test(line));
  if(payeeLine){merchant=payeeLine.replace(/^\s*(?:paid\s+to|sent\s+to|transferred\s+to|merchant|payee|vendor|billed\s+by|sold\s+by)\s*[:\-]?\s*/i,"").replace(/\s+\b(?:from|using|via|upi\s*id|transaction\s*id)\b.*$/i,"").trim();if(merchant)confidence.merchant="high";}
 }
 if(!merchant){
  const supplierIndex=lines.findIndex(line=>/supplier details|seller details|merchant details/i.test(line));
  if(supplierIndex>=0){
   const area=lines.slice(supplierIndex,supplierIndex+8);
   const legal=area.find(line=>/legal name\s*:/i.test(line));
   if(legal)merchant=(legal.match(/legal name\s*:\s*(.+?)(?:\s+legal name\s*:|$)/i)||[])[1]||"";
   if(!merchant){const dealer=area.find(line=>/dealer name\s*:/i.test(line));if(dealer)merchant=(dealer.match(/dealer name\s*:\s*(.+?)(?:\s+name\s*:|$)/i)||[])[1]||"";}
   if(merchant)confidence.merchant="high";
  }
 }
 if(!merchant&&/\b(?:salary\s+credited|salary\s+received|payroll\s+credited)\b/i.test(all)){
  const sender=lines.find(line=>/^\s*from\s+.{3,}/i.test(line));
  if(sender){merchant=sender.replace(/^\s*from\s+/i,"").trim();confidence.merchant="medium";}
 }
 if(!merchant){
  const candidate=lines.slice(0,12).find(line=>line.length>3&&line.length<100&&!/^(scan\s*&\s*pay|paytm|phonepe|google pay|gpay|bhim|tax invoice|invoice|receipt|payment successful|salary credited|salary received|order number|ticket|date|time|document type|customer copy|original copy|paid to|sent to)\b/i.test(line)&&!/(?:\b20\d{2}\b|₹|rs\.?\s|inr\s|gstin|phone|mobile|www\.|@)/i.test(line)&&!/\d{5,}/.test(line));
  if(candidate){merchant=candidate;confidence.merchant="medium";}
 }
 if(!merchant)merchant=String(name||"").replace(/\.[^.]+$/,"").replace(/[_-]+/g," ").trim();
 merchant=merchant.replace(/^(?:legal name|dealer name|merchant|payee|supplier)\s*:\s*/i,"").split(/\s{2,}(?:ship to|name|address)\s*:/i)[0].trim();
 if(/ride automobiles private limited/i.test(merchant))merchant="RIDE AUTOMOBILES PRIVATE LIMITED";
 merchant=merchant.slice(0,90);
 let type="Expense",category="Daily Expenses",subcategory="Other",classified=false;
 const hay=(merchant+" "+all).toLowerCase();
 if(/\b(salary credited|salary payment|payroll credited|salary received)\b/.test(hay)||(/\bsalary\b/.test(hay)&&/\b(credited|received)\b/.test(hay))){type="Income";category="Salary";subcategory="";classified=true;}
 else if(/\b(rent received|rental income credited|rental income received)\b/.test(hay)){type="Income";category="Rental Income";subcategory="";classified=true;}
 else if(/\b(refund received|cashback received|amount refunded|refund processed)\b/.test(hay)){type="Income";category="Other";subcategory="";classified=true;}
 else if(/\b(payment received|credited to your account|credited to account|money received|received from)\b/.test(hay)&&!/\b(payment successful|paid at)\b/.test(hay)){type="Income";category="Other";subcategory="";classified=true;}
 else if(/mobile recharge|dth recharge|data pack/.test(hay)){category="Recharge";subcategory=/dth/.test(hay)?"DTH Recharge":/data pack/.test(hay)?"Data Pack":"Mobile Recharge";classified=true;}
 else if(/electricity bill|power bill/.test(hay)){category="Bill";subcategory="Electricity Bill";classified=true;}\n else if(/act fibernet|broadband|internet bill|internet service/.test(hay)){category="Bill";subcategory="Internet Bill";classified=true;}
 else if(/internet bill|broadband bill/.test(hay)){category="Bill";subcategory="Internet Bill";classified=true;}
 else if(/water bill/.test(hay)){category="Bill";subcategory="Water Bill";classified=true;}
 else if(/gas bill/.test(hay)){category="Bill";subcategory="Gas Bill";classified=true;}
 else if(/insurance premium|insurance bill/.test(hay)){category="Bill";subcategory="Insurance Bill";classified=true;}
 else if(/loan emi|home loan installment|personal loan installment/.test(hay)){category="Loan EMI";subcategory=/home loan/.test(hay)?"Home Loan EMI":/personal loan/.test(hay)?"Personal Loan EMI":/gold loan/.test(hay)?"Gold Loan EMI":"Other Loan EMI";classified=true;}
 else if(/credit card bill payment|credit card payment/.test(hay)){category="Credit Card";subcategory="Credit Card Payment";classified=true;}
 else if(/\bride\s+automobile\b/.test(hay)){subcategory="Vehicle Maintenance";classified=true;}
 else if(/bike\s*(?:servicing|service|repair)|motorcycle\s*(?:servicing|service|repair)|scooter\s*(?:servicing|service|repair)|vehicle\s*(?:servicing|service|repair)|car\s*(?:servicing|service|repair)|service center|service centre|workshop|labour charges|spare parts|two wheeler|two-wheeler|ride automobiles/.test(hay)){subcategory="Vehicle Maintenance";classified=true;}
 else if(/petrol|fuel station|diesel|fuel purchase/.test(hay)){subcategory="Fuel";classified=true;}
 else if(/grocery|supermarket|vegetable|rice|milk|provision|restaurant|cafe|food|swiggy|zomato/.test(hay)){subcategory="Food";classified=true;}
 else if(/pharmacy|medical|hospital|clinic/.test(hay)){subcategory="Medical";classified=true;}
 else if(/temple|darshan|pooja|ticket|hotel|flight|railway|bus booking|travel/.test(hay)){subcategory="Travel";classified=true;}
 else if(/automobile|vehicle|motorcycle|scooter|activa|bike|car/.test(hay)){subcategory="Transportation";classified=true;}
 else if(/electricity|water|internet|utility/.test(hay)){subcategory="Utilities";classified=true;}
 else if(/\brent\b/.test(hay)){subcategory="Rent";classified=true;}
 else if(/insurance/.test(hay)){subcategory="Insurance";classified=true;}
 else if(/shopping|retail|fashion|apparel|store|mart/.test(hay)){subcategory="Shopping";classified=true;}
 if(classified)confidence.category="medium";
 if(type==="Income"&&confidence.category==="medium")confidence.category="high";
 const warnings=[];
 if(confidence.merchant!=="high")warnings.push("merchant");
 if(confidence.date!=="high")warnings.push("date");
 if(confidence.amount!=="high")warnings.push("amount");
 if(confidence.payment!=="high")warnings.push("payment method");
 if(confidence.category!=="high")warnings.push("category");
 return {merchant,date,amount,type,category,subcategory,payment,cardReference,confidence,warnings,reviewNote:actBillSms?("Bill reminder only — due "+actBillSms[4]+". Enter the actual payment date only if this bill has already been paid."):""};
}
function showReview(){$("fuqBillUpload").style.display="none";$("fuqBillReview").style.display="block";const warnings=parsed.warnings||[];$("fuqBillSource").textContent="Source: "+file.name+" · "+(parsed.reviewNote?parsed.reviewNote:(warnings.length?"Please verify: "+warnings.join(", ")+".":"Fields detected; verify before saving."))+" · Nothing is saved automatically.";
$("fuqBillMerchant").value=parsed.merchant||"";$("fuqBillDate").value=parsed.date||"";$("fuqBillAmount").value=parsed.amount||"";$("fuqBillPayment").value=parsed.payment||"";$("fuqBillCard").value=parsed.cardReference||"";$("fuqBillType").value=parsed.type||"Expense";updateCategories(parsed.category,parsed.subcategory);$("fuqBillQueue").textContent=queue.length?queue.length+" more file(s) waiting":"One transaction will be created for this receipt.";checkDuplicate();["fuqBillMerchant","fuqBillDate","fuqBillAmount"].forEach(id=>$(id).oninput=checkDuplicate)}
function getData(){const raw=localStorage.getItem(KEY);if(!raw)throw Error("Fin UniQ data store not found. No transaction was saved.");const d=JSON.parse(raw);if(!d||!Array.isArray(d.transactions))throw Error("Fin UniQ data structure is not recognized. No data changed.");return d}
function matchDuplicate(d,m,date,a){return d.transactions.some(t=>String(t.description||t.name||t.merchant||"").trim().toLowerCase()===m.toLowerCase()&&String(t.date||"").slice(0,10)===date&&Math.abs(Number(t.amount)-a)<.01)}
function checkDuplicate(){try{const d=getData(),m=$("fuqBillMerchant").value.trim(),date=$("fuqBillDate").value,a=Number($("fuqBillAmount").value),dup=matchDuplicate(d,m,date,a);$("fuqBillDuplicate").textContent=dup?"Possible duplicate: same merchant, date and amount. Confirm carefully.":"Review all values. Nothing is saved until you confirm.";$("fuqBillDuplicate").classList.toggle("warn",dup)}catch(e){$("fuqBillDuplicate").textContent=e.message;$("fuqBillDuplicate").classList.add("warn")}}
function saveCurrent(){const merchant=$("fuqBillMerchant").value.trim(),date=$("fuqBillDate").value,amount=Number($("fuqBillAmount").value),paymentMethod=$("fuqBillPayment").value,type=$("fuqBillType").value,category=$("fuqBillCategory").value,subcategory=$("fuqBillSubcategory").value;
if(!merchant||!date||!Number.isFinite(amount)||amount<=0){alert("Enter a transaction name, valid date and final amount.");return;}
const allowed=type==="Income"?incomeCats:expenseCats;if(!allowed.includes(category)){alert("Select a valid transaction category.");return;}
if(category==="Daily Expenses"&&!subcategory){alert("Select a subcategory.");return;}
try{const d=getData(),dup=matchDuplicate(d,merchant,date,amount);if(dup&&!confirm("A similar transaction already exists. Add another anyway?"))return;
const cardReference=$("fuqBillCard").value.trim();const record={id:"bill-"+Date.now()+"-"+Math.random().toString(36).slice(2,7),date,name:merchant,amount,type,category,transactionCategory:category,transactionSubcategory:subcategory||"",paymentMethod:paymentMethod||"",...(cardReference?{paymentReference:cardReference}:{}),source:"bill_scanner",createdAt:new Date().toISOString()};
if(type==="Expense"&&category==="Daily Expenses"){record.category=subcategory||"Other";record.transactionRole="daily_expense";}
d.transactions.push(record);localStorage.setItem(KEY,JSON.stringify(d));savedCount++;$("fuqBillProgress").textContent="Saved "+merchant+" · ₹"+amount.toLocaleString("en-IN",{minimumFractionDigits:2,maximumFractionDigits:2})+" to Transactions.";parsed=null;file=null;processNext();
}catch(e){alert(e.message||"Could not save transaction.");}}
$("fuqBillSave").onclick=saveCurrent;
window.FinUniQBillScanner={install:function(){},onNativeText};
})();