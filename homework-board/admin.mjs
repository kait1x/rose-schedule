import { openStore } from './store.mjs';
process.umask(0o077);
const [cmd,first,second,third] = process.argv.slice(2);
const help='invite fizmat|soceco "Псевдоним" [student|moderator] | reissue ID | revoke ID | remove-post ID';
let s;
try {
  if(!['invite','reissue','revoke','remove-post'].includes(cmd))throw new Error(help);
  if(cmd!=='invite'&&!/^[1-9]\d{0,8}$/.test(first||''))throw new Error(help);
  s=openStore();
  if(cmd==='invite' || cmd==='reissue'){
    const {id,code}=cmd==='invite'?s.addMember(second,first,third):s.reissue(Number(first));
    console.log('Участник #'+id+'. Одноразовый код на 24 часа (передайте лично):\n'+code);
  } else if(cmd==='revoke'){s.revoke(Number(first)); console.log('Доступ отозван.');}
  else {if(!s.adminRemove(Number(first)))throw new Error('Запись не найдена.'); console.log('Запись удалена.');}
}catch(e){console.error(e.message);process.exitCode=1;}finally{s?.close();}
