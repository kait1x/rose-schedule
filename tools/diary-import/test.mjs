import {test} from 'node:test';
import assert from 'node:assert/strict';
import {boardOrigin,readAssignment,fillRoseDraft} from './transfer.mjs';

test('only a clean HTTPS Rose origin may receive a draft',()=>{
  assert.equal(boardOrigin(' https://rose.example:443/ '),'https://rose.example');
  for (const invalid of ['http://rose.example','https://rose.example/invite','https://rose.example/?key=1','https://rose.example/#text','https://user@rose.example/','https://esia.gosuslugi.ru','https://www.gosuslugi.ru']) assert.equal(boardOrigin(invalid),null);
});
const mk=(props={})=>({isConnected:true,children:[],textContent:'',getClientRects:()=>[{}],closest:()=>null,querySelector:()=>null,nextElementSibling:null,matches:()=>false,...props});
test('read assignment only on one visible card, decline ambiguous and hidden data',()=>{
  globalThis.location={origin:'https://www.gosuslugi.ru',pathname:'/school/homework/demo'};
  globalThis.window={getSelection:()=>null};
  const notVisible=mk({getClientRects:()=>[]});
  const peer=mk({textContent:'Страница 15, номер 8'});
  const label=mk({textContent:'Текст задания',nextElementSibling:peer});
  const other=mk({textContent:'Домашнее задание',nextElementSibling:mk({textContent:'Учебник и тетрадь'})});
  let labels=[label,notVisible];
  const main=mk({querySelectorAll:s=>s.startsWith('dt,')?labels:[]});
  globalThis.document={querySelectorAll:()=>[main]};
  assert.deepEqual(readAssignment(),{body:'Страница 15, номер 8',subject:'',due:'',method:'label'});
  labels.push(other);
  assert.equal(readAssignment(),null);
  window.getSelection=()=>({toString:()=> 'Задача 3',anchorNode:{parentElement:main},focusNode:{parentElement:main}});
  assert.equal(readAssignment().method,'selection');
  location.pathname='/school/homework';
  assert.equal(readAssignment(),null);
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
  assert.deepEqual([fields.body.value,fields.subject.value,fields.due.value,fields.source.value,details.open,focused],['Задача 3','Алгебра','2026-12-02','diary',true,true]);
  assert.equal(fillRoseDraft('https://rose.example',draft),'existing_draft');
});
