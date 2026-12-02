import { DatabaseSync } from 'node:sqlite';
import { createHash, randomBytes } from 'node:crypto';
import { mkdirSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { homedir } from 'node:os';

export const groups = { common: 'Весь класс', fizmat: 'Физмат', soceco: 'Соц-эко' };
export const sources = { lesson: 'Продиктовали на уроке', diary: 'Переписано из дневника' };
const validProfile = s => s === 'fizmat' || s === 'soceco';
const token = () => randomBytes(32).toString('base64url');
const digest = s => createHash('sha256').update(s).digest('hex');
const now = () => Math.floor(Date.now()/1000);
export const defaultDb = () => process.env.ROSE_BOARD_DB || join(homedir(), '.local', 'share', 'rose-homework', 'board.sqlite');
export class Problem extends Error {
  constructor(status, message){ super(message); this.status=status; }
}
const fail = (status, msg) => { throw new Problem(status,msg); };
const clean = (s,max,label) => {
  if(typeof s!=='string' || !s.trim() || s.trim().length>max || /[\x00-\x08\x0b\x0c\x0e-\x1f\x7f]/.test(s))
    fail(400, 'Проверь поле «'+label+'». Максимум символов: '+max+'.');
  return s.trim();
};
export function openStore(filename=defaultDb()){
  if(filename!==':memory:') mkdirSync(dirname(resolve(filename)), {recursive:true, mode:0o700});
  const db=new DatabaseSync(filename);
  db.exec(`PRAGMA foreign_keys=ON; PRAGMA journal_mode=WAL; PRAGMA busy_timeout=3000;
    CREATE TABLE IF NOT EXISTS member (
      id INTEGER PRIMARY KEY, alias TEXT NOT NULL, profile TEXT NOT NULL CHECK(profile IN ('fizmat','soceco')),
      role TEXT NOT NULL CHECK(role IN ('student','moderator')), active INTEGER NOT NULL DEFAULT 1
    );
    CREATE TABLE IF NOT EXISTS invite (hash TEXT PRIMARY KEY, member_id INTEGER NOT NULL UNIQUE REFERENCES member(id), expires INTEGER NOT NULL);
    CREATE TABLE IF NOT EXISTS session (hash TEXT PRIMARY KEY, member_id INTEGER NOT NULL REFERENCES member(id), csrf TEXT NOT NULL, expires INTEGER NOT NULL);
    CREATE TABLE IF NOT EXISTS post (
      id INTEGER PRIMARY KEY, member_id INTEGER NOT NULL REFERENCES member(id), audience TEXT NOT NULL CHECK(audience IN ('common','fizmat','soceco')),
      subject TEXT NOT NULL, due TEXT NOT NULL, body TEXT NOT NULL, source TEXT NOT NULL CHECK(source IN ('lesson','diary')),
      created INTEGER NOT NULL, revision INTEGER NOT NULL DEFAULT 1
    );
    CREATE INDEX IF NOT EXISTS post_audience_due ON post(audience,due);
    CREATE TABLE IF NOT EXISTS quota(member_id INTEGER PRIMARY KEY REFERENCES member(id), day INTEGER NOT NULL, count INTEGER NOT NULL);
  `);
  const query=(sql,...args)=>db.prepare(sql).get(...args);
  const run=(sql,...args)=>db.prepare(sql).run(...args);
  const tx=(fn)=>{db.exec('BEGIN IMMEDIATE'); try{const r=fn();db.exec('COMMIT');return r;}catch(e){db.exec('ROLLBACK');throw e;}};
  const memberById = id => query('SELECT * FROM member WHERE id=? AND active=1',id);
  const ensureMember=id=>memberById(id) || fail(404,'Участник не найден.');
  const newInvite=(id)=>{
    const code=token();run('INSERT OR REPLACE INTO invite(hash,member_id,expires) VALUES (?,?,?)',digest(code),id,now()+86400);
    return {id,code};
  };
  const joined = `SELECT p.*, m.alias AS author FROM post p JOIN member m ON p.member_id=m.id`;
  const editable=(p,m)=>p.member_id===m.id || (m.role==='moderator' && p.audience===m.profile);
  const readablePost=(id,m)=>query(joined+" WHERE p.id=? AND p.audience IN ('common',?)",id,m.profile);
  const mutation=(id,m,rev)=>{
    const p=readablePost(id,m) || fail(404,'Запись не найдена.');
    if(!editable(p,m))fail(403,'Нельзя менять чужую запись.');
    if(String(p.revision)!==String(rev))fail(409,'Запись уже изменилась. Открой её заново.');
    return p;
  };
  function payload(data,m){
    const {audience,source}=data;
    if(audience!=='common' && audience!==m.profile)fail(400,'Недоступная аудитория.');
    if(!Object.hasOwn(sources,source))fail(400,'Выбери источник.');
    const subject=clean(data.subject,90,'Предмет'), body=clean(data.body,3000,'Задание'), due=clean(data.due,10,'Дата');
    // These are the two Rose Schedule tracks. A generic physics/history entry stays within its author's group.
    const normalized=subject.toLocaleLowerCase('ru').replace(/ё/g,'е').replace(/\s+/g,' ').trim();
    const track=/^(физика|история)(?:\s*\(\s*(профиль|база)\s*\))?$/.exec(normalized);
    if(track){
      const expected=track[2]===undefined?m.profile:
        ((track[1]==='физика')===(track[2]==='профиль')?'fizmat':'soceco');
      if(expected!==audience)fail(400,'Для этого предмета выбери свою профильную группу, а не весь класс.');
    }
    if(!/^20\d\d-\d\d-\d\d$/.test(due) || Number.isNaN(Date.parse(due)) || new Date(due).toISOString().slice(0,10)!==due)
      fail(400,'Выбери правильную дату.');
    return {audience,source,subject,body,due};
  }
  function countWrite(m){
    const day=Math.floor(now()/86400);
    const q=query('SELECT day,count FROM quota WHERE member_id=?',m.id);
    const count=q?.day===day?q.count+1:1;
    if(count>120)fail(429,'Слишком много изменений за день. Попробуй завтра.');
    run('INSERT OR REPLACE INTO quota(member_id,day,count) VALUES (?,?,?)',m.id,day,count);
  }
  return {
    addMember(alias,profile,role='student'){
      alias=clean(alias,40,'Псевдоним');
      if(!validProfile(profile)||!['student','moderator'].includes(role))fail(400,'Недопустимый профиль или роль.');
      return tx(()=>newInvite(Number(run('INSERT INTO member(alias,profile,role) VALUES (?,?,?)',alias,profile,role).lastInsertRowid)));
    },
    reissue(id){return tx(()=>{ensureMember(id);return newInvite(id);});},
    revoke(id){return tx(()=>{ensureMember(id);run('UPDATE member SET active=0 WHERE id=?',id);
      run('DELETE FROM invite WHERE member_id=?',id);run('DELETE FROM session WHERE member_id=?',id);});},
    redeem(code){
      if(typeof code!=='string'||! /^[\w-]{43}$/.test(code))fail(403,'Код недействителен или просрочен.');
      return tx(()=>{const h=digest(code),i=query('SELECT i.member_id FROM invite i JOIN member m ON m.id=i.member_id WHERE i.hash=? AND i.expires>? AND m.active=1',h,now());
        if(!i)fail(403,'Код недействителен или просрочен.');
        run('DELETE FROM invite WHERE hash=?',h);run('DELETE FROM session WHERE expires<=?',now());
        const secret=token();run('INSERT INTO session(hash,member_id,csrf,expires) VALUES (?,?,?,?)',digest(secret),i.member_id,token(),now()+30*86400);
        return secret;});
    },
    lookup(secret){if(typeof secret!=='string'||! /^[\w-]{43}$/.test(secret))return null;
      return query('SELECT m.id,m.alias,m.profile,m.role,s.csrf FROM session s JOIN member m ON m.id=s.member_id WHERE s.hash=? AND s.expires>? AND m.active=1',digest(secret),now());},
    logout(secret){if(secret)run('DELETE FROM session WHERE hash=?',digest(secret));},
    list(m,from,to){return db.prepare(joined+" WHERE p.audience IN ('common',?) AND p.due BETWEEN ? AND ? ORDER BY p.due,p.id DESC").all(m.profile,from,to);},
    get:(id,m)=>readablePost(id,m), editable,
    create(data,m){const d=payload(data,m);return tx(()=>{countWrite(m);return Number(run('INSERT INTO post(member_id,audience,subject,due,body,source,created) VALUES (?,?,?,?,?,?,?)',m.id,d.audience,d.subject,d.due,d.body,d.source,now()).lastInsertRowid);});},
    update(id,data,m){const d=payload(data,m);return tx(()=>{const p=mutation(id,m,data.rev);if(p.member_id!==m.id && d.audience!==p.audience)fail(403,'Нельзя менять аудиторию чужой записи.');
      countWrite(m);run('UPDATE post SET audience=?,subject=?,due=?,body=?,source=?,revision=revision+1 WHERE id=?',d.audience,d.subject,d.due,d.body,d.source,id);});},
    remove(id,m,rev){return tx(()=>{mutation(id,m,rev);countWrite(m);run('DELETE FROM post WHERE id=?',id);});},
    adminRemove(id){return run('DELETE FROM post WHERE id=?',id).changes;},
    close(){db.close();}
  };
}
