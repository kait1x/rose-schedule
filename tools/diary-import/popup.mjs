import {boardOrigin,fillRoseDraft} from './transfer.mjs';
import {collectAssignmentEvidence} from './collector.mjs';
import {parseAssignmentEvidence} from './parser.mjs';
const status=document.querySelector('#status');
const form=document.querySelector('#draft');
const msg=t=>{status.textContent=t;};
const [tab]=await chrome.tabs.query({active:true,currentWindow:true});
try{
  if(!tab?.id)throw Error('no_tab');
  const [{result:evidence}]=await chrome.scripting.executeScript({target:{tabId:tab.id},func:collectAssignmentEvidence});
  const result=parseAssignmentEvidence(evidence);
  if(!result)msg('Открой отдельное задание в «Моей школе». Если текст не найден автоматически, выдели только само ДЗ и снова нажми значок Rose.');
  else{
    form.elements.body.value=result.body;
    form.elements.subject.value=result.subject;
    form.elements.due.value=result.due;
    form.hidden=false;
    msg(result.method==='selection'?'Взял выделенный текст. Остальное проверь вручную.':'Нашёл текст задания. Проверь черновик; неясные предмет и срок остаются пустыми.');
  }
}catch{msg('Не удалось прочитать вкладку. Открой отдельное задание в «Моей школе» и снова нажми значок Rose.');}
form.addEventListener('submit',async e=>{
  e.preventDefault();
  const body=form.elements.body.value.trim(), subject=form.elements.subject.value.trim(), due=form.elements.due.value;
  const origin=boardOrigin(form.elements.board.value);
  if(!origin||!body||body.length>3000){msg('Проверь текст и HTTPS-адрес доски (только адрес сайта, без пути и параметров).');return;}
  const pattern=origin.replace(/:\d+$/,'')+'/*';
  let dest, granted=false;
  const button=form.querySelector('button');
  button.disabled=true;
  try{
    granted=await chrome.permissions.request({origins:[pattern]});
    if(!granted){msg('Нет разрешения для доски Rose. Текст не отправлен.');return;}
    dest=await chrome.tabs.create({url:origin+'/',active:false});
    for(let i=0;i<20;i++){
      const state=await chrome.tabs.get(dest.id);
      if(state.status==='complete')break;
      await new Promise(r=>setTimeout(r,250));
    }
    const [{result}]=await chrome.scripting.executeScript({target:{tabId:dest.id},func:fillRoseDraft,args:[origin,{body,subject,due}]});
    if(result==='filled'){
      form.reset();
      form.hidden=true;
      msg('Черновик открыт. Проверь группу и дату; опубликовано только после твоего нажатия.');
      await chrome.tabs.update(dest.id,{active:true});
    }else{
      msg(result==='existing_draft'?'Форма уже заполнена: не стал перезаписывать твой черновик.':result==='no_form'?'На доске нет формы. Войди в Rose в новой вкладке, затем повтори импорт из дневника.':'Черновик не заполнен: доска открылась не по ожидаемому адресу.');
    }
  }catch{msg('Не удалось заполнить Rose. Ничего не опубликовано.');}
  finally{
    if(granted)await chrome.permissions.remove({origins:[pattern]}).catch(()=>{});
    button.disabled=false;
  }
});
