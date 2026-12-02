import { test } from 'node:test';
import assert from 'node:assert/strict';
import { request } from 'node:http';
import { once } from 'node:events';
import { mkdtempSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { openStore } from '../store.mjs';
import { checkOrigin, makeServer } from '../server.mjs';

const origin='https://homework.example.test',host=new URL(origin).host;
const basePost={due:'2026-12-03',subject:'Физика',body:'Задачи 2 & 3.\nОбъяснить решение.',audience:'fizmat',source:'diary'};
async function fixture(t){
  const store=openStore(':memory:'),server=makeServer({store,origin});
  server.listen(0,'127.0.0.1');await once(server,'listening');
  t.after(async()=>{await new Promise(r=>server.close(r));store.close();});
  const base='http://127.0.0.1:'+server.address().port;
  const call=(path,{data,cookie,originHeader=origin}={})=>new Promise((resolve,reject)=>{
    const req=request(base+path,{method:data?'POST':'GET',headers:{host,...(cookie?{cookie}:{}),...(data?{'content-type':'application/x-www-form-urlencoded',...(originHeader?{origin:originHeader}:{})}:{})}},res=>{
      const chunks=[];res.on('data',c=>chunks.push(c));res.on('error',reject);res.on('end',()=>resolve({status:res.statusCode,text:async()=>Buffer.concat(chunks).toString(),headers:{get:k=>[].concat(res.headers[k]??[]).join(',')}}));
    });req.on('error',reject);req.end(data?new URLSearchParams(data).toString():undefined);
  });
  const sign=async(profile,role='student')=>{
    const {id,code}=store.addMember('Тест '+profile,profile,role);
    const res=await call('/join',{data:{code}});assert.equal(res.status,303);
    const set=res.headers.get('set-cookie');assert.match(set,/Secure/);assert.match(set,/HttpOnly/);
    const cookie=set.split(';')[0], member=store.lookup(cookie.split('=')[1]);assert.equal(member.id,id);
    return {cookie,member,code,id,csrf:member.csrf};
  };
  return {store,call,sign};
}
test('consent boundary: login page, one-use invitation, logout and account revocation',async t=>{
  const {call,sign,store}=await fixture(t);assert.match(await(await call('/')).text(),/Вход по приглашению/);
  const a=await sign('fizmat');assert.equal((await call('/join',{data:{code:a.code}})).status,403);
  const next=store.reissue(a.id), b=await call('/join',{data:{code:next.code}});assert.equal(b.status,303);
  const c=b.headers.get('set-cookie').split(';')[0];
  assert.equal((await call('/logout',{data:{csrf:a.csrf},cookie:a.cookie})).status,303);
  assert.match(await(await call('/',{cookie:a.cookie})).text(),/Вход по приглашению/);
  const unused=store.reissue(a.id);store.revoke(a.id);
  assert.equal((await call('/join',{data:{code:unused.code}})).status,403);
  assert.match(await(await call('/',{cookie:c})).text(),/Вход по приглашению/);
});
test('two profiles see common plus own, member edits own, moderator acts only within group',async t=>{
  const {call,sign}=await fixture(t),a=await sign('fizmat'),b=await sign('soceco'),peer=await sign('fizmat'),mod=await sign('fizmat','moderator');
  const post=(path,who,d)=>call(path,{cookie:who.cookie,data:{...d,csrf:who.csrf}});
  assert.equal((await post('/post',a,basePost)).status,303);
  assert.equal((await post('/post',a,{...basePost,audience:'common',subject:'Алгебра'})).status,303);
  assert.equal((await post('/post',b,{...basePost,audience:'soceco',subject:'История'})).status,303);
  const list=async who=>(await call('/?from=2026-12-03',{cookie:who.cookie})).text();
  const one=await list(a),two=await list(b);
  assert.match(one,/<h2>Физика<\/h2>/);assert.match(one,/<h2>Алгебра<\/h2>/);assert.doesNotMatch(one,/<h2>История<\/h2>/);
  assert.match(two,/<h2>История<\/h2>/);assert.match(two,/<h2>Алгебра<\/h2>/);assert.doesNotMatch(two,/<h2>Физика<\/h2>/);assert.match(one,/Задачи 2 &amp; 3/);
  assert.equal((await post('/post',b,basePost)).status,400);
  assert.equal((await post('/post',a,{...basePost,audience:'common',subject:'Физика (профиль)'})).status,400);
  assert.equal((await post('/post',a,{...basePost,subject:'История (профиль)'})).status,400);
  assert.equal((await post('/post',b,{...basePost,audience:'soceco',subject:'История (профиль)'})).status,303);
  assert.equal((await call('/post/1/edit',{cookie:b.cookie})).status,404);
  assert.equal((await post('/post/1/edit',peer,{...basePost,rev:'1'})).status,403);
  assert.equal((await post('/post/1/edit',a,{...basePost,rev:'1'})).status,303);
  assert.equal((await post('/post/1/edit',a,{...basePost,rev:'1'})).status,409);
  assert.equal((await post('/post/1/edit',mod,{...basePost,subject:'Алгебра',audience:'common',rev:'2'})).status,403);
  assert.equal((await post('/post/2/delete',mod,{rev:'1'})).status,403);
  assert.equal((await post('/post/1/delete',mod,{rev:'2'})).status,303);
  assert.doesNotMatch(await list(a),/<h2>Физика<\/h2>/);
});
test('forum forms require an authorized session, same origin, CSRF, valid data',async t=>{
  const {call,sign}=await fixture(t),a=await sign('fizmat');
  assert.equal((await call('/post',{data:basePost})).status,401);
  assert.equal((await call('/post',{cookie:a.cookie,data:basePost})).status,403);
  assert.equal((await call('/post',{cookie:a.cookie,data:{...basePost,csrf:a.csrf},originHeader:''})).status,403);
  for(const d of [{due:'2026-02-31'},{body:''},{subject:'x'.repeat(100)},{source:'auto-verified'}])
    assert.equal((await call('/post',{cookie:a.cookie,data:{...basePost,...d,csrf:a.csrf}})).status,400);
});
test('HTTPS required off localhost; owner can recover after process restart',()=>{
  assert.throws(()=>checkOrigin('http://board.example.test'));assert.throws(()=>checkOrigin('https://board.example.test/link?code=1'));
  assert.doesNotThrow(()=>checkOrigin('http://127.0.0.1:8787'));
  const d=mkdtempSync(join(tmpdir(),'rose-board-test-')),path=join(d,'test.sqlite');let s;
  try{s=openStore(path);const a=s.addMember('Физик','fizmat'),token=s.redeem(a.code),m=s.lookup(token);s.create(basePost,m);s.close();s=openStore(path);assert.equal(s.lookup(token).id,m.id);assert.equal(s.list(m,'2026-12-01','2026-12-10')[0].body,basePost.body);assert.equal(s.adminRemove(1),1);}finally{s?.close();rmSync(d,{recursive:true,force:true});}
});
