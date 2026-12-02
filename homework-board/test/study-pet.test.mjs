import { test } from 'node:test';
import assert from 'node:assert/strict';
import { createServer } from 'node:net';
import { makeServer } from '../server.mjs';
import { openStore } from '../store.mjs';

async function temporaryPort(){
  const probe=createServer();
  await new Promise(resolve=>probe.listen(0,'127.0.0.1',resolve));
  const port=probe.address().port;
  await new Promise(resolve=>probe.close(resolve));
  return port;
}

test('study pet is static and isolated from authenticated homework',async t=>{
  const port=await temporaryPort();
  const origin='http://127.0.0.1:'+port, store=openStore(':memory:');
  const server=makeServer({store,origin});
  await new Promise(resolve=>server.listen(port,'127.0.0.1',resolve));
  t.after(async()=>{await new Promise(resolve=>server.close(resolve));store.close();});
  const get=(path,options)=>fetch(origin+path,options);
  const redirect=await get('/study-pet',{redirect:'manual'});
  assert.equal(redirect.status,303);
  assert.equal(redirect.headers.get('Location'),'/study-pet/');
  const page=await get('/study-pet/');
  assert.equal(page.status,200);
  assert.match(page.headers.get('Content-Security-Policy'),/connect-src 'none'/);
  assert.equal(page.headers.get('Set-Cookie'),null);
  assert.match(await page.text(),/Rose/i);
  for(const [name,type] of [
    ['styles.css','text/css'],
    ['pet-state.mjs','text/javascript'],
    ['pet.mjs','text/javascript'],
    ['rosie.svg','image/svg+xml'],
  ]){
    const asset=await get('/study-pet/'+name);
    assert.equal(asset.status,200,name);
    assert.ok(asset.headers.get('Content-Type').startsWith(type),name);
    await asset.arrayBuffer();
  }
  assert.notEqual((await get('/study-pet/pet-state.test.mjs')).status,200);
  const board=await get('/');
  assert.equal(board.status,200);
  assert.match(await board.text(),/Вход по приглашению/);
});
