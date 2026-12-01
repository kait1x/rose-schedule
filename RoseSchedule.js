// Rose Schedule OTA — install once. Only trust your own publisher.
// Optional: fill in the raw GitHub manifest URL before distributing.
const DEFAULT_MANIFEST = "";
const BUILTIN_VERSION = 3;
const fs = FileManager.local();
const root = fs.joinPath(fs.documentsDirectory(), 'RoseSchedule-OTA');
if (!fs.fileExists(root)) fs.createDirectory(root, true);
const statePath = fs.joinPath(root, 'state.json');
const read = (path, fallback) => {
  try {
    if (!fs.fileExists(path)) return fallback;
    const raw = fs.readString(path);
    if (typeof raw !== 'string' || !raw.trim()) return fallback;
    const value = JSON.parse(raw);
    return value && typeof value === 'object' && !Array.isArray(value) ? value : fallback;
  } catch(e) { return fallback; }
};
const defaults = {source: DEFAULT_MANIFEST, active: 0, checked: 0, previous: 0};
let state = {...defaults, ...read(statePath, {})};
if (typeof state.source !== 'string') state.source = DEFAULT_MANIFEST;
for (const k of ['active','checked','previous']) {
  if (!Number.isSafeInteger(state[k]) || state[k] < 0) state[k] = 0;
}
const save = () => fs.writeString(statePath, JSON.stringify(state));
save();
function validSource(u){return /^https:\/\/raw\.githubusercontent\.com\/[A-Za-z0-9_.-]+\/[A-Za-z0-9_.-]+\/[A-Za-z0-9_.\/-]+\/manifest\.json$/.test(u)&&!u.includes('/../')&&!u.includes('/./');}
function pathFor(v){return fs.joinPath(root,'core-'+v+'.js');}
function folderURL(){return state.source.slice(0,-'manifest.json'.length);}
async function fetchText(url){
  const r=new Request(url);r.timeoutInterval=5;
  const value=await r.loadString();
  if(r.response&&r.response.statusCode!==200)throw Error('HTTP '+r.response.statusCode);
  return value;
}
function readCore(v){const c=importModule(pathFor(v));if(c.api!==1||c.version!==v||typeof c.run!=='function')throw Error('Несовместимый модуль');return c;}
async function configure(){
  const a=new Alert();a.title='Rose Schedule • автообновления';
  a.message='Укажи Raw-ссылку на manifest.json только из репозитория автора, которому доверяешь. Он сможет обновлять код на твоём устройстве. Пустая строка — офлайн.';
  a.addTextField('https://raw.githubusercontent.com/.../manifest.json',state.source||'');a.addAction('Сохранить');a.addCancelAction('Отмена');
  if(await a.presentAlert()!==0)return;
  const u=a.textFieldValue(0).trim();
  if(u&&!validSource(u)){const b=new Alert();b.title='Неверная ссылка';b.message='Нужна Raw HTTPS-ссылка GitHub на manifest.json.';b.addAction('OK');await b.presentAlert();return;}
  if(u!==state.source){state={source:u,active:0,checked:0};save();}
}
async function update(force){
  if(!validSource(state.source||''))return;
  if(!force&&Date.now()-state.checked<15*60000)return;
  state.checked=Date.now();save();
  try{
    const m=JSON.parse(await fetchText(state.source));
    if(m.api!==1||!Number.isSafeInteger(m.version)||m.version<BUILTIN_VERSION||m.version>1000000)throw Error('Неверный manifest');
    if(m.version<=Math.max(state.active||0,BUILTIN_VERSION))return;
    const code=await fetchText(folderURL()+'RoseSchedule-core.js?v='+m.version);
    if(code.length<100||code.length>400000)throw Error('Некорректный размер модуля');
    const path=pathFor(m.version);fs.writeString(path,code);
    try{readCore(m.version);}catch(e){fs.remove(path);throw e;}
    state.previous=state.active||0;state.active=m.version;save();
  }catch(e){console.log('OTA: '+e);}
}
async function launch(){
  if(!config.runsInWidget){
    if(!state.source)await configure();
    else{const a=new Alert();a.title='Rose Schedule';a.message='Автообновления включены';a.addAction('Открыть настройки');a.addAction('Изменить источник');a.addCancelAction('Закрыть');const n=await a.presentSheet();if(n<0)return;if(n===1)await configure();}
  }
  await update(!config.runsInWidget);
  const opts={dataURL:validSource(state.source||'')?folderURL()+'RoseSchedule-data.json':''};
  if(state.active>BUILTIN_VERSION){
    try{await readCore(state.active).run(opts);return;}catch(e){console.log('Rollback: '+e);const previous=state.previous||0;state.active=previous;state.previous=0;save();
      if(previous>BUILTIN_VERSION){try{await readCore(previous).run(opts);return;}catch(e){state.active=0;save();}}
    }
  }
  await builtin(opts);
}

