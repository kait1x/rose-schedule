export function boardOrigin(value){
  let url;
  try{url=new URL(value.trim());}catch{return null;}
  if(url.protocol !== 'https:' || url.username || url.password || url.search || url.hash || url.pathname !== '/')return null;
  if(url.hostname==='gosuslugi.ru'||url.hostname.endsWith('.gosuslugi.ru')) return null;
  return url.origin;
}

// Runs only in the user-clicked assignment tab. Ambiguous content is never guessed.
export function readAssignment(){
  if(location.origin!=='https://www.gosuslugi.ru'||!/^\/school\/homework\/[^/]+\/?$/.test(location.pathname))return null;
  const allowed=e=>e&&e.isConnected&&e.getClientRects().length&&!e.closest('header,footer,nav,aside,[aria-hidden="true"]');
  const selected=window.getSelection();
  const selection=selected?.toString().trim()||'';
  if(selection&&selection.length<=3000&&[selected.anchorNode,selected.focusNode].every(n=>allowed(n?.parentElement))){
    return {body:selection,subject:'',due:'',method:'selection'};
  }
  const roots=[...document.querySelectorAll('main, [role="main"], article')].filter(allowed);
  const root=roots[0];
  if(!root)return null;
  const labels=[...root.querySelectorAll('dt,h2,h3,h4,label,p,strong,span,div')].filter(e=>allowed(e)&&!e.children.length&&/^(текст задания|описание задания|что задано|домашнее задание)\s*:?$/iu.test(e.textContent.trim()));
  const texts=new Set();
  for(const label of labels){
    const peer=label.nextElementSibling||(!label.parentElement.nextElementSibling?null:(label.parentElement.children.length===1?label.parentElement.nextElementSibling:null));
    const value=allowed(peer)?(peer.innerText||peer.textContent||'').trim():'';
    if(value&&value.length<=3000&&!peer.matches('time,a,button,input,select')&&!peer.querySelector('input,select,button,time, a'))texts.add(value);
  }
  if(texts.size!==1)return null;
  const subjectNode=[...root.querySelectorAll('[data-homework-subject],[itemprop="about"]')].find(allowed);
  const dateNode=[...root.querySelectorAll('time[datetime][itemprop="dueDate"],time[datetime][data-homework-due]')].find(allowed);
  const subject=(subjectNode?.innerText||'').trim().slice(0,90);
  const due=dateNode?.getAttribute('datetime')||'';
  return {body:[...texts][0],subject,due:/^20\d\d-\d\d-\d\d$/.test(due)?due:'',method:'label'};
}

// Runs in Rose only after explicit origin selection; fills fields without submitting.
export function fillRoseDraft(origin,draft){
  if(location.origin!==origin||location.pathname!=='/')return 'wrong_origin';
  const form=document.querySelector('details.composer form[action="/post"]');
  if(!form)return 'no_form';
  const get=name=>form.elements.namedItem(name);
  if(!get('csrf')||!get('body')||!get('source')||!get('due')||!get('subject'))return 'no_form';
  if(get('body').value||get('subject').value)return 'existing_draft';
  form.closest('details').open=true;
  get('body').value=draft.body;
  get('subject').value=draft.subject;
  if(draft.due)get('due').value=draft.due;
  get('source').value='diary';
  get('body').focus();
  return 'filled';
}
