// Rose Schedule OTA — install once. Only trust your own publisher.
// Optional: fill in the raw GitHub manifest URL before distributing.
const DEFAULT_MANIFEST = "https://raw.githubusercontent.com/kait1x/rose-schedule/main/soc-eco/manifest.json";
const BUILTIN_VERSION = 19;
const fs = FileManager.local();
const root = fs.joinPath(fs.documentsDirectory(), 'RoseSchedule-social-OTA');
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
    const m=JSON.parse(await fetchText(state.source+'?t='+Math.floor(Date.now()/900000)));
    if(m.api!==1||!Number.isSafeInteger(m.version)||m.version<BUILTIN_VERSION||m.version>1000000)throw Error('Неверный manifest');
    if(m.version<=BUILTIN_VERSION)return;
    if(m.version<=state.active&&fs.fileExists(pathFor(state.active)))return;
    const code=await fetchText(folderURL()+'RoseSchedule-core.js?v='+m.version);
    if(code.length<100||code.length>400000)throw Error('Некорректный размер модуля');
    const path=pathFor(m.version);fs.writeString(path,code);
    try{readCore(m.version);}catch(e){fs.remove(path);throw e;}
    state.previous=state.active||0;state.active=m.version;save();
  }catch(e){console.log('OTA: '+e);}
}
async function launch(){
  const query=typeof args!=='undefined'?(args.queryParameters||{}):{};
  const direct=query.view==='refresh'||query.view==='week';
  await update(!config.runsInWidget);
  const opts={configure,dataURL:validSource(state.source||'')?folderURL()+'RoseSchedule-data.json':''};
  if(state.active>BUILTIN_VERSION){
    try{await readCore(state.active).run(opts);return;}catch(e){console.log('Rollback: '+e);const previous=state.previous||0;state.active=previous;state.previous=0;save();
      if(previous>BUILTIN_VERSION){try{await readCore(previous).run(opts);return;}catch(e){state.active=0;save();}}
    }
  }
  await builtin(opts);
}