async function builtin(options = {}) {
// Rose Schedule 0.3 • iOS Scriptable
// Средний виджет. Расписание повторяется каждую неделю.
// Для изменений редактируй WEEK, TIMES и PALETTE ниже.

const DEFAULT_TIMES = [
  ['08:20','09:10'], ['09:20','10:00'], ['10:20','11:00'],
  ['11:20','12:00'], ['12:15','12:55'], ['13:05','13:45'],
  ['13:55','14:35']
];
const DEFAULT_WEEK = {
  1: ['Разговоры о важном','Физика','География','Алгебра','Английский','Физкультура','Физика / История'],
  2: ['Геометрия','Литература','Анализ текста','Физика','Обществознание','Физика','Английский'],
  3: ['Алгебра','ОБЗР','ТВиС','Русский язык','Русский язык','Физкультура','История'],
  4: ['Биология','Биохимия','Геометрия','Физика','Геометрия','Литература','Обществознание'],
  5: ['Алгебра','История','Алгебра','Химия','Литература','Английский','Информатика']
};
// Кабинетов на скриншотах нет. Можно добавить: 2: {0:'55', 3:'21'}
// Ключи: день недели (1–5), индекс урока (0–6).
const DEFAULT_ROOMS = {};
// Разовые изменения: '2026-12-03': ['Биология', null, ...]
// null пропускает конкретный урок, [] — отменяет все уроки дня.
const DEFAULT_OVERRIDES = {};
const ROSE = {
  light:'#B98998', middle:'#A46E80', dark:'#875365',
  text:'#FFF8FA', soft:'#F5DCE4', faint:'#F9E5EB',
  panel:'#FFFFFF', panelOpacity:0.14
};
// Настройки сохраняются локально на каждом iPhone. Ссылка — только HTTPS JSON.
const fm=FileManager.local();
const dir=fm.joinPath(fm.documentsDirectory(),'RoseSchedule-v2');
if(!fm.fileExists(dir)) fm.createDirectory(dir,true);
const settingsPath=fm.joinPath(dir,'settings.json');
const cachePath=fm.joinPath(dir,'remote.json');
const defaultData={times:DEFAULT_TIMES,week:DEFAULT_WEEK,rooms:DEFAULT_ROOMS,overrides:DEFAULT_OVERRIDES,homework:{},holidays:[]};
function readJSON(path,fallback){
  try {
    if (!fm.fileExists(path)) return fallback;
    const raw = fm.readString(path);
    if (typeof raw !== 'string' || !raw.trim()) return fallback;
    const value = JSON.parse(raw);
    return value && typeof value === 'object' && !Array.isArray(value) ? value : fallback;
  } catch(e) { return fallback; }
}
function saveJSON(path,value){fm.writeString(path,JSON.stringify(value));}
let settings={theme:'Rose',url:'',alerts:false,local:null,...readJSON(settingsPath,{})};
const themes={Rose:ROSE,AMOLED:{...ROSE,light:'#242427',middle:'#101012',dark:'#000000',text:'#FFFFFF',soft:'#C6C6CA'},Lavender:{...ROSE,light:'#ABA0CE',middle:'#81729F',dark:'#57456F',text:'#FFFFFF',soft:'#F0E7FF'},Cream:{...ROSE,light:'#D9C6B4',middle:'#B9A08E',dark:'#987B68',text:'#FFFFFF',soft:'#FFF3E6'}};
if (options.dataURL) settings.url=options.dataURL;
let PALETTE=themes[settings.theme]||ROSE;
let TIMES=DEFAULT_TIMES,WEEK=DEFAULT_WEEK,ROOMS=DEFAULT_ROOMS,OVERRIDES=DEFAULT_OVERRIDES,HOMEWORK={},HOLIDAYS=[];
const validTime=t=>typeof t==='string'&&/^([01]\d|2[0-3]):[0-5]\d$/.test(t);
const subjectList=a=>Array.isArray(a)&&a.length<=12&&a.every(x=>x===null||(typeof x==='string'&&x.length<=150));
function validate(d){
  if(!d||typeof d!=='object'||Array.isArray(d))throw Error('Нужен JSON-объект');
  if(d.times!==undefined&&(!Array.isArray(d.times)||!d.times.length||d.times.length>12||!d.times.every(t=>Array.isArray(t)&&t.length===2&&t.every(validTime)&&t[0]<t[1])))throw Error('Некорректное время');
  if(d.week!==undefined&&(!d.week||typeof d.week!=='object'||Object.keys(d.week).some(k=>!/^([0-6])$/.test(k))||!Object.values(d.week).every(subjectList)))throw Error('Некорректная неделя');
  if(d.overrides!==undefined&&(!d.overrides||typeof d.overrides!=='object'||!Object.keys(d.overrides).every(k=>/^\d{4}-\d{2}-\d{2}$/.test(k))||!Object.values(d.overrides).every(subjectList)))throw Error('Некорректные замены');
  if(d.holidays!==undefined&&(!Array.isArray(d.holidays)||!d.holidays.every(h=>typeof h==='string'&&/^\d{4}-\d{2}-\d{2}$/.test(h))))throw Error('Некорректные каникулы');
  for(const k of ['rooms','homework'])if(d[k]!==undefined&&(!d[k]||typeof d[k]!=='object'||Array.isArray(d[k])))throw Error('Некорректное поле '+k);
  return d;
}
function applyData(data){const d={...defaultData,...data};TIMES=d.times;WEEK=d.week;ROOMS=d.rooms;OVERRIDES=d.overrides;HOMEWORK=d.homework;HOLIDAYS=d.holidays;}
let syncStatus='Локальное расписание';
async function loadData(force=false){
  let data=settings.local||defaultData;
  if(settings.url){
    const cached=readJSON(cachePath,null);
    if(cached&&cached.url===settings.url){try{data=validate(cached.data);syncStatus='Кэш расписания';}catch(e){}}
    if(force||!cached||cached.url!==settings.url||Date.now()-cached.at>15*60000){
      try{const req=new Request(settings.url);req.timeoutInterval=6;const remote=validate(await req.loadJSON());if(req.response&&req.response.statusCode>=400)throw Error('HTTP '+req.response.statusCode);data=remote;saveJSON(cachePath,{url:settings.url,at:Date.now(),data:remote});syncStatus='Расписание обновлено';}catch(e){syncStatus='Нет связи · '+(cached&&cached.url===settings.url?'кэш':'локальное расписание');}
    }
  }
  applyData(data);
}
const ICONS = {
  'Разговоры о важном':'💬','Физика':'⚛️','География':'🌍',
  'Алгебра':'➗','Английский':'🇬🇧','Физкультура':'🏐',
  'Физика / История':'📚','Геометрия':'📐','Литература':'📖',
  'Анализ текста':'📝','Обществознание':'⚖️','ОБЗР':'🛡️',
  'ТВиС':'🎲','Русский язык':'✍️','История':'🏛️',
  'Биология':'🌿','Биохимия':'🧬','Химия':'🧪','Информатика':'💻'
};
const DAYS = ['Воскресенье','Понедельник','Вторник','Среда','Четверг','Пятница','Суббота'];
const SHORT_DAYS = ['Вс','Пн','Вт','Ср','Чт','Пт','Сб'];
const pad = n => String(n).padStart(2,'0');
function dateKey(d) { return `${d.getFullYear()}-${pad(d.getMonth()+1)}-${pad(d.getDate())}`; }
function dayAt(d, n) { const x = new Date(d); x.setHours(0,0,0,0); x.setDate(x.getDate()+n); return x; }
function atTime(d, t) { const x = new Date(d); const [h,m] = t.split(':').map(Number); x.setHours(h,m,0,0); return x; }
function lessonsOn(d) {
  const key = dateKey(d), weekday = d.getDay();
  const subjects = Object.prototype.hasOwnProperty.call(OVERRIDES,key) ? OVERRIDES[key] : HOLIDAYS.includes(key) ? [] : (WEEK[weekday] || []);
  return subjects.flatMap((name,i) => {
    if (!name || !TIMES[i]) return [];
    const [start,end] = TIMES[i];
    return [{name, i, start, end, room:(ROOMS[weekday] || {})[i], hw:(HOMEWORK[key]||{})[i], from:atTime(d,start), to:atTime(d,end), date:d}];
  });
}
function getState(now) {
  let lessons = [];
  for (let d=0; d<60; d++) lessons.push(...lessonsOn(dayAt(now,d)));
  const remaining = lessons.filter(l => l.to > now);
  const main = remaining[0] || null;
  const same = main ? lessonsOn(main.date) : [];
  const next = main ? remaining.filter(l => l.from > main.from && dateKey(l.date)===dateKey(main.date)).slice(0,3) : [];
  const active = !!main && main.from <= now;
  const today = lessonsOn(now);
  const done = today.filter(l => l.to <= now).length;
  const mode=!main?'free':active?'active':dateKey(main.date)!==dateKey(now)?(today.length?'finished':'free'):done?'break':'upcoming';
  const mins=main?Math.max(1,Math.ceil(((active?main.to:main.from)-now)/60000)):0;
  return {main,next,same,active,today,done,now,mode,mins};
}
function text(stack, value, size, weight='medium', color=PALETTE.text, lines=1) {
  const t = stack.addText(String(value));
  t.font = weight==='heavy' ? Font.heavySystemFont(size) : weight==='bold' ? Font.boldSystemFont(size) : weight==='regular' ? Font.systemFont(size) : Font.semiboldSystemFont(size);
  t.textColor = new Color(color);
  t.lineLimit = lines;
  t.minimumScaleFactor = 0.72;
  return t;
}
function col(parent) { const s=parent.addStack(); s.layoutVertically(); return s; }
function row(parent) { const s=parent.addStack(); s.layoutHorizontally(); s.centerAlignContent(); return s; }
function dayLabel(d,now) {
  if(dateKey(d)===dateKey(now)) return 'Сегодня';
  if(dateKey(d)===dateKey(dayAt(now,1))) return 'Завтра';
  return `${DAYS[d.getDay()]} · ${pad(d.getDate())}.${pad(d.getMonth()+1)}`;
}
function drawProgress(parent, state) {
  const r=row(parent);
  const {main,same,active,now}=state;
  for (const l of same) {
    const past=l.to<=now, selected=main && l.i===main.i;
    const dot=r.addStack();
    dot.size=new Size(selected?15:6,6);
    dot.cornerRadius=3;
    dot.backgroundColor=new Color(PALETTE.text,selected?1:past?0.65:0.25);
    r.addSpacer(4);
  }
  r.addSpacer();
}
function mainLesson(parent, state, small) {
  const {main,active,now}=state;
  text(parent, ({active:'СЕЙЧАС ИДЁТ',break:'ПЕРЕМЕНА',finished:'УРОКИ ЗАКОНЧИЛИСЬ',free:'СВОБОДНЫЙ ДЕНЬ',upcoming:'СЛЕДУЮЩИЙ УРОК'})[state.mode],10,'bold',PALETTE.soft);
  parent.addSpacer(6);
  const line=row(parent);
  const icon=line.addStack(); icon.size=new Size(35,35); icon.cornerRadius=11;
  icon.backgroundColor=new Color('#FFFFFF',0.17);
  icon.centerAlignContent(); icon.addSpacer();
  text(icon, ICONS[main.name] || '📚',19); icon.addSpacer();
  line.addSpacer(7);
  const info=col(line);
  text(info,main.name,small?14:15,'bold',PALETTE.text,2);
  text(info,(main.room?`каб. ${main.room}`:`Урок ${main.i+1} из ${state.same.length}`)+(main.hw?' · ДЗ':''),10,'medium',PALETTE.soft);
  line.addSpacer();
  parent.addSpacer(7);
  text(parent,`${main.start} – ${main.end}`,small?22:25,'heavy');
  const subtitle=active ? `До конца ${state.mins} мин` : state.mode==='break'||(state.mode==='upcoming'&&state.mins<=60)?`До начала ${state.mins} мин`:dayLabel(main.date,now);
  text(parent,subtitle,12,'bold',PALETTE.soft);
  parent.addSpacer();
  if(state.mode==='active'||state.mode==='break'){
    const previous=state.today.filter(l=>l.to<=now).slice(-1)[0];
    const start=active?main.from:previous?previous.to:now;
    const end=active?main.to:main.from;
    const fraction=Math.max(0,Math.min(1,(now-start)/Math.max(1,end-start)));
    const track=row(parent);track.size=new Size(124,4);track.cornerRadius=2;track.backgroundColor=new Color(PALETTE.text,0.22);
    if(fraction>0){const fill=track.addStack();fill.size=new Size(Math.max(1,124*fraction),4);fill.cornerRadius=2;fill.backgroundColor=new Color(PALETTE.text,0.9);}track.addSpacer();parent.addSpacer(5);
  }
  drawProgress(parent,state);
}
function following(parent,state,width) {
  const panel=col(parent); panel.size=new Size(width,0);
  panel.cornerRadius=16;
  panel.backgroundColor=new Color(PALETTE.panel,PALETTE.panelOpacity);
  panel.setPadding(9,10,9,10);
  text(panel,'ДАЛЬШЕ',10,'bold',PALETTE.soft);
  panel.addSpacer(5);
  if (!state.next.length) {
    panel.addSpacer();
    text(panel,'✦',22,'bold',PALETTE.soft);
    panel.addSpacer(3);
    text(panel,'Последний урок',13,'bold',PALETTE.text,2);
    text(panel,'Дальше отдых',10,'medium',PALETTE.soft,2);
    panel.addSpacer();
    return;
  }
  state.next.forEach((l,i)=>{
    const title=row(panel);
    text(title,ICONS[l.name]||'📚',11); title.addSpacer(4);
    text(title,l.name+(l.hw?' · ДЗ':''),12,'bold',PALETTE.text,1);
    title.addSpacer();
    text(panel,l.room?`${l.start} · каб. ${l.room}`:`${l.start} – ${l.end}`,10,'medium',PALETTE.soft);
    if(i<state.next.length-1)panel.addSpacer(6);
  });
  panel.addSpacer();
}
function buildWidget(now,family) {
  const state=getState(now), w=new ListWidget();
  if(family.startsWith('accessory')){
    w.addAccessoryWidgetBackground=family!=='accessoryInline';w.setPadding(3,5,3,5);
    if(!state.main){text(w,'Нет уроков',13);return w;}
    const m=state.main;const label=state.active?'Сейчас':state.mode==='break'?'Перемена':dayLabel(m.date,now);
    if(family==='accessoryInline')text(w,`${ICONS[m.name]||'📚'} ${m.name} · ${state.active?m.end:m.start}`,12);
    else if(family==='accessoryCircular'){w.addSpacer();const a=text(w,state.active?m.end:m.start,15,'bold');a.centerAlignText();const b=text(w,state.active?'Конец':'Начало',9);b.centerAlignText();w.addSpacer();}
    else{ text(w,label.toUpperCase(),9,'bold');text(w,m.name,15,'bold');text(w,`${m.start} – ${m.end}`,12); }
    w.refreshAfterDate=new Date(Math.min(now.getTime()+5*60000,state.active?m.to.getTime():m.from.getTime()));return w;
  }
  const g=new LinearGradient();
  g.colors=[new Color(PALETTE.light),new Color(PALETTE.middle),new Color(PALETTE.dark)];
  g.locations=[0,0.50,1]; g.startPoint=new Point(0,0); g.endPoint=new Point(1,1);
  w.backgroundGradient=g;
  w.setPadding(11,14,11,14);
  if (!state.main) {
    w.addSpacer(); text(w,'✦ Свободное время',18,'bold'); text(w,'Нет занятий в ближайшие дни',12,'medium',PALETTE.soft,2); w.addSpacer();
  } else if (family==='small') {
    const body=col(w); mainLesson(body,state,true);
  } else {
    const width=Device.screenSize().width;
    const panelWidth=width<=375?119:132;
    const body=w.addStack(); body.layoutHorizontally(); body.topAlignContent();
    const left=col(body); mainLesson(left,state,false);
    body.addSpacer(10);
    following(body,state,panelWidth);
    if(family==='large') {
      w.addSpacer(14);
      text(w,DAYS[state.main.date.getDay()].toUpperCase()+' · РАСПИСАНИЕ',11,'bold',PALETTE.soft);
      w.addSpacer(7);
      for(const l of state.same){
        const line=row(w);
        text(line,`${l.i+1}`,11,'bold',PALETTE.soft); line.addSpacer(8);
        text(line,`${ICONS[l.name]||'📚'}  ${l.name}`,13,'medium'); line.addSpacer();
        text(line,l.start,12,'bold',PALETTE.soft);
        w.addSpacer(5);
      }
    }
  }
  const candidates = [new Date(now.getTime()+5*60000),dayAt(now,1)];
  if(state.main){ if(state.main.from>now)candidates.push(state.main.from); if(state.main.to>now)candidates.push(state.main.to); }
  w.refreshAfterDate=new Date(Math.min(...candidates.map(d=>d.getTime())));
  return w;
}

// Уведомления: планируются только после явного включения в меню.
const prefix='rose-schedule-v2-';
async function clearAlerts(){const existing=await Notification.allPending();const ids=existing.map(n=>n.identifier).filter(x=>typeof x==='string'&&x.startsWith(prefix));if(ids.length)await Notification.removePending(ids);}
async function planAlerts(){
  await clearAlerts();if(!settings.alerts)return 0;
  const now=new Date();let count=0;
  for(let d=0;d<7;d++)for(const l of lessonsOn(dayAt(now,d))){
    const fire=new Date(l.from.getTime()-5*60000);if(fire<=now||count>=35)continue;
    const n=new Notification();n.identifier=prefix+dateKey(l.date)+'-'+l.i;n.title='Через 5 минут · '+l.name;n.body=l.start+' – '+l.end+(l.room?' · каб. '+l.room:'')+(l.hw?' · Есть ДЗ':'');n.setTriggerDate(fire);await n.schedule();count++;
  }return count;
}
async function choose(title,message,items){const a=new Alert();a.title=title;a.message=message;items.forEach(x=>a.addAction(x));a.addCancelAction('Закрыть');return await a.presentSheet();}
async function input(title,message,value){const a=new Alert();a.title=title;a.message=message;a.addTextField('',value||'');a.addAction('Сохранить');a.addCancelAction('Отмена');return await a.presentAlert()===0?a.textFieldValue(0):null;}
async function info(title,message){const a=new Alert();a.title=title;a.message=message;a.addAction('OK');await a.presentAlert();}
function saveSettings(){saveJSON(settingsPath,options.dataURL?{...settings,url:''}:settings);}
function activeLocal(){return JSON.parse(JSON.stringify(settings.local||defaultData));}
async function editDay(){
  const names=['Понедельник','Вторник','Среда','Четверг','Пятница','Суббота','Воскресенье'];const pick=await choose('Редактор','При удалённом расписании сначала отключи ссылку.',names);if(pick<0)return;
  if(settings.url){await info('Удалённое расписание','Отключи ссылку в настройках или измени JSON на сервере.');return;}
  const day=(pick+1)%7;const data=activeLocal();data.week=data.week||{};
  const a=new Alert();a.title=names[pick];a.message='Пустое поле = нет урока. Кабинеты задаются отдельно в JSON.';
  (data.times||DEFAULT_TIMES).forEach((t,i)=>a.addTextField(t[0],(data.week[day]||[])[i]||''));a.addAction('Сохранить');a.addCancelAction('Отмена');if(await a.presentAlert()!==0)return;
  data.week[day]=(data.times||DEFAULT_TIMES).map((_,i)=>a.textFieldValue(i).trim()||null);settings.local=validate(data);saveSettings();await loadData();if(settings.alerts)await planAlerts();
}
async function editOverride(){
  if(settings.url){await info('Удалённое расписание','Измени JSON на сервере или отключи ссылку.');return;}
  const date=await input('Изменения / каникулы','Дата в формате ГГГГ-ММ-ДД',dateKey(new Date()));if(date===null)return;if(!/^\d{4}-\d{2}-\d{2}$/.test(date)){await info('Ошибка','Нужна дата ГГГГ-ММ-ДД');return;}
  const choice=await choose(date,'Разовое изменение расписания',['Отменить все уроки','Изменить уроки','Вернуть обычную неделю']);if(choice<0)return;
  const data=activeLocal();data.overrides=data.overrides||{};
  if(choice===0)data.overrides[date]=[];else if(choice===2)delete data.overrides[date];else{
    const d=new Date(date+'T12:00:00');if(isNaN(d.getTime()))return;
    const original=data.overrides[date]||data.week[d.getDay()]||[];const a=new Alert();a.title=date;(data.times||DEFAULT_TIMES).forEach((t,i)=>a.addTextField(t[0],original[i]||''));a.addAction('Сохранить');a.addCancelAction('Отмена');if(await a.presentAlert()!==0)return;data.overrides[date]=(data.times||DEFAULT_TIMES).map((_,i)=>a.textFieldValue(i).trim()||null);
  }
  settings.local=validate(data);saveSettings();await loadData();if(settings.alerts)await planAlerts();
}
async function editHomework(){
  if(settings.url){await info('Удалённое расписание','Домашние задания задаются в общем JSON.');return;}
  const date=await input('Домашнее задание','Дата ГГГГ-ММ-ДД',dateKey(new Date()));if(date===null||!/^\d{4}-\d{2}-\d{2}$/.test(date))return;
  const data=activeLocal();data.homework=data.homework||{};const day=data.homework[date]||{};
  const n=await input('Номер урока','От 1 до '+TIMES.length,'1');if(n===null||!/^\d+$/.test(n)||+n<1||+n>TIMES.length)return;const value=await input('Задание','Пустое поле удаляет ДЗ',String(day[+n-1]||''));if(value===null)return;
  if(value.trim())day[+n-1]=value.trim();else delete day[+n-1];data.homework[date]=day;settings.local=validate(data);saveSettings();await loadData();
}
async function menu(){
  while(true){
    const n=await choose('Rose Schedule 0.3',syncStatus,['Предпросмотр','Тема: '+settings.theme,'Ссылка на расписание','Обновить расписание','Редактор недели','Замены и каникулы','Домашние задания',settings.alerts?'Отключить уведомления':'Включить уведомления за 5 минут','Экспорт JSON']);
    if(n<0)return;
    try{
      if(n===0){const f=await choose('Предпросмотр','Размер виджета',['Medium','Small','Large','Экран блокировки']);const family=['medium','small','large','accessoryRectangular'][f];if(!family)continue;const w=buildWidget(new Date(),family);if(f===0)await w.presentMedium();else if(f===1)await w.presentSmall();else if(f===2)await w.presentLarge();else await w.presentAccessoryRectangular();}
      if(n===1){const keys=Object.keys(themes);const i=await choose('Цветовая тема','',keys);if(i>=0){settings.theme=keys[i];PALETTE=themes[keys[i]];saveSettings();}}
      if(n===2 && options.dataURL){await info('Общий источник','Расписание обновляется автоматически из общего репозитория. Чтобы сменить источник, открой загрузчик.');continue;}
      if(n===2){const u=await input('Ссылка на JSON','HTTPS Raw URL. Пустое поле отключает синхронизацию.',settings.url);if(u!==null){if(u.trim()&&!/^https:\/\//i.test(u.trim()))throw Error('Требуется HTTPS-ссылка');settings.url=u.trim();saveSettings();await loadData(true);if(settings.alerts)await planAlerts();await info('Синхронизация',syncStatus);}}
      if(n===3){await loadData(true);if(settings.alerts)await planAlerts();await info('Синхронизация',syncStatus);}
      if(n===4)await editDay();if(n===5)await editOverride();if(n===6){const d=await choose('Домашние задания','',['Посмотреть ближайшие','Редактировать']);if(d===1)await editHomework();if(d===0){let lines=[];for(let i=0;i<7;i++)for(const l of lessonsOn(dayAt(new Date(),i)))if(l.hw)lines.push(dateKey(l.date)+' · '+l.name+'\n'+l.hw);await info('Домашние задания',lines.join('\n\n')||'Нет заданий');}}
      if(n===7){settings.alerts=!settings.alerts;saveSettings();const count=await planAlerts();await info('Уведомления',settings.alerts?`Запланировано: ${count}. Виджет попытается автоматически продлевать уведомления.`:'Отключены');}
      if(n===8){Pasteboard.copyString(JSON.stringify({times:TIMES,week:WEEK,rooms:ROOMS,overrides:OVERRIDES,homework:HOMEWORK,holidays:HOLIDAYS},null,2));await info('JSON','Скопирован в буфер обмена.');}
    }catch(e){await info('Ошибка',String(e));}
  }
}
await loadData(!config.runsInWidget);
if(config.runsInWidget){
  Script.setWidget(buildWidget(new Date(),config.widgetFamily||'medium'));
  if(settings.alerts){
    try{
      const markerPath=fm.joinPath(dir,'alert-sync.json');
      const fingerprint=JSON.stringify([TIMES,WEEK,ROOMS,OVERRIDES,HOMEWORK,HOLIDAYS]);
      const marker=readJSON(markerPath,{});
      if(marker.day!==dateKey(new Date())||marker.fingerprint!==fingerprint){
        await planAlerts();saveJSON(markerPath,{day:dateKey(new Date()),fingerprint});
      }
    }catch(e){console.log('Notification sync: '+e);}
  }
}else await menu();

}

try { await launch(); } finally { Script.complete(); }
