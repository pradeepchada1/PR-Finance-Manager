(function(){
"use strict";
if(window.__finUniQBillScannerLoaded)return;
window.__finUniQBillScannerLoaded=true;
const KEY="pr_finance_data_v3";
const expenseCats=["Recharge","Bill","Credit Card","Loan EMI","Daily Expenses"];
const incomeCats=["Salary","Business Income","Rental Income","Pension","Other"];
const investmentCats=["Mutual Funds","Stocks","ETFs","Fixed Deposits (FD)","Recurring Deposits (RD)","PPF / EPF / VPF","NPS","Gold","Bonds & Debentures","Real Estate","Other"];
const subcats={"Recharge":["Mobile Recharge","DTH Recharge","Data Pack"],"Bill":["Electricity Bill","Internet Bill","Water Bill","Gas Bill","Insurance Bill","Other Bill"],"Credit Card":["Credit Card Payment","Credit Card Purchase","Credit Card Refund"],"Loan EMI":["Home Loan EMI","Personal Loan EMI","Gold Loan EMI","Other Loan EMI"],"Daily Expenses":["Household","Food","Fuel","Transportation","Utilities","Rent","Insurance","Medical","Shopping","Education","Travel","Entertainment","Personal Care","Other"]};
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
<div class="status">Images use on-device OCR. PDFs: first 8 pages. CSV, TXT, JSON, XML, OFX and QIF are read locally. Excel workbooks must be exported as CSV first.</div><div class="status" id="fuqBillProgress">No file selected.</div></div>
<div id="fuqBillReview" style="display:none"><div class="status" id="fuqBillSource"></div><div class="grid">
<div><label>Merchant / Payee</label><input id="fuqBillMerchant"></div><div><label>Bill date</label><input id="fuqBillDate" type="date"></div>
<div><label>Total amount (₹)</label><input id="fuqBillAmount" type="number" min="0" step=".01"></div><div><label>Type</label><select id="fuqBillType"><option>Expense</option><option>Income</option><option>Investment</option></select></div>
<div><label>Category</label><select id="fuqBillCategory"></select></div><div><label>Subcategory</label><select id="fuqBillSubcategory"></select></div><div><label>Payment method</label><select id="fuqBillPayment"><option>Unknown</option><option>UPI</option><option>Cash</option><option>Debit Card</option><option>Credit Card</option><option>Bank Transfer</option><option>Wallet</option></select></div>
<div><label>Tax / GST (₹)</label><input id="fuqBillTax" type="number" min="0" step=".01"></div><div><label>Invoice / reference</label><input id="fuqBillRef"></div>
<div class="wide"><label>Items / notes</label><textarea id="fuqBillNotes"></textarea></div></div>
<div class="status" id="fuqBillDuplicate">Review all values. Nothing is saved until you confirm.</div>
<div class="actions"><button class="action alt" id="fuqBillBack">Back</button><button class="action" id="fuqBillSave">Confirm & add</button></div><p id="fuqBillQueue"></p></div></div>`;
document.body.appendChild(overlay);
const fab=document.createElement("button");fab.id="fuqBillFab";fab.textContent="▧  Scan a bill";document.body.appendChild(fab);
function updateCategories(selected,subselected){const type=$("fuqBillType").value;const list=type==="Income"?incomeCats:type==="Investment"?investmentCats:expenseCats;$("fuqBillCategory").innerHTML=list.map(c=>'<option>'+c+'</option>').join("");if(selected&&list.includes(selected))$("fuqBillCategory").value=selected;updateSubcategories(subselected)}
function updateSubcategories(selected){const cat=$("fuqBillCategory").value;const list=subcats[cat]||[];$("fuqBillSubcategory").innerHTML=list.length?list.map(c=>'<option>'+c+'</option>').join(""):'<option value="">Not applicable</option>';if(selected&&list.includes(selected))$("fuqBillSubcategory").value=selected}
$("fuqBillType").onchange=()=>updateCategories();$("fuqBillCategory").onchange=()=>updateSubcategories();
function open(){overlay.classList.add("open");document.body.style.overflow="hidden";$("fuqBillProgress").textContent="Select one or more files."}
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
if(file.type.startsWith("image/"))text=await ocr(file,false);else if(ext==="pdf"||file.type==="application/pdf")text=await ocr(file,true);else if(["csv","txt","json","xml","ofx","qif"].includes(ext)||file.type.startsWith("text/")||file.type==="application/json")text=await file.text();else throw Error("Unsupported format. Export Excel as CSV and try again.");
parsed=parseText(text,file.name,ext);showReview()}catch(e){$("fuqBillProgress").textContent=file.name+": "+(e.message||"Could not read file");$("fuqBillProgress").classList.add("warn");file=null}}
function onNativeText(id,text,error){const p=pending[id];if(!p)return;delete pending[id];error?p.reject(Error(error)):p.resolve(text||"")}
function csvSplit(line){const out=[];let value="",quoted=false;for(let i=0;i<line.length;i++){const c=line[i];if(c==='"'){if(quoted&&line[i+1]==='"'){value+='"';i++}else quoted=!quoted}else if(c===","&&!quoted){out.push(value.trim());value=""}else value+=c}out.push(value.trim());return out}
function readStructured(text,ext){try{
 if(ext==="csv"){const rows=String(text).split(/\r?\n/).filter(x=>x.trim());if(rows.length<2)return {};const keys=csvSplit(rows[0]).map(x=>x.toLowerCase().replace(/[^a-z0-9]+/g,""));const vals=csvSplit(rows[1]);const obj={};keys.forEach((k,i)=>obj[k]=vals[i]||"");const pick=(...names)=>{for(const n of names){const v=obj[n.replace(/[^a-z0-9]+/gi,"").toLowerCase()];if(v)return v}return ""};return {merchant:pick("merchant","payee","vendor","description","name","particulars"),date:pick("date","transaction date","invoice date"),amount:pick("amount","total","grand total","net amount","value"),tax:pick("tax","gst","tax amount"),ref:pick("invoice number","invoice no","reference","ref"),payment:pick("payment method","payment","mode"),notes:pick("items","notes","narration","description")}}
 if(ext==="json"){let root=JSON.parse(text);let row=Array.isArray(root)?root[0]:root;if(row&&Array.isArray(row.transactions))row=row.transactions[0];if(!row||typeof row!=="object")return {};const obj={};Object.keys(row).forEach(k=>obj[k.toLowerCase().replace(/[^a-z0-9]+/g,"")]=row[k]);const pick=(...names)=>{for(const n of names){const v=obj[n.replace(/[^a-z0-9]+/gi,"").toLowerCase()];if(v!==undefined&&v!==null&&v!=="")return String(v)}return ""};return {merchant:pick("merchant","payee","vendor","description","name"),date:pick("date","transaction date","invoice date"),amount:pick("amount","total","grand total","net amount","value"),tax:pick("tax","gst","tax amount"),ref:pick("invoice number","invoice no","reference","ref"),payment:pick("payment method","payment","mode"),notes:pick("items","notes","narration")}}
}catch(e){throw Error("Could not parse the structured file: "+e.message)}return {}}
function parseText(text,name,ext){const structured=readStructured(text,ext);const lines=String(text||"").split(/\r?\n/).map(s=>s.trim()).filter(Boolean);if(!lines.length)throw Error("No readable text found. Try a clearer scan or enter details manually.");
let merchant=structured.merchant||lines.find(s=>s.length>2&&!/(invoice|receipt|tax|gstin|bill no|date|time|cashier|customer|phone|thank you)/i.test(s))||name.replace(/\.[^.]+$/,""),date=structured.date||"",amount=structured.amount||"",tax=structured.tax||"",ref=structured.ref||"",payment=structured.payment||"Unknown";
const dm=String(text).match(/\b(20\d{2})[-/.](\d{1,2})[-/.](\d{1,2})\b|\b(\d{1,2})[-/.](\d{1,2})[-/.](20\d{2})\b/);
if(!date&&dm)date=dm[1]?dm[1]+"-"+String(dm[2]).padStart(2,"0")+"-"+String(dm[3]).padStart(2,"0"):dm[6]+"-"+String(dm[5]).padStart(2,"0")+"-"+String(dm[4]).padStart(2,"0");
const money=/\b(?:₹|rs\.?\s*|inr\s*)?([0-9][0-9,]*(?:\.\d{1,2})?)\b/i,total=lines.find(s=>/(grand total|net payable|amount payable|total amount|total due|total)/i.test(s));
if(!amount&&total){const m=total.match(money);if(m)amount=m[1].replace(/,/g,"")}const tl=lines.find(s=>/(gst|cgst|sgst|tax amount)/i.test(s));if(!tax&&tl){const m=tl.match(money);if(m)tax=m[1].replace(/,/g,"")}
const rl=lines.find(s=>/(invoice|bill no|receipt no|reference)/i.test(s));if(!ref&&rl)ref=rl.slice(0,100);
if(/upi|gpay|google pay|phonepe|paytm/i.test(text))payment="UPI";else if(/cash/i.test(text))payment="Cash";else if(/credit card/i.test(text))payment="Credit Card";else if(/debit card/i.test(text))payment="Debit Card";
let category="Daily Expenses",subcategory="Other",hay=(merchant+" "+text).toLowerCase();
if(/petrol|fuel|diesel/.test(hay))subcategory="Fuel";
else if(/grocery|supermarket|vegetable|rice|milk|provision|restaurant|cafe|food|swiggy|zomato/.test(hay))subcategory="Food";
else if(/electricity|water bill|internet|mobile recharge/.test(hay))subcategory="Utilities";
else if(/pharmacy|medical|hospital|clinic/.test(hay))subcategory="Medical";
else if(/uber|ola|railway|flight|travel/.test(hay))subcategory="Travel";
else if(/rent/.test(hay))subcategory="Rent";
else if(/insurance/.test(hay))subcategory="Insurance";
return {merchant,date,amount:String(amount).replace(/[^0-9.]/g,""),tax:String(tax).replace(/[^0-9.]/g,""),ref,payment,category,subcategory,notes:structured.notes||lines.slice(0,45).join("\n")}}
function showReview(){$("fuqBillUpload").style.display="none";$("fuqBillReview").style.display="block";$("fuqBillSource").textContent="Source: "+file.name+" · local extraction · verify all values";
$("fuqBillMerchant").value=parsed.merchant;$("fuqBillDate").value=parsed.date;$("fuqBillAmount").value=parsed.amount;$("fuqBillTax").value=parsed.tax;$("fuqBillRef").value=parsed.ref;$("fuqBillNotes").value=parsed.notes;$("fuqBillPayment").value=parsed.payment;$("fuqBillType").value="Expense";updateCategories(parsed.category,parsed.subcategory);$("fuqBillQueue").textContent=queue.length?queue.length+" more file(s) waiting":"Last file in selection";checkDuplicate();["fuqBillMerchant","fuqBillDate","fuqBillAmount"].forEach(id=>$(id).oninput=checkDuplicate)}
function getData(){const raw=localStorage.getItem(KEY);if(!raw)throw Error("Fin UniQ data store not found. No transaction was saved.");const d=JSON.parse(raw);if(!d||!Array.isArray(d.transactions))throw Error("Fin UniQ data structure is not recognized. No data changed.");return d}
function matchDuplicate(d,m,date,a){return d.transactions.some(t=>String(t.description||t.name||t.merchant||"").trim().toLowerCase()===m.toLowerCase()&&String(t.date||"").slice(0,10)===date&&Math.abs(Number(t.amount)-a)<.01)}
function checkDuplicate(){try{const d=getData(),m=$("fuqBillMerchant").value.trim(),date=$("fuqBillDate").value,a=Number($("fuqBillAmount").value),dup=matchDuplicate(d,m,date,a);$("fuqBillDuplicate").textContent=dup?"Possible duplicate: same merchant, date and amount. Confirm carefully.":"Review all values. Nothing is saved until you confirm.";$("fuqBillDuplicate").classList.toggle("warn",dup)}catch(e){$("fuqBillDuplicate").textContent=e.message;$("fuqBillDuplicate").classList.add("warn")}}
function saveCurrent(){const merchant=$("fuqBillMerchant").value.trim(),date=$("fuqBillDate").value,amount=Number($("fuqBillAmount").value);if(!merchant||!date||!Number.isFinite(amount)||amount<=0){alert("Enter a merchant, valid date and amount.");return}
try{const d=getData(),dup=matchDuplicate(d,merchant,date,amount);if(dup&&!confirm("A similar transaction exists. Add another anyway?"))return;
const tax=Number($("fuqBillTax").value)||0,ref=$("fuqBillRef").value.trim(),notes=$("fuqBillNotes").value.trim();
d.transactions.push({id:"bill-"+Date.now()+"-"+Math.random().toString(36).slice(2,7),date,name:merchant,description:merchant,merchant,amount,type:$("fuqBillType").value,category:$("fuqBillCategory").value,subcategory:$("fuqBillSubcategory").value,transactionCategory:$("fuqBillCategory").value,transactionSubcategory:$("fuqBillSubcategory").value,paymentMethod:$("fuqBillPayment").value,notes:[notes,tax?"GST/tax: ₹"+tax:"",ref?"Invoice: "+ref:"","Imported from bill: "+(file?file.name:"")].filter(Boolean).join("\n"),source:"bill_scanner",taxAmount:tax,invoiceNumber:ref,createdAt:new Date().toISOString()});
localStorage.setItem(KEY,JSON.stringify(d));savedCount++;$("fuqBillProgress").textContent="Saved "+merchant+" · ₹"+amount.toLocaleString("en-IN")+" to Transactions.";parsed=null;file=null;processNext()}catch(e){alert(e.message||"Could not save transaction.")}}
$("fuqBillSave").onclick=saveCurrent;
window.FinUniQBillScanner={install:function(){},onNativeText};
})();