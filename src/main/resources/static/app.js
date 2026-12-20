const el = id => document.getElementById(id);
let models = [], mode = 'model', busy = false;
const descriptions = {
  Interbank: 'اگر بانک انتقال را انجام دهد و پاسخ انتقال و استعلام‌ها به دست ما نرسد، آیا سیستم ممکن است شکست ثبت کند؟',
  Reversal: 'دو نود هم‌زمان نتیجهٔ یک برگشت را پیگیری می‌کنند. فرض می‌کنیم هر تلاش تازه به واریز منجر شود. آیا امکان دو بار واریز وجود دارد؟',
  Idempotency: 'دو نود یک دستور مشتری را دریافت می‌کنند. آیا هر دو می‌توانند درخواست انتقال را به بانک بفرستند؟'
};
const labels = {
  PASS:'در محدودهٔ مدل نقضی پیدا نشد', VIOLATION:'نقض قاعده پیدا شد',
  INCONCLUSIVE:'نتیجه هنوز مشخص نیست', CONSISTENT:'رویدادها با قواعد سازگارند'
};
const rules = {
  NoFalseFailure:'بانک موفق شده، اما سیستم شکست ثبت کرده است.',
  AtMostOneCredit:'برای یک برگشت دو بار واریز شده است.',
  AtMostOneRetry:'تعداد تلاش‌های مجدد بیشتر از یک است.',
  AtMostOneSend:'برای یک دستور مشتری دو درخواست ارسال شده است.',
  INQUIRY_LIMIT_EXCEEDED:'تعداد استعلام‌های این تلاش از سقف ورودی بیشتر است.',
  UNCONFIRMED_FAILURE:'پیش از ثبت شکست، تأیید رد از طرف بانک وجود ندارد.',
  UNCONFIRMED_SUCCESS:'پیش از ثبت موفقیت، تأیید موفقیت بانک وجود ندارد.',
  DUPLICATE_SEND:'یک تلاش بیش از یک بار ارسال شده است.',
  ORIGINAL_RESENT:'برای همان دستور انتقال، تلاش دیگری ارسال شده است.',
  RETRY_WITHOUT_CONFIRMED_FAILURE:'برگشت پیش از تأیید و ثبت شکست قبلی تکرار شده است.',
  RETRY_LIMIT_EXCEEDED:'تعداد تلاش‌های مجدد برگشت از یک بیشتر شده است.',
  MISSING_SEND:'در دادهٔ ورودی برای این تلاش ارسال اولیه وجود ندارد.',
  CONFLICTING_BANK_RESULTS:'نتایج قطعی بانک با هم سازگار نیستند.',
  MULTIPLE_BANK_SUCCESSES:'بانک برای چند تلاش موفقیت اعلام کرده است.',
  BANK_RECORD_MISMATCH:'نتیجهٔ ثبت‌شده با پاسخ بانک سازگار نیست.',
  STALE_ATTEMPT_WRITE:'پس از شروع تلاش تازه، برای تلاش قبلی نتیجه ثبت شده است.',
  TERMINAL_OVERWRITE:'وضعیت نهایی تغییر کرده است.'
};
function display(title, text, tone='') {
  el('status').className=tone;
  el('status').textContent=title;
  el('summary').textContent=text;
  el('steps').replaceChildren();
  el('details').hidden=true;
}
function change(next) {
  mode=next;
  for (const name of ['model','event']) {
    el(name+'Panel').hidden=mode!==name;
    el(name+'Tab').classList.toggle('active',mode===name);
  }
  const scenario=models.find(s=>s.id===el('model').value);
  if(scenario) {
    el('about').textContent=descriptions[scenario.model];
    el('rules').textContent=scenario.invariants.join(' · ');
  }
  el('run').disabled=busy || (mode==='model' && !scenario);
  display('آمادهٔ بررسی','نتیجه و مراحل نقض احتمالی اینجا نمایش داده می‌شود.');
}
function addStep(title, text) {
  const box=document.createElement('article');
  const label=document.createElement('span'), body=document.createElement('code');
  label.textContent=title; body.textContent=text;
  box.append(label,body); el('steps').append(box);
}
async function run(){
  if (busy) return;
  busy=true;
  const inputs=['run','modelTab','eventTab','model','events'];
  inputs.forEach(id=>el(id).disabled=true);
  display('در حال بررسی…','');
  try {
    let path, options={method:'POST'};
    if(mode==='model') path='/api/v1/models/'+encodeURIComponent(el('model').value)+'/check';
    else {
      path='/api/v1/traces/check';
      options.body=el('events').value;
      JSON.parse(options.body);
      options.headers={'Content-Type':'application/json'};
    }
    const response=await fetch(path,options);
    const report=await response.json();
    if(!response.ok) throw new Error(report.detail || 'HTTP '+response.status);
    const hint=report.distinctStates ?
      report.distinctStates.toLocaleString('fa-IR')+' حالت متمایز بررسی شد. '+(rules[report.violated]||'') :
      (report.verdict==='INCONCLUSIVE'?'نتیجهٔ قطعی ثبت نشده است.':'بررسی بر اساس ترتیب رویدادهای ورودی انجام شد.');
    display(labels[report.verdict],hint,report.verdict==='VIOLATION'?'bad':report.verdict==='INCONCLUSIVE'?'':'good');
    report.trace?.forEach((s,i)=>addStep('گام '+(i+1)+' · '+s.action,
      Object.entries(s.values).map(([k,v])=>k+' = '+v).join('   •   ')));
    report.findings?.forEach(f=>addStep('رویداد '+f.step+' · '+rules[f.rule],f.rule));
    el('json').textContent=JSON.stringify(report,null,2); el('details').hidden=false;
  } catch(e) {
    display('بررسی اجرا نشد',e instanceof SyntaxError?'ساختار JSON را بررسی کنید.':e.message,'bad');
  } finally {
    busy=false; inputs.forEach(id=>el(id).disabled=false);
  }
}
el('run').onclick=run;
el('modelTab').onclick=()=>change('model');
el('eventTab').onclick=()=>change('event');
el('model').onchange=()=>change('model');
el('events').oninput=()=>change('event');
fetch('/api/v1/models').then(r=>r.json()).then(data=>{
  models=data;
  for(const s of data) el('model').add(new Option(s.title,s.id));
  change(mode);
}).catch(()=>display('خطای اتصال','اتصال به سرویس محلی را بررسی کنید.','bad'));
