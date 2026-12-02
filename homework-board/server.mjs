import http from 'node:http';
import { readFile } from 'node:fs/promises';
import { resolve } from 'node:path';
import { pathToFileURL } from 'node:url';
import { openStore, Problem } from './store.mjs';
import { addDays, boardPage, deletePage, editPage, errorPage, isDay, loginPage, style, today } from './views.mjs';

// Fixed paths only: no user-provided filenames or access to the board database.
const studyPetAssets = new Map([
  ['/study-pet/', ['index.html', 'text/html; charset=utf-8']],
  ['/study-pet/styles.css', ['styles.css', 'text/css; charset=utf-8']],
  ['/study-pet/pet-state.mjs', ['pet-state.mjs', 'text/javascript; charset=utf-8']],
  ['/study-pet/pet.mjs', ['pet.mjs', 'text/javascript; charset=utf-8']],
  ['/study-pet/rosie.svg', ['rosie.svg', 'image/svg+xml; charset=utf-8']],
]);

export function checkOrigin(raw){
  const u=new URL(raw);
  if(u.href!==u.origin+'/' || !(u.protocol==='https:' || (u.protocol==='http:'&&['127.0.0.1','localhost','[::1]'].includes(u.hostname))))
    throw new Error('Для публикации нужен HTTPS origin без пути; HTTP разрешён только на localhost.');
  return u;
}
async function formData(req){
  if((req.headers['content-type']||'').split(';')[0]!=='application/x-www-form-urlencoded')throw new Problem(415,'Неподдерживаемый тип формы.');
  const cap=40*1024;if(Number(req.headers['content-length']||0)>cap)throw new Problem(413,'Текст слишком большой.');
  const chunks=[];let total=0;for await(const chunk of req){total+=chunk.length;if(total>cap)throw new Problem(413,'Текст слишком большой.');chunks.push(chunk);}
  const form=new URLSearchParams(Buffer.concat(chunks).toString('utf8')), obj=Object.create(null);
  for(const [k,v] of form){if(Object.hasOwn(obj,k)) throw new Problem(400,'Недопустимая форма.');obj[k]=v;}
  return obj;
}
export function makeServer({store,origin}){
  const cfg=checkOrigin(origin), secure=cfg.protocol==='https:', key=secure?'__Host-rose_sid':'rose_local_sid';
  const cookie=(v,age)=>`${key}=${v}; Max-Age=${age}; Path=/; HttpOnly; SameSite=Lax${secure?'; Secure':''}`;
  // Loopback reverse proxy only; no client-supplied forwarding headers are trusted.
  // Shared attempt budget is for failed joins only; successful classroom onboarding does not consume it.
  let failures=0, windowStart=Date.now();
  function joinAllowed(){if(Date.now()-windowStart>=60_000){windowStart=Date.now();failures=0;}if(failures>=80)throw new Problem(429,'Слишком много попыток. Попробуй через минуту.');}
  const server=http.createServer(async(req,res)=>{
    const send=(status,body,type='text/html; charset=utf-8')=>{res.writeHead(status,{'Content-Type':type});res.end(body);};
    const back=(location='/')=>{res.writeHead(303,{'Location':location});res.end();};
    res.setHeader('Cache-Control','private, no-store');res.setHeader('Vary','Cookie');res.setHeader('X-Robots-Tag','noindex, nofollow');
    res.setHeader('X-Content-Type-Options','nosniff');res.setHeader('Referrer-Policy','same-origin');res.setHeader('X-Frame-Options','DENY');
    res.setHeader('Content-Security-Policy',"default-src 'none'; style-src 'self'; form-action 'self'; base-uri 'none'; frame-ancestors 'none'");
    if(secure)res.setHeader('Strict-Transport-Security','max-age=31536000');
    try{
      if(req.headers.host!==cfg.host)throw new Problem(400,'Неверный адрес доски.');
      const u=new URL(req.url,cfg.origin),p=u.pathname;
      if(u.origin!==cfg.origin)throw new Problem(400,'Неверный адрес доски.');
      if(req.method!=='GET'&&req.method!=='POST')throw new Problem(405,'Метод недоступен.');
      if(req.method==='GET' && p==='/study-pet')return back('/study-pet/');
      if(req.method==='GET' && studyPetAssets.has(p)){
        const [file,type]=studyPetAssets.get(p);
        res.setHeader('Content-Security-Policy',"default-src 'none'; script-src 'self'; style-src 'self'; img-src 'self' data:; connect-src 'none'; form-action 'none'; base-uri 'none'; frame-ancestors 'none'");
        try{return send(200,await readFile(new URL('../study-pet/'+file,import.meta.url)),type);}
        catch(e){if(e.code!=='ENOENT')throw e; throw new Problem(404,'Питомец пока недоступен.');}
      }
      if(p==='/board.css'&&req.method==='GET')return send(200,style,'text/css; charset=utf-8');
      if(p==='/robots.txt'&&req.method==='GET')return send(200,'User-agent: *\nDisallow: /\n','text/plain; charset=utf-8');
      const session=(req.headers.cookie||'').split(';').map(x=>x.trim()).find(x=>x.startsWith(key+'='))?.slice(key.length+1);
      let m=store.lookup(session);
      if(req.method==='POST'){
        if(req.headers.origin!==cfg.origin)throw new Problem(403,'Открой форму с адреса доски.');
        if(p==='/join'){
          joinAllowed();const d=await formData(req);let next;try{next=store.redeem(d.code);}catch(e){if(e.status===403)failures++;throw e;}
          if(m)store.logout(session);
          res.setHeader('Set-Cookie',cookie(next,30*86400));return back();
        }
        if(!m)throw new Problem(401,'Для этого действия нужен вход.');
        const d=await formData(req);m=store.lookup(session);if(!m)throw new Problem(401,'Сессия завершена. Войди снова.');
        if(d.csrf!==m.csrf)throw new Problem(403,'Обнови страницу перед сохранением.');
        if(p==='/logout'){store.logout(session);res.setHeader('Set-Cookie',cookie('',0));return back();}
        if(p==='/post'){store.create(d,m);return back('/?from='+d.due);}
        const match=/^\/post\/([1-9]\d{0,14})\/(edit|delete)$/.exec(p);
        if(match){const id=Number(match[1]);if(match[2]==='edit'){store.update(id,d,m);return back('/?from='+d.due);}
          store.remove(id,m,d.rev);return back();}
        throw new Problem(404,'Страница не найдена.');
      }
      if(p==='/'){
        if(!m)return send(200,loginPage());
        const from=u.searchParams.get('from')||today();if(!isDay(from))throw new Problem(400,'Неверная дата.');
        return send(200,boardPage(m,store.list(m,from,addDays(from,6)),from,store.editable));
      }
      if(!m)throw new Problem(401,'Нужен вход по приглашению.');
      const match=/^\/post\/([1-9]\d{0,14})\/(edit|delete)$/.exec(p);
      if(match){
        const post=store.get(Number(match[1]),m);
        if(!post)throw new Problem(404,'Запись не найдена.');
        if(!store.editable(post,m))throw new Problem(403,'Нельзя менять чужую запись.');
        return send(200,match[2]==='edit'?editPage(m,post):deletePage(m,post));
      }
      throw new Problem(404,'Страница не найдена.');
    }catch(e){if(!res.headersSent&&!res.destroyed)send(e instanceof Problem?e.status:500,errorPage(e instanceof Problem?e.message:'Не удалось обработать запрос. Попробуй позже.'));}
  });
  server.headersTimeout=12000;server.requestTimeout=15000;return server;
}
if(process.argv[1] && import.meta.url===pathToFileURL(resolve(process.argv[1])).href){
  process.umask(0o077);
  const port=Number(process.env.PORT||8787), origin=process.env.ROSE_BOARD_ORIGIN||'http://127.0.0.1:'+port;
  checkOrigin(origin);const store=openStore(), server=makeServer({store,origin});
  server.listen(port,'127.0.0.1',()=>console.log('Rose Homework listening on loopback; browser URL: '+origin));
  for(const sig of ['SIGINT','SIGTERM'])process.once(sig,()=>server.close(()=>{store.close();process.exit(0);}));
}
