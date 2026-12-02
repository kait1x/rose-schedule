// Source-independent parser: only explicit evidence, no URL/network or document access.
const tidy = s => typeof s === 'string' ? s.replace(/\r\n?/g, '\n').replace(/[\u00a0\u202f]/g, ' ').trim() : '';
function unique(values, limit, normalize = tidy) {
  const clean = new Set();
  for (const value of values ?? []) {
    const s = normalize(value);
    if (s && s.length <= limit && !/[\x00-\x08\x0b\x0c\x0e-\x1f\x7f]/.test(s)) clean.add(s);
  }
  return clean;
}
function actualDay(year,month,day) {
  if(year<2000 || year>2099 || month<1 || month>12 || day<1 || day>31) return '';
  const d = new Date(Date.UTC(year,month-1,day));
  return d.getUTCMonth() === month-1 && d.getUTCDate() === day ? d.toISOString().slice(0,10) : '';
}
const months=['января','февраля','марта','апреля','мая','июня','июля','августа','сентября','октября','ноября','декабря'];
function date(text) {
  text=tidy(text);
  let t=text.match(/^(20\d\d)-(\d\d)-(\d\d)$/);
  if(t)return actualDay(+t[1],+t[2],+t[3]);
  t=text.match(/^(\d{1,2})\.(\d{1,2})\.(20\d\d)$/);
  if(t)return actualDay(+t[3],+t[2],+t[1]);
  t=text.match(/^(\d{1,2})\s+([а-яё]+)\s+(20\d\d)(?:\s*г\.?)?$/iu);
  return t?actualDay(+t[3],months.indexOf(t[2].toLowerCase())+1,+t[1]):'';
}
function explicit(values,limit,normalize){
  // If two explicit fields disagree, keep the target field empty. Invalid evidence is not silently discarded
  // if another field happens to be parseable.
  const seen = new Set((values??[]).map(tidy).filter(Boolean));
  if(!seen.size)return '';
  const normalized=unique(seen,limit,normalize);
  return normalized.size===1&&[...seen].every(s=>normalize(s)===[...normalized][0])?[...normalized][0]:'';
}
export function parseAssignmentEvidence(evidence) {
  if(!evidence)return null;
  const selection=unique([evidence.selection],3000);
  if(selection.size)return {body:[...selection][0],subject:'',due:'',method:'selection'};
  const cards=(evidence.cards??[]).filter(c=>tidy(c.body));
  const bodies=unique(cards.map(x=>x.body),3000);
  if(bodies.size!==1 || cards.some(c=>!bodies.has(tidy(c.body))))return null;
  const body=[...bodies][0];
  const subject=explicit(cards.flatMap(c=>c.subjects??[]),90,s=>tidy(s).replace(/[\t ]+/g,' '));
  const due=explicit(cards.flatMap(c=>c.deadlines??[]),10,date);
  return {body,subject:subject.includes('\n')?'':subject,due,method:'label'};
}