async function builtin(options = {}) {
// Rose Schedule 0.6.4 • iOS Scriptable
// Средний виджет. Расписание повторяется каждую неделю.
// Для изменений редактируй WEEK, TIMES и PALETTE ниже.

const DEFAULT_TIMES = [
  ['08:20','09:10'], ['09:20','10:00'], ['10:20','11:00'],
  ['11:20','12:00'], ['12:15','12:55'], ['13:05','13:45'],
  ['13:55','14:35']
];
const DEFAULT_WEEK = {
  "1": [
    "Разговоры о важном",
    "История (профиль)",
    "География",
    "Алгебра",
    "Английский",
    "Физкультура",
    "История (профиль)"
  ],
  "2": [
    "Геометрия",
    "Литература",
    "Анализ текста",
    "История (профиль)",
    "Обществознание",
    "История (профиль)",
    "Английский"
  ],
  "3": [
    "Алгебра",
    "ОБЗР",
    "ТВиС",
    "Русский язык",
    "Русский язык",
    "Физкультура",
    "Физика (база)"
  ],
  "4": [
    "Биология",
    "Биохимия",
    "Геометрия",
    "История (профиль)",
    "Геометрия",
    "Литература",
    "Обществознание"
  ],
  "5": [
    "Алгебра",
    "Физика (база)",
    "Алгебра",
    "Химия",
    "Литература",
    "Английский",
    "Информатика"
  ]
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
const dir=fm.joinPath(fm.documentsDirectory(),'RoseSchedule-social-v2');
if(!fm.fileExists(dir)) fm.createDirectory(dir,true);
const settingsPath=fm.joinPath(dir,'settings.json');
const homeworkPath=fm.joinPath(dir,'personal-homework.json');
const donePath=fm.joinPath(dir,'homework-done.json');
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
let settings={theme:'Rose',url:'',alerts:false,local:null,accent:'',solid:false,seenRelease:0,...readJSON(settingsPath,{})};
const themes={Rose:ROSE,AMOLED:{...ROSE,light:'#242427',middle:'#101012',dark:'#000000',text:'#FFFFFF',soft:'#C6C6CA'},Lavender:{...ROSE,light:'#ABA0CE',middle:'#81729F',dark:'#57456F',text:'#FFFFFF',soft:'#F0E7FF'},Cream:{...ROSE,light:'#D9C6B4',middle:'#B9A08E',dark:'#987B68',text:'#FFFFFF',soft:'#FFF3E6'}};
if (options.dataURL) settings.url=options.dataURL;
let PALETTE=themes[settings.theme]||ROSE;
const hexColor=v=>typeof v==='string'&&/^#[0-9a-f]{6}$/i.test(v);
const accent=()=>hexColor(settings.accent)?settings.accent:PALETTE.text;
const changedDay=d=>Object.prototype.hasOwnProperty.call(OVERRIDES,dateKey(d));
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
function applyData(data){const d={...defaultData,...data};TIMES=d.times;WEEK=d.week;ROOMS=d.rooms;OVERRIDES=d.overrides;HOMEWORK={...d.homework};for(const [date,day] of Object.entries(readJSON(homeworkPath,{}))){HOMEWORK[date]={...(HOMEWORK[date]||{}),...day};}HOLIDAYS=d.holidays;}
let syncStatus='Локальное расписание';
async function loadData(force=false){
  let data=settings.local||defaultData;
  if(settings.url){
    const cached=readJSON(cachePath,null);
    if(cached&&cached.url===settings.url){try{data=validate(cached.data);syncStatus='Кэш расписания';}catch(e){}}
    if(force||!cached||cached.url!==settings.url||Date.now()-cached.at>15*60000){
      try{const req=new Request(settings.url);req.timeoutInterval=config.runsInWidget?3:6;const remote=validate(await req.loadJSON());if(req.response&&req.response.statusCode>=400)throw Error('HTTP '+req.response.statusCode);data=remote;saveJSON(cachePath,{url:settings.url,at:Date.now(),data:remote});syncStatus='Расписание обновлено';}catch(e){syncStatus='Нет связи · '+(cached&&cached.url===settings.url?'кэш':'локальное расписание');}
    }
  }
  applyData(data);
}
const ICONS = {
  'Разговоры о важном':'bubble.left.and.bubble.right','Физика':'atom','Физика (профиль)':'atom','Физика (база)':'atom','География':'globe',
  'Алгебра':'divide','Английский':'character.bubble','Физкультура':'sportscourt',
  'Физика / История':'books.vertical','Геометрия':'triangle','Литература':'book',
  'Анализ текста':'doc.text.magnifyingglass','Обществознание':'scale.3d','ОБЗР':'shield',
  'ТВиС':'dice','Русский язык':'pencil','История':'building.columns','История (база)':'building.columns','История (профиль)':'building.columns',
  'Биология':'leaf','Биохимия':'cross.case','Химия':'testtube.2','Информатика':'desktopcomputer'
};
// Native monochrome icons, with a safe fallback on older iOS versions.
function subjectIcon(stack, name, size, tint=PALETTE.text) {
  for (const candidate of [ICONS[name] || 'book', 'book']) {
    try {
      const symbol = SFSymbol.named(candidate);
      if (!symbol || !symbol.image) continue;
      symbol.applyFont(Font.mediumSystemFont(size));
      const image = stack.addImage(symbol.image);
      image.imageSize = new Size(size, size);
      image.tintColor = new Color(tint);
      image.applyFittingContentMode();
      return;
    } catch (e) {}
  }
  text(stack, '·', size, 'bold');
}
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
    return [{name, i, start, end, room:(ROOMS[weekday] || {})[i], hw:(HOMEWORK[key]||{})[i], changed:Object.prototype.hasOwnProperty.call(OVERRIDES,key)&&name!==(WEEK[weekday]||[])[i], from:atTime(d,start), to:atTime(d,end), date:d}];
  });
}
function getState(now) {
  const today=lessonsOn(now);
  let same=today,remaining=today.filter(l=>l.to>now);
  for(let d=1;!remaining.length&&d<60;d++){same=lessonsOn(dayAt(now,d));remaining=same.filter(l=>l.to>now);}
  const main=remaining[0]||null;
  if(!main)same=[];
  const next=main?remaining.filter(l=>l.from>main.from).slice(0,3):[];
  const active=!!main&&main.from<=now;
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
function drawProgress(parent, state, compact=false) {
  const r=row(parent);
  const {main,same,active,now}=state;
  for (const l of same) {
    const past=l.to<=now, selected=main && l.i===main.i;
    const dot=r.addStack();
    dot.size=new Size(compact?(selected?10:4):(selected?15:6),compact?4:6);
    dot.cornerRadius=3;
    dot.backgroundColor=new Color(selected?accent():PALETTE.text,selected?1:past?0.65:0.25);
    if(l!==same[same.length-1])r.addSpacer(compact?3:4);
  }
  if(!compact)r.addSpacer();
}
function refreshURL(family){return 'scriptable:///run?scriptName='+encodeURIComponent(Script.name())+'&view=refresh&family='+encodeURIComponent(family);}
function mainLesson(parent,state,small){
  const {main,active,now}=state;
  const label=({active:'СЕЙЧАС ИДЁТ',break:'ПЕРЕМЕНА',finished:'УРОКИ ЗАКОНЧИЛИСЬ',free:'СВОБОДНЫЙ ДЕНЬ',upcoming:'СЛЕДУЮЩИЙ УРОК'})[state.mode];
  text(parent,label,10,'bold',PALETTE.soft); parent.addSpacer(3);
  const line=row(parent);
  const icon=line.addStack();icon.size=new Size(small?27:29,small?27:29);icon.cornerRadius=9;
  icon.backgroundColor=new Color('#FFFFFF',0.15);icon.centerAlignContent();icon.addSpacer();
  subjectIcon(icon,main.name,small?16:18);icon.addSpacer();line.addSpacer(6);
  const info=col(line);
  const ordinal=state.same.findIndex(l=>l.i===main.i)+1;
  text(info,main.name,small?15:17,'bold',PALETTE.text,small?2:1);
  text(info,(main.room?'каб. '+main.room:'Урок '+ordinal+' из '+state.same.length)+(main.changed?' · Замена':main.hw?' · ДЗ':''),10,'medium',PALETTE.soft);
  line.addSpacer(); parent.addSpacer(3);
  const counting=active||state.mode==='break'||(state.mode==='upcoming'&&state.mins<=60);
  if(counting){
    text(parent,active?main.end:main.start,small?29:32,'heavy');
    const subtitle=active?'Конец урока':'Начало урока';
    text(parent,subtitle,small?10:11,'medium',PALETTE.soft,small?2:1);
  }else{
    text(parent,main.start+' – '+main.end,small?21:25,'heavy');
    text(parent,dayLabel(main.date,now),12,'medium',PALETTE.soft);
  }
  parent.addSpacer();
  if(small)drawProgress(parent,state);
  if(small){parent.addSpacer(3);text(parent,'До '+state.same[state.same.length-1].end+' · 0.6.4',9,'medium',PALETTE.soft);}
}
function dayFooter(parent,state){
  const r=row(parent);r.size=new Size(0,14);
  const today=state.today,last=today[today.length-1];
  if(last&&last.to>state.now){
    text(r,'Домой в '+last.end,11,'bold',PALETTE.soft);
    r.addSpacer();
    if(state.same.length<=8){drawProgress(r,state,true);r.addSpacer();}
    text(r,'Ост. '+(today.length-state.done),11,'bold',PALETTE.soft);
  }else{
    text(r,last?'Все уроки закончились':'Сегодня без уроков',11,'bold',PALETTE.soft);
    r.addSpacer();
    if(state.main)text(r,dayLabel(state.main.date,state.now),10,'medium',PALETTE.soft);
  }
}
function compactSubject(name){
  const names={'Физика (профиль)':'Физика проф.','Физика (база)':'Физика баз.','История (профиль)':'История проф.','История (база)':'История баз.','Обществознание':'Общество','Разговоры о важном':'Разговоры','Русский язык':'Русский','Физика / История':'Физика / ист.','Анализ текста':'Анализ текста','Физкультура':'Физ-ра','Информатика':'Информатика'};
  return names[name]||name;
}
function following(parent,state,width,height){
  const panel=col(parent);panel.size=new Size(width,height);panel.cornerRadius=13;
  panel.backgroundColor=new Color(PALETTE.panel,PALETTE.panelOpacity);panel.setPadding(7,8,7,8);
  text(panel,'ДАЛЬШЕ',10,'bold',PALETTE.soft);panel.addSpacer(3);
  if(!state.next.length){
    panel.addSpacer();text(panel,'Последний урок',16,'bold',PALETTE.text,2);
    panel.addSpacer(3);text(panel,'Дальше отдых',11,'medium',PALETTE.soft,2);panel.addSpacer();return;
  }
  if(state.next.length===1){
    const l=state.next[0];panel.addSpacer();
    const line=row(panel);subjectIcon(line,l.name,18);line.addSpacer(5);
    text(line,l.name+(l.changed?' *':l.hw?' · ДЗ':''),15,'bold',PALETTE.text,2);line.addSpacer();
    panel.addSpacer(4);text(panel,l.room?l.start+' · каб. '+l.room:l.start+' – '+l.end,13,'medium',PALETTE.soft);
    panel.addSpacer();return;
  }
  if(state.next.length===3){
    panel.addSpacer();
    for(let i=0;i<state.next.length;i++){
      const l=state.next[i],line=row(panel);
      text(line,compactSubject(l.name)+(l.changed?' *':l.hw?' •':''),11,'bold',PALETTE.text,1);
      line.addSpacer(3);line.addSpacer();
      text(line,l.start,10,'medium',PALETTE.soft);
      if(i<state.next.length-1)panel.addSpacer(6);
    }
    panel.addSpacer();return;
  }
  panel.addSpacer();
  for(let i=0;i<state.next.length;i++){
    const l=state.next[i],line=row(panel);subjectIcon(line,l.name,13);line.addSpacer(4);
    text(line,l.name+(l.changed?' *':l.hw?' · ДЗ':''),13,'bold',PALETTE.text,1);line.addSpacer();
    text(panel,l.room?l.start+' · каб. '+l.room:l.start+' – '+l.end,10,'medium',PALETTE.soft);
    if(i<state.next.length-1)panel.addSpacer(4);
  }
  panel.addSpacer();
}
function buildWidget(now,family) {
  const state=getState(now), w=new ListWidget();
  try { w.url=family==='small'?refreshURL(family):'scriptable:///run?scriptName='+encodeURIComponent(Script.name())+'&view=week'; } catch(e) {}

  if(family.startsWith('accessory')){
    // Keep the rectangular system background OFF: it can render as a sharp rectangle.
    // The rounded inner stack supplies a lightweight adaptive monochrome card.
    w.addAccessoryWidgetBackground=family==='accessoryCircular';
    w.setPadding(0,0,0,0);
    const m=state.main;
    const label=!m?'СВОБОДНО':state.active?'СЕЙЧАС':state.mode==='break'?'ПЕРЕМЕНА':dayLabel(m.date,now).toUpperCase();
    const ink='#FFFFFF';
    const lockText=(stack,value,size,weight='medium')=>text(stack,value,size,weight,ink,1);
    if(family==='accessoryInline'){
      lockText(w,m?compactSubject(m.name)+' · '+(state.active?m.end:m.start):'Нет уроков',12);
    }else if(family==='accessoryCircular'){
      w.setPadding(2,2,2,2);w.addSpacer();
      const a=lockText(w,m?(state.active?m.end:m.start):'—',17,'bold');a.centerAlignText();
      const b=lockText(w,m?(state.active?'Конец':'Начало'):'Свободно',10);b.centerAlignText();
      w.addSpacer();
    }else{
      w.setPadding(0,0,0,0);w.spacing=0;
      w.addSpacer();
      const card=row(w);card.cornerRadius=12;card.spacing=0;
      card.backgroundColor=new Color(ink,0.16);card.setPadding(4,5,4,5);
      if(m){
        const tile=row(card);tile.size=new Size(31,35);tile.cornerRadius=8;
        tile.backgroundColor=new Color(ink,0.14);
        tile.addSpacer();subjectIcon(tile,m.name,21,ink);tile.addSpacer();
        card.addSpacer(4);
      }
      const info=col(card);info.spacing=1;
      lockText(info,label,10,'bold');
      lockText(info,m?compactSubject(m.name):'Нет уроков',17,'bold');
      lockText(info,m?m.start+'–'+m.end:'Свободные дни',12,'medium');
      card.addSpacer();
      w.addSpacer();
    }
    const nextRefresh=m?(state.active?m.to.getTime():m.from.getTime()):now.getTime()+15*60000;
    w.refreshAfterDate=new Date(Math.min(now.getTime()+5*60000,nextRefresh));
    return w;
  }
  const g=new LinearGradient();
  g.colors=[new Color(PALETTE.light),new Color(PALETTE.middle),new Color(PALETTE.dark)];
  g.locations=[0,0.50,1]; g.startPoint=new Point(0,0); g.endPoint=new Point(1,1);
  if(settings.solid)w.backgroundColor=new Color(PALETTE.dark);else w.backgroundGradient=g;
  w.setPadding(10,12,10,12);w.spacing=0;
  if (!state.main) {
    w.addSpacer(); text(w,'✦ Свободное время',18,'bold'); text(w,'Нет занятий в ближайшие дни',12,'medium',PALETTE.soft,2); w.addSpacer(); text(w,'0.6.4',9,'medium',PALETTE.soft);
  } else if (family==='small') {
    const body=col(w); mainLesson(body,state,true);
  } else {
    const width=Device.screenSize().width;
    const panelWidth=width<=375?115:width<=402?126:138;
    const bodyHeight=width<=375?91:width<=402?98:105;
    const header=row(w);header.size=new Size(0,14);
    text(header,DAYS[now.getDay()].toUpperCase()+' · '+pad(now.getDate())+'.'+pad(now.getMonth()+1),10,'bold',PALETTE.soft);
    header.addSpacer();
    text(header,(changedDay(now)?'ИЗМ.':state.done+' / '+state.today.length)+' · 0.6.4',10,'bold',PALETTE.soft);
    header.addSpacer(5);
    const refresh= row(header);refresh.setPadding(0,3,0,3);
    refresh.url=refreshURL(family);const refreshLabel=text(refresh,'↻',15,'bold',PALETTE.text);refreshLabel.url=refresh.url;
    w.addSpacer(5);
    const body=w.addStack();body.layoutHorizontally();body.topAlignContent();body.size=new Size(0,bodyHeight);
    const left=col(body);left.size=new Size(0,bodyHeight);left.spacing=0;mainLesson(left,state,false);
    body.addSpacer(9);
    following(body,state,panelWidth,bodyHeight);
    w.addSpacer();dayFooter(w,state);
    if(family==='large') {
      w.addSpacer(14);
      text(w,DAYS[state.main.date.getDay()].toUpperCase()+' · РАСПИСАНИЕ',11,'bold',PALETTE.soft);
      w.addSpacer(7);
      for(const l of state.same){
        const line=row(w);
        text(line,`${l.i+1}`,11,'bold',PALETTE.soft); line.addSpacer(8);
        subjectIcon(line,l.name,14); line.addSpacer(5); text(line,l.name+(l.changed?' · Замена':''),13,'medium'); line.addSpacer();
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
const prefix='rose-schedule-social-v2-';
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
  const dates=Array.from({length:14},(_,i)=>dayAt(new Date(),i));
  const n=await choose('Дата задания','Выбери день',dates.map(d=>dateKey(d)));
  if(n<0)return;
  const lessons=lessonsOn(dates[n]);if(!lessons.length){await info('Нет уроков','Выбери другой день');return;}
  const j=await choose('Предмет','',lessons.map(l=>(l.i+1)+'. '+l.name));if(j<0)return;
  const l=lessons[j],date=dateKey(l.date);
  const value=await input(l.name,'Пустое поле скрывает задание',String(l.hw||''));if(value===null)return;
  const data=readJSON(homeworkPath,{});data[date]={...(data[date]||{}),[l.i]:value.trim()};saveJSON(homeworkPath,data);await loadData();
}
async function homeworkMenu(){
  const dates=Array.from({length:14},(_,i)=>dayAt(new Date(),i));
  const rows=dates.flatMap(d=>lessonsOn(d).map(l=>({date:dateKey(d),i:l.i,name:l.name,hw:String(l.hw||'')})));
  const done=readJSON(donePath,{}), personal=readJSON(homeworkPath,{});
  const payload=JSON.stringify({rows,done}).replace(/</g,'\\u003c');
  const w=new WebView();
  await w.loadHTML(`<!doctype html><html lang="ru"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover"><style>
  *{box-sizing:border-box}body{margin:0;background:#f8edf1;color:#35242c;font:16px -apple-system,BlinkMacSystemFont,sans-serif;padding:72px 18px 48px}h1{font-size:34px;letter-spacing:-1.4px;margin:6px 0 16px}small{color:#95677b}header{display:flex;align-items:center;justify-content:space-between}button,select,textarea{font:inherit}button{border:0;border-radius:14px;padding:12px 16px;background:#a46e80;color:white;font-weight:600}button.secondary{background:#ead5df;color:#75465b}section{background:#fff8fa;border-radius:22px;padding:18px;margin:14px 0}h2{font-size:15px;color:#946477;margin:22px 4px 8px}article{display:flex;gap:12px;align-items:flex-start;padding:15px 0;border-bottom:1px solid #efdee5}article:last-child{border:0;padding-bottom:0}article div{flex:1;min-width:0}article p{white-space:pre-wrap;overflow-wrap:anywhere;margin:5px 0;color:#745664;line-height:1.4}input[type=checkbox]{appearance:none;width:25px;height:25px;border:1.5px solid #c69aab;border-radius:50%;flex:none;margin:0}input:checked{background:#a46e80;border-color:#a46e80}input:checked:after{content:'✓';color:white;display:block;text-align:center;line-height:22px}progress{width:100%;height:8px;accent-color:#a46e80}select,textarea{width:100%;border:0;background:#f1e2e8;border-radius:12px;padding:12px;margin:6px 0;color:#35242c}textarea{min-height:110px}dialog{border:0;border-radius:24px;width:calc(100% - 32px);max-width:480px;background:#fff8fa;color:#35242c;padding:20px}dialog::backdrop{background:#35242c66}.actions{display:flex;gap:8px;justify-content:space-between}.edit{background:transparent;color:#a46e80;padding:2px 4px}.muted{opacity:.55}
  .filters{display:flex;gap:6px;flex-wrap:wrap;margin:12px 0}.filters button{flex:1;background:#ead5df;color:#75465b;padding:10px}.filters button.active{background:#a46e80;color:white}.daynav{display:flex;align-items:center;gap:8px}.daynav select{flex:1;min-width:0}.daynav button{padding:10px}.quick{width:100%;margin-top:8px} </style><header><small>ROSE SCHEDULE</small><button id="add">+ Добавить</button></header><h1>Домашние задания</h1><section><small>Твой прогресс</small><h1 id="count" style="font-size:28px;margin:8px 0"></h1><progress id="progress"></progress></section><div class="filters" id="filters"></div><div class="daynav" id="daynav" hidden><button id="prev">‹</button><select id="day"></select><button id="next">›</button></div><div id="list"></div><dialog id="editor"><h2 style="margin-top:0">Домашнее задание</h2><select id="date"></select><select id="subject"></select><textarea id="task" placeholder="Что нужно сделать?"></textarea><div class="actions"><button class="secondary" id="cancel">Отмена</button><button id="save">Сохранить</button></div></dialog><script>
  const data=${payload};const rows=data.rows,done=data.done,changes={};const $=id=>document.getElementById(id);let mode='pending';const days=[...new Set(rows.map(l=>l.date))];const key=l=>l.date+'|'+l.i+'|'+l.name+'|'+l.hw;
  function el(tag,txt){const e=document.createElement(tag);if(txt!==undefined)e.textContent=txt;return e}
  function render(){const all=rows.filter(l=>l.hw);const n=all.filter(l=>done[key(l)]).length;const active=all.filter(l=>mode==='all'||(mode==='pending'&&!done[key(l)])||(mode==='day'&&l.date===$('day').value));$('count').textContent=n+' из '+all.length+' выполнено';$('progress').max=Math.max(1,all.length);$('progress').value=n;const list=$('list');list.replaceChildren();if(!active.length){const empty=el('section',mode==='pending'?'Нет невыполненных заданий': 'Нет заданий на выбранный период');list.append(empty)}if(mode==='day'){const sec=el('section');for(const l of rows.filter(x=>x.date===$('day').value&&!x.hw)){const b=el('button','+ '+l.name);b.className='secondary quick';b.onclick=()=>open(l);sec.append(b)}if(sec.childNodes.length)list.append(sec)}for(const date of [...new Set(active.map(l=>l.date))]){list.append(el('h2',new Date(date+'T12:00:00').toLocaleDateString('ru-RU',{weekday:'long',day:'numeric',month:'long'})));const sec=el('section');for(const l of active.filter(x=>x.date===date)){const a=el('article'),c=el('input');c.type='checkbox';c.checked=!!done[key(l)];c.onchange=()=>{done[key(l)]=c.checked;render()};const d=el('div');if(c.checked)d.className='muted';d.append(el('strong',l.name),el('p',l.hw));const e=el('button','Изм.');e.className='edit';e.onclick=()=>open(l);a.append(c,d,e);sec.append(a)}list.append(sec)}}
  function subjects(){const select=$('subject');select.replaceChildren();for(const l of rows.filter(x=>x.date===$('date').value)){const o=el('option',(l.i+1)+'. '+l.name);o.value=l.i;select.append(o)}fill()}
  function current(){return rows.find(l=>l.date===$('date').value&&String(l.i)===$('subject').value)}
  function fill(){$('task').value=current()?.hw||''}
  function open(l){$('date').replaceChildren();for(const d of [...new Set(rows.map(x=>x.date))]){const o=el('option',d);o.value=d;o.textContent=new Date(d+'T12:00:00').toLocaleDateString('ru-RU',{weekday:'short',day:'numeric',month:'long'});$('date').append(o)}if(l)$('date').value=l.date;else if(mode==='day')$('date').value=$('day').value;else if(days.length>1)$('date').value=days[1];subjects();if(l)$('subject').value=l.i;fill();$('editor').showModal()}
  $('date').onchange=subjects;$('subject').onchange=fill;$('add').onclick=()=>open();$('cancel').onclick=()=>$('editor').close();$('save').onclick=()=>{const l=current();if(!l)return;l.hw=$('task').value.trim();(changes[l.date]??={})[l.i]=l.hw;$('editor').close();render()};days.forEach(d=>{const o=el('option',new Date(d+'T12:00:00').toLocaleDateString('ru-RU',{weekday:'short',day:'numeric',month:'long'}));o.value=d;$('day').append(o)});if(days.length>1)$('day').selectedIndex=1;function setMode(m){mode=m;$('daynav').style.display=m==='day'?'flex':'none';$('filters').replaceChildren();[['pending','Не сделано'],['day','По дням'],['all','Все']].forEach(([v,t])=>{const b=el('button',t);b.className=v===mode?'active':'';b.onclick=()=>setMode(v);$('filters').append(b)});render()}$('day').onchange=render;$('prev').onclick=()=>{$('day').selectedIndex=Math.max(0,$('day').selectedIndex-1);render()};$('next').onclick=()=>{$('day').selectedIndex=Math.min(days.length-1,$('day').selectedIndex+1);render()};window.exportHomework=()=>({changes,done});setMode('pending');
  </script></html>`);
  await w.present(true);
  const result=await w.evaluateJavaScript('window.exportHomework()');
  if(result&&result.changes){for(const [date,day] of Object.entries(result.changes))personal[date]={...(personal[date]||{}),...day};saveJSON(homeworkPath,personal);saveJSON(donePath,result.done||{});await loadData();}
}
const RELEASE=19;
const WHATS_NEW='0.6.4 · Домашние задания\n\nЛичные задания и отметки выполнения работают с удалённым расписанием.\n\n0.5.9 · Время звонка\n\nВиджет показывает точное время начала или конца урока.\n\n0.5.8 · Large Lock Screen\n\nБолее крупный предмет, время и иконка на экране блокировки. Карточка использует больше доступного пространства, скругления сохранены.\n\n0.5.7 · Простая установка\n\nПонятный первый запуск, инструкция по добавлению виджета и короткое главное меню. Все прежние настройки доступны отдельно.\n\n0.5.6 · Lock Screen\n\nСкруглённая карточка на экране блокировки, монохромная иконка предмета, компактный текст и прозрачный внешний фон.\n\n0.5.5 · Расписание соц-эко\n\nИстория — профильная, физика — базовая. Отдельный источник расписания и обновлений.\n\n0.5.4 · Balanced Layout\n\nРовная сетка, одинаковая высота блоков, единые отступы и аккуратная нижняя строка.\n\n0.5.3 · Updates\n\nПроверка версии и установка OTA из меню приложения.\n\n0.5.2 · Readability\n\nКрупнее текст и иконки.\nВремя звонка вместо таймера, который после нуля растёт.\nКнопка обновления и адаптивная карточка следующего урока.\n\n0.5.1 · Widget Fix\n\nНомер версии на виджете и журнал рендеринга.\n\n0.5.0 · Live Schedule\n\nЖивой таймер урока и перемены\nКонец учебного дня и число оставшихся уроков\nДата и отметки замен\nРасписание текущей и следующей недели\nЦвет акцента, однотонный фон, выключатель таймера\nДиагностика OTA и кэша';
function stamp(ms){
  if(typeof ms!=='number'||!Number.isFinite(ms)||ms<=0)return 'ещё не было';
  const d=new Date(ms);
  return dateKey(d)+' '+pad(d.getHours())+':'+pad(d.getMinutes());
}
async function diagnostics(){
  const p=fm.joinPath(fm.joinPath(fm.documentsDirectory(),'RoseSchedule-social-OTA'),'state.json');
  const ota=readJSON(p,{});
  const cached=readJSON(cachePath,{});
  const render=readJSON(fm.joinPath(dir,'widget-render.json'),{});
  const validCache=cached.url===settings.url&&!!settings.url;
  const lines=[
    'Ядро: 0.6.4 (API 1)',
    'OTA: '+(ota.source?'подключено':'не настроено'),
    'Активная версия загрузчика: '+(ota.active||'встроенная'),
    'Последняя попытка проверки OTA: '+stamp(ota.checked),
    'Резервная версия: '+(ota.previous||'встроенная'),
    'Последний рендер виджета: '+stamp(render.at),
    'Версия виджета: '+(render.release||'нет данных'),
    'Результат: '+(render.error||render.status||'нет данных'),
    'Семейство: '+(render.family||'—'),
    'Расписание: '+syncStatus,
    'Последнее успешное получение JSON: '+stamp(validCache?cached.at:0),
    'Источник: '+(ota.source||settings.url||'локально')
  ];
  await info('Диагностика',lines.join('\n'));
}
async function appearance(){
  const n=await choose('Оформление','Системную тонировку и прозрачность контролирует iOS.',[
    'Цвет акцента: '+(settings.accent||'по теме'),
    'Фон: '+(settings.solid?'однотонный':'градиент')
  ]);
  if(n===0){
    const val=await input('Акцент','#RRGGBB или пусто для цвета темы',settings.accent||'');
    if(val===null)return;
    const v=val.trim();
    if(v&&!hexColor(v)){await info('Цвет','Укажи шесть шестнадцатеричных цифр после #.');return;}
    settings.accent=v;
  }else if(n===1)settings.solid=!settings.solid;
  else return;
  saveSettings();
}
function weekStart(now,offset){
  return dayAt(now,-((now.getDay()+6)%7)+7*offset);
}
async function showWeek(offset=0){
  const now=new Date(),start=weekStart(now,offset);
  const table=new UITable();table.showSeparators=true;
  const heading=new UITableRow();heading.isHeader=true;heading.addText(offset?'Следующая неделя':'Текущая неделя',dateKey(start)+' — '+dateKey(dayAt(start,6)));heading.height=58;table.addRow(heading);
  for(let i=0;i<7;i++){
    const d=dayAt(start,i), key=dateKey(d), ls=lessonsOn(d);
    const head=new UITableRow();head.isHeader=true;head.height=46;
    const canceled=HOLIDAYS.includes(key)&&!changedDay(d);
    head.addText(DAYS[d.getDay()]+' · '+pad(d.getDate())+'.'+pad(d.getMonth()+1),changedDay(d)?'Изменённое расписание':canceled?'Каникулы':ls.length?'Уроков: '+ls.length:'Выходной');
    table.addRow(head);
    if(!ls.length){const rr=new UITableRow();rr.addText(changedDay(d)?'Уроки отменены':'Нет занятий');table.addRow(rr);continue;}
    const baseline=WEEK[d.getDay()]||[];
    for(let j=0;j<TIMES.length;j++){
      const l=ls.find(x=>x.i===j);
      if(!l){
        if(changedDay(d)&&baseline[j]){
          const rr=new UITableRow();rr.addText((j+1)+'. '+baseline[j],'Отменён · '+TIMES[j][0]);table.addRow(rr);
        }
        continue;
      }
      const rr=new UITableRow();rr.height=50;
      const title=(j+1)+'. '+l.name;
      const sub=l.start+' – '+l.end+(l.changed?' · Замена':'')+(l.room?' · каб. '+l.room:'')+(l.hw?' · ДЗ':'')+(l.from<=now&&now<l.to?' · Сейчас':'');
      rr.addText(title,sub);table.addRow(rr);
    }
  }
  await table.present();
}
const OTA_DISPLAY_RELEASE='0.6.4';
async function otaRequest(url){
  const r=new Request(url);r.timeoutInterval=8;
  const body=await r.loadString();
  if(r.response&&r.response.statusCode!==200)throw Error('HTTP '+r.response.statusCode);
  return body;
}

async function gradesMenu(){
  const path=fm.joinPath(dir,'personal-grades.json');
  const data=readJSON(path,{});
  const subjects=[...new Set(Object.values(WEEK).flat().filter(x=>typeof x==='string'&&x.trim()))].sort((a,b)=>a.localeCompare(b,'ru'));
  const payload=JSON.stringify({subjects,data}).replace(/</g,'\\u003c');
  const w=new WebView();
  await w.loadHTML(`<!doctype html><html lang="ru"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><style>
  *{box-sizing:border-box}body{margin:0;padding:72px 18px 48px;background:#f8edf1;color:#35242c;font:16px -apple-system,sans-serif}h1{font-size:32px;margin:0 0 16px}h2{font-size:16px;margin:0 0 12px}section{background:#fff8fa;border-radius:22px;padding:18px;margin:14px 0}button,select{font:inherit;border:0;border-radius:12px;padding:12px;background:#ead5df;color:#75465b}select{width:100%;margin-bottom:8px}button.active{background:#a46e80;color:white} .row{display:flex;gap:8px;flex-wrap:wrap}.row button{flex:1}#avg{font-size:52px;font-weight:700;letter-spacing:-2px}small{color:#95677b}table{width:100%;text-align:center;border-collapse:collapse;font-variant-numeric:tabular-nums}td,th{padding:9px 2px;border-bottom:1px solid #efdee5}#marks button{flex:0 0 auto}#add button{font-size:25px;font-weight:700}
  </style><h1>Оценки</h1><div class="row" style="margin-bottom:14px"><button id="quick" class="active">Калькулятор</button><button id="personal">Мои предметы</button></div><div id="subjectPanel" hidden><select id="subject" aria-label="Предмет"></select><div class="row" id="overview"></div></div><section><small>Средневзвешенный балл</small><div id="avg">—</div><small id="count"></small></section><section><h2>Добавить оценку</h2><div class="row" id="weights"></div><div class="row" id="add" style="margin-top:10px"></div></section><section><h2>Мои оценки</h2><div class="row" id="marks"></div><small>Нажми на оценку, чтобы удалить её.</small></section><section><h2>Цель на четверть</h2><div class="row" id="targets"></div><p id="need"></p><small>Пороги: 2,50 / 3,50 / 4,50. Итог зависит от правил школы.</small></section><section><h2>Прогноз следующей оценки</h2><table id="forecast"></table></section><small>Оценки сохраняются на устройстве после закрытия окна.</small><script>
  const initial=${payload}, data=initial.data, $=id=>document.getElementById(id);let weight=1,target=4,mode='quick';
  const subjects=[...new Set([...initial.subjects,...Object.keys(data).filter(s=>s!=='Без предмета')])];
  subjects.forEach(s=>{const o=document.createElement('option');o.value=s;o.textContent=s;$('subject').append(o)});
  function marks(){const s=mode==='quick'?'Без предмета':$('subject').value;if(!Object.prototype.hasOwnProperty.call(data,s)||!Array.isArray(data[s]))Object.defineProperty(data,s,{value:[],writable:true,enumerable:true,configurable:true});return data[s]}
  function button(parent,label,fn,active){const b=document.createElement('button');b.textContent=label;if(active)b.className='active';b.onclick=fn;$(parent).append(b)}
  function render(){const a=marks(),sum=a.reduce((s,g)=>s+g.n*g.w,0),total=a.reduce((s,g)=>s+g.w,0);$('avg').textContent=total?(sum/total).toFixed(2):'—';$('count').textContent='Оценок: '+a.length+' · Вес: '+total;
  ['weights','add','marks','targets'].forEach(id=>$(id).replaceChildren());
  [1,3,5].forEach(w=>button('weights',w===1?'Стандарт':'×'+w,()=>{weight=w;render()},weight===w));
  [2,3,4,5].forEach(n=>button('add',n,()=>{a.push({n,w:weight});render()}));
  a.forEach((g,i)=>button('marks',g.n+' ×'+g.w+' · ×',()=>{a.splice(i,1);render()}));
  [3,4,5].forEach(n=>button('targets',n,()=>{target=n;render()},target===n));
  const goal=target-.5;$('need').textContent=!total?'Добавь оценки':sum>=goal*total?'Целевой балл достигнут':'Нужно пятёрок: '+[1,3,5].map(w=>'×'+w+': '+Math.ceil((goal*total-sum)/((5-goal)*w))).join(' · ');
  $('forecast').innerHTML='<tr><th>Оценка</th><th>×1</th><th>×3</th><th>×5</th></tr>'+[2,3,4,5].map(n=>'<tr><th>'+n+'</th>'+[1,3,5].map(w=>'<td>'+((sum+n*w)/(total+w)).toFixed(2)+'</td>').join('')+'</tr>').join('');
  if(mode==='personal'){$('overview').replaceChildren();subjects.forEach(s=>{const a=data[s];if(!Array.isArray(a)||!a.length)return;const total=a.reduce((v,g)=>v+g.w,0);if(total)button('overview',s+' · '+(a.reduce((v,g)=>v+g.n*g.w,0)/total).toFixed(2),()=>{$('subject').value=s;render()},s===$('subject').value)})}
  }function setMode(m){mode=m;$('subjectPanel').hidden=m==='quick';$('quick').classList.toggle('active',m==='quick');$('personal').classList.toggle('active',m==='personal');render()}$('quick').onclick=()=>setMode('quick');$('personal').onclick=()=>setMode('personal');$('subject').onchange=render;window.exportGrades=()=>data;setMode('quick');
  </script></html>`);
  await w.present();
  const result=await w.evaluateJavaScript('window.exportGrades()');
  if(result&&typeof result==='object'&&!Array.isArray(result))saveJSON(path,result);
}

async function checkVersionInMenu(){
  const root=fm.joinPath(fm.documentsDirectory(),'RoseSchedule-social-OTA');
  const statePath=fm.joinPath(root,'state.json');
  const s=readJSON(statePath,{});
  const source=s.source;
  if(typeof source!=='string'||!/^https:\/\/raw\.githubusercontent\.com\/[A-Za-z0-9_.-]+\/[A-Za-z0-9_.-]+\/[A-Za-z0-9_.\/-]+\/manifest\.json$/.test(source)||source.includes('/../')||source.includes('/./')){
    await info('Автообновления отключены','Установленная версия: '+OTA_DISPLAY_RELEASE+'\nПодключи доверенный источник через меню загрузчика.');
    return false;
  }
  const manifest=JSON.parse(await otaRequest(source+'?t='+Date.now()));
  if(!manifest||manifest.api!==1||!Number.isSafeInteger(manifest.version)||manifest.version<1||manifest.version>1000000)throw Error('Некорректный манифест OTA');
  const available=typeof manifest.release==='string'&&/^\d+\.\d+\.\d+$/.test(manifest.release)?manifest.release:'сборка '+manifest.version;
  const details='Установлено: '+OTA_DISPLAY_RELEASE+'\nДоступно: '+available;
  if(manifest.version<=RELEASE){
    await info('У тебя актуальная версия',details);
    return false;
  }
  if(await choose('Доступно обновление',details,['Скачать и установить'])!==0)return false;
  const fresh=readJSON(statePath,{});
  if(fresh.source!==source)throw Error('Источник изменился. Повтори проверку.');
  if(Number.isSafeInteger(fresh.active)&&fresh.active>manifest.version)throw Error('Уже сохранена более новая версия.');
  const path=fm.joinPath(root,'core-'+manifest.version+'.js');
  const verify=()=>{
    const mod=importModule(path);
    if(!mod||mod.api!==1||mod.version!==manifest.version||typeof mod.run!=='function')throw Error('Несовместимый модуль');
  };
  if(fresh.active===manifest.version&&fm.fileExists(path)){
    verify();
  }else{
    const code=await otaRequest(source.slice(0,-'manifest.json'.length)+'RoseSchedule-core.js?v='+manifest.version+'&t='+Date.now());
    if(typeof code!=='string'||code.length<100||code.length>400000)throw Error('Некорректный размер обновления');
    const before=readJSON(statePath,{});
    if(before.source!==source||(Number.isSafeInteger(before.active)&&before.active>manifest.version))throw Error('Настройки OTA изменились. Повтори проверку.');
    const existed=fm.fileExists(path);
    const old=existed?fm.readString(path):null;
    try{
      fm.writeString(path,code);
      verify();
      const previous=Number.isSafeInteger(before.active)&&before.active>0&&before.active<manifest.version?before.active:(Number.isSafeInteger(before.previous)&&before.previous<manifest.version?before.previous:0);
      saveJSON(statePath,{...before,active:manifest.version,previous,checked:Date.now()});
    }catch(e){
      try{if(existed&&typeof old==='string')fm.writeString(path,old);else if(fm.fileExists(path))fm.remove(path);}catch(ignore){}
      throw e;
    }
  }
  await info('Обновление установлено','Версия '+available+' сохранена. Запусти Rose Schedule ещё раз, чтобы открыть новую версию. Виджет подхватит её при следующем запуске iOS.');
  return true;
}

async function installationGuide(){
  while(true){
    const n=await choose('Виджет готов к установке',
      '1. Выйди на домашний экран iPhone.\n2. Зажми пустое место → «Изменить» → «Добавить виджет» (или +).\n3. Найди Scriptable и добавь средний виджет.\n4. Зажми его → «Изменить виджет» → Script → выбери «'+Script.name()+'».\n\nГотово! Расписание обновляется автоматически.',
      ['Посмотреть виджет','Понятно, добавить на экран']);
    if(n===0){await buildWidget(new Date(),'medium').presentMedium();continue;}
    if(n===1){settings.onboardingDone=true;settings.seenRelease=RELEASE;saveSettings();}
    return;
  }
}
async function menu(){
  while(true){
    const n=await choose("Rose Schedule · Соц-эко",'Версия '+OTA_DISPLAY_RELEASE,['Настройки','Домашние задания','Калькулятор оценок']);
    if(n<0)return;
    try{
      if(n===0){await advancedMenu();return;}
      if(n===1)await homeworkMenu();
      if(n===2)await gradesMenu();
    }catch(e){await info('Ошибка',String(e));}
  }
}

async function advancedMenu(){
  while(true){
    const n=await choose('Rose Schedule · Соц-эко 0.6.4',syncStatus,['Предпросмотр','Тема: '+settings.theme,'Ссылка на расписание','Обновить расписание','Редактор недели','Замены и каникулы','Домашние задания',settings.alerts?'Отключить уведомления':'Включить уведомления за 5 минут','Экспорт JSON','Расписание недели','Оформление','Что нового','Диагностика OTA','Проверить обновления версии','Как добавить виджет','Изменить источник OTA']);
    if(n<0)return;
    try{
      if(n===0){const f=await choose('Предпросмотр','Размер виджета',['Medium','Small','Large','Экран блокировки']);const family=['medium','small','large','accessoryRectangular'][f];if(!family)continue;const w=buildWidget(new Date(),family);if(f===0)await w.presentMedium();else if(f===1)await w.presentSmall();else if(f===2)await w.presentLarge();else await w.presentAccessoryRectangular();}
      if(n===1){const keys=Object.keys(themes);const i=await choose('Цветовая тема','',keys);if(i>=0){settings.theme=keys[i];PALETTE=themes[keys[i]];saveSettings();}}
      if(n===2 && options.dataURL){await info('Общий источник','Расписание обновляется автоматически из общего репозитория. Чтобы сменить источник, открой загрузчик.');continue;}
      if(n===2){const u=await input('Ссылка на JSON','HTTPS Raw URL. Пустое поле отключает синхронизацию.',settings.url);if(u!==null){if(u.trim()&&!/^https:\/\//i.test(u.trim()))throw Error('Требуется HTTPS-ссылка');settings.url=u.trim();saveSettings();await loadData(true);if(settings.alerts)await planAlerts();await info('Синхронизация',syncStatus);}}
      if(n===3){await loadData(true);if(settings.alerts)await planAlerts();await info('Синхронизация',syncStatus);}
      if(n===4)await editDay();if(n===5)await editOverride();if(n===6)await homeworkMenu();
      if(n===7){settings.alerts=!settings.alerts;saveSettings();const count=await planAlerts();await info('Уведомления',settings.alerts?`Запланировано: ${count}. Виджет попытается автоматически продлевать уведомления.`:'Отключены');}
      if(n===8){Pasteboard.copyString(JSON.stringify({times:TIMES,week:WEEK,rooms:ROOMS,overrides:OVERRIDES,homework:HOMEWORK,holidays:HOLIDAYS},null,2));await info('JSON','Скопирован в буфер обмена.');}
      if(n===9){const week=await choose('Расписание','',['Текущая неделя','Следующая неделя']);if(week>=0)await showWeek(week);}
      if(n===10)await appearance();
      if(n===11)await info('Что нового',WHATS_NEW);
      if(n===12)await diagnostics();
      if(n===13&&await checkVersionInMenu())return;
      if(n===14)await installationGuide();
      if(n===15){if(typeof options.configure==='function'){await options.configure();return;}await info('Источник OTA','Для изменения источника открой меню старого загрузчика или обнови установщик.');}
    }catch(e){await info('Ошибка',String(e));}
  }
}
await loadData(!config.runsInWidget);
if(config.runsInWidget){
  const family=config.widgetFamily||'medium';
  const renderPath=fm.joinPath(dir,'widget-render.json');
  try {
    Script.setWidget(buildWidget(new Date(),family));
    try{saveJSON(renderPath,{at:Date.now(),release:'0.6.4',family,status:'Передан iOS'});}catch(e){}
  }catch(e){
    try{saveJSON(renderPath,{at:Date.now(),release:'0.6.4',family,error:String(e).slice(0,300)});}catch(ignore){}
    throw e;
  }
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
}else {
  const query=typeof args!=='undefined'?(args.queryParameters||{}):{};
  if(query.view==='refresh'){
    const family=['small','medium','large'].includes(query.family)?query.family:'medium';
    const w=buildWidget(new Date(),family);w.refreshAfterDate=new Date();
    Script.setWidget(w);
    if(family==='small')await w.presentSmall();else if(family==='large')await w.presentLarge();else await w.presentMedium();
  }else if(query.view==='week')await showWeek(0);
  else {
    if(settings.seenRelease&&settings.seenRelease!==RELEASE){settings.seenRelease=RELEASE;saveSettings();}
    await menu();
  }
}

}

try { await launch(); } finally { Script.complete(); }
