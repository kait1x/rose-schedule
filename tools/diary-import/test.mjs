import {test} from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import {boardOrigin,fillRoseDraft} from './transfer.mjs';
import {collectAssignmentEvidence} from './collector.mjs';
import {parseAssignmentEvidence} from './parser.mjs';
import {fixtureDOM} from './fixture-dom.mjs';

test('only a clean HTTPS Rose origin may receive a draft',()=>{
  assert.equal(boardOrigin(' https://rose.example:443/ '),'https://rose.example');
  for (const invalid of ['http://rose.example','https://rose.example/invite','https://rose.example/?key=1','https://rose.example/#text','https://user@rose.example/','https://esia.gosuslugi.ru','https://www.gosuslugi.ru','https://esia.gosuslugi.ru.']) assert.equal(boardOrigin(invalid),null);
});
const fixture=name=>readFileSync(new URL('./fixtures/'+name+'.html',import.meta.url),'utf8');
// Mimic Chrome's function serialization: no references outside the collector survive.
const injection = Function(`return (${collectAssignmentEvidence.toString()})()`);
function load(html, url='https://www.gosuslugi.ru/school/homework/demo') {
  const {doc,style}=fixtureDOM(html);
  globalThis.location=new URL(url);
  globalThis.window={getSelection:()=>null,getComputedStyle: style};
  globalThis.document=doc;
  return doc;
}
const parse=()=>parseAssignmentEvidence(injection());
test('parse visible definition-list assignment, subject, and specifically labeled deadline',()=>{
  load(fixture('homework'));
  assert.deepEqual(parse(),{body:'Учебник: § 7, № 12 и 13.\nЗаписать решение\nв тетрадь.',subject:'Алгебра',due:'2026-12-08',method:'label'});
});
test('ignore profile containers, sibling metadata and calendar date; preserve explicit inline body',()=>{
  load(fixture('alternatives'));
  assert.deepEqual(parse(),{body:'Решить № 65 и 66.',subject:'Физика',due:'',method:'label'});
});
test('ambiguity, hidden assignment, unrelated paths, and no explicitly labeled body',()=>{
  load(fixture('two-cards'));
  assert.equal(parse(),null);
  for(const url of ['https://www.gosuslugi.ru/school/homework','https://esia.gosuslugi.ru/school/homework/demo','https://rose.example/school/homework/demo']){
    load(fixture('homework'),url);
    assert.equal(parse(),null);
  }
  load('<main><h4>Домашнее задание</h4><div>Группа: физмат</div></main>');
  assert.equal(parse(),null);
  load('<main><h4>Домашнее задание</h4><p>3 декабря 2026 г.</p></main>');
  assert.equal(parse(),null);
  load('<main><h4>Текст задания</h4><p>Задача 4.</p><section><p>Предмет: Физика</p></section><p>Выполнить к 9 декабря 2026 г.</p></main>');
  assert.deepEqual(parse(),{body:'Задача 4.',subject:'',due:'2026-12-09',method:'label'});
});
test('selection relies on one visible range, copies body alone and blocks selections across controls',()=>{
  const doc=load(fixture('homework')), anchor=doc.querySelector('dd');
  const range={startContainer:{parentElement:anchor},endContainer:{parentElement:anchor},intersectsNode:()=>false};
  window.getSelection=()=>({rangeCount:1,isCollapsed:false,getRangeAt:()=>range,toString:()=> 'Задача 3'});
  assert.deepEqual(parse(),{body:'Задача 3',subject:'',due:'',method:'selection'});
  range.intersectsNode=n=>n.tagName==='A';
  assert.equal(parse().method,'label');
});
test('parser keeps ambiguous or incomplete due dates and conflicting subjects empty',()=>{
  const parseWith=(subjects,deadlines)=>parseAssignmentEvidence({cards:[{body:'Номер 3',subjects,deadlines}]});
  assert.equal(parseWith(['Алгебра','  Алгебра '],['2028-02-29','29 февраля 2028 г.']).due,'2028-02-29');
  assert.equal(parseWith(['Геометрия','Алгебра'],['04.12.2026']).subject,'');
  assert.equal(parseWith([],['04.12.2026']).due,'2026-12-04');
  for(const invalid of ['2 декабря','завтра','2026-02-29','2026-12-02 — 2026-12-03','2/12/26','2026-04-31','2026-12-02T00:00:00Z'])
    assert.equal(parseWith([],['2026-12-02',invalid]).due,'');
  assert.equal(parseWith([],['2026-12-02','2026-12-03']).due,'');
});
test('fill only an empty verified Rose form and never submit it',()=>{
  globalThis.location={origin:'https://rose.example',pathname:'/'};
  let focused=false;
  const fields={body:{value:'',focus(){focused=true;}},subject:{value:''},due:{value:'2026-12-02'},source:{value:'lesson'},csrf:{value:'x'}};
  const details={open:false};
  const form={elements:{namedItem:n=>fields[n]},closest:()=>details,submit(){throw Error('must never submit');}};
  globalThis.document={querySelector:()=>form};
  const draft={body:'Задача 3',subject:'Алгебра',due:''};
  assert.equal(fillRoseDraft('https://other.example',draft),'wrong_origin');
  assert.equal(fillRoseDraft('https://rose.example',draft),'filled');
  assert.deepEqual([fields.body.value,fields.subject.value,fields.due.value,fields.source.value,details.open,focused],['Задача 3','Алгебра','','diary',true,true]);
  assert.equal(fillRoseDraft('https://rose.example',draft),'existing_draft');
});
