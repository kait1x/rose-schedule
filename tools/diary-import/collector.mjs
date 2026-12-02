// Serialized by chrome.scripting.executeScript. Keep the collector self-contained.
// Execute only after the user clicks the extension in the currently open assignment tab.
export function collectAssignmentEvidence() {
  if(location.origin!=='https://www.gosuslugi.ru'||!/^\/school\/homework\/[^/]+\/?$/.test(location.pathname))return null;
  const blocked='header, footer, nav, aside, script, style, template, [hidden], [inert], [aria-hidden="true"], [role="navigation"], [role="menu"], [role="grid"], [role="tablist"], [role="banner"], [role="complementary"], [class*="calendar" i], [data-calendar]';
  const skipText='a, button, input, select, textarea, svg, img, iframe, canvas, audio, video, [role="button"], [role="link"]';
  const block=/^(ADDRESS|ARTICLE|BLOCKQUOTE|DD|DIV|DL|DT|H[1-6]|LI|OL|P|PRE|SECTION|TABLE|TR|UL)$/;
  const labelRe=/^(текст задания|описание задания|что задано|домашнее задание|предмет|учебный предмет|срок сдачи|срок выполнения|сдать до|дата сдачи|выполнить к)\s*(?::\s*(.*))?$/iu;
  const bodyLabel=/^(текст задания|описание задания|что задано|домашнее задание)$/iu;
  const subjectLabel=/^(предмет|учебный предмет)$/iu;
  const metadataLabel=/^(дата(?: урока)?|календарь|выдано|класс|группа|профиль|предмет|учебный предмет|срок(?: сдачи| выполнения)?|учитель|оценка|статус|прикрепл[её]нные файлы)\s*(?::|$)/iu;
  const flat=s=>s.replace(/[\u00a0\u202f\n\r\t ]+/g,' ').trim();
  const elements=(root,sel)=>[...root.querySelectorAll(sel)];
  function visible(e){
    if(!e?.isConnected || e.closest(blocked))return false;
    const style=window.getComputedStyle(e);
    if(style.visibility==='hidden'||style.visibility==='collapse')return false;
    for(let n=e;n;n=n.parentElement){
      const own=window.getComputedStyle(n);
      if(own.display==='none'||own.opacity==='0'||own.contentVisibility==='hidden')return false;
    }
    return Boolean(e.getClientRects().length)||style.display==='contents';
  }
  function cleanText(e,limit){
    let out='';
    function add(s){if(out.length<=limit)out+=s;}
    function walk(node){
      if(out.length>limit)return;
      if(node.nodeType===3){add(node.nodeValue??'');return;}
      if(node.nodeType!==1||!visible(node)||node.matches(skipText))return;
      if(node.tagName==='BR'){add('\n');return;}
      const boundary=block.test(node.tagName);
      if(boundary&&out&&!out.endsWith('\n'))add('\n');
      for(const child of node.childNodes)walk(child);
      if(boundary&&out&&!out.endsWith('\n'))add('\n');
    }
    walk(e);
    return out.split('\n').map(flat).filter(Boolean).join('\n').trim();
  }
  const mainRoots=elements(document,'main, [role="main"]').filter(visible);
  const scopeSel='article, section, [data-homework-card], [itemscope]';
  const fallback=elements(document,'article, [data-homework-card]').filter(visible);
  const roots=(mainRoots.length?mainRoots:fallback).filter((r,_,all)=>!all.some(other=>other!==r&&other.contains(r)));
  if(!roots.length)return null;

  const selected=window.getSelection();
  if(selected?.rangeCount===1 && !selected.isCollapsed){
    const range=selected.getRangeAt(0),start=range.startContainer.parentElement,end=range.endContainer.parentElement;
    const root=roots.find(r=>r.contains(start)&&r.contains(end));
    if(root&&visible(start)&&visible(end)&&!start.closest(skipText)&&!end.closest(skipText)){
      const blockedWithin = elements(root,blocked+','+skipText);
      const s=selected.toString().trim();
      if(s.length>0&&s.length<=3000&&!blockedWithin.some(n=>range.intersectsNode(n)))return {selection:s,cards:[]};
    }
  }

  const fieldSelector='dt, th, h2, h3, h4, h5, label, p, strong, b, span, div';
  const dateOnly=/^(?:20\d\d-\d\d-\d\d|\d{1,2}\.\d{1,2}(?:\.20\d\d)?|\d{1,2} [а-яё]+(?: 20\d\d(?: г\.?)?)?)$/iu;
  function label(e){
    if(!visible(e)||e.matches(skipText))return null;
    // Allow inline formatting, but not a layout container accidentally encompassing metadata and body.
    if([...e.children].some(child=>!['B','STRONG','SPAN','EM'].includes(child.tagName)))return null;
    const s=cleanText(e,3100);
    if(s.length>3100 || s.includes('\n'))return null;
    const m=flat(s).match(labelRe)??flat(s).match(/^(сдать до|выполнить к)\s+(.+)$/iu);
    return m?{name:m[1],inline:m[2]??''}:null;
  }
  function details(e,entry,kind){
    if(entry.inline)return {node:e,value:entry.inline};
    let peer=e.nextElementSibling;
    if(!peer && e.parentElement?.children.length===1 && e.parentElement.matches('div,p,label') && !label(e.parentElement)?.inline){
      peer=e.parentElement.nextElementSibling;
    }
    if(!peer || !visible(peer) || peer.matches(skipText) || peer.matches('h1,h2,h3,h4,h5,h6,dt,th,article,section') || label(peer))return null;
    if(e.tagName==='DT' && peer.tagName!=='DD' || e.tagName==='TH' && peer.tagName!=='TD')return null;
    if(kind==='body'&&(peer.tagName==='TIME'||peer.querySelector('input,select,textarea,button,time,dt,th,h1,h2,h3,h4,h5,h6,[data-homework-due],[data-homework-subject]')))return null;
    let value=cleanText(peer,kind==='body'?3100:160);
    if(kind==='body'&&value.split('\n').some(line=>metadataLabel.test(line)))return null;
    if(kind==='deadline'){
      const times=peer.tagName==='TIME'?[peer]:elements(peer,'time').filter(visible);
      if(times.length===1 && times[0].getAttribute('datetime'))value=times[0].getAttribute('datetime');
    }
    return {node:peer,value};
  }
  function metadata(scope,kind){
    const selector=kind==='subject'?'[data-homework-subject]':'[data-homework-due], time[itemprop="dueDate"]';
    const inScope=e=>!e.closest(scopeSel)||e.closest(scopeSel)===scope||!scope.contains(e.closest(scopeSel));
    const explicit=elements(scope,selector).filter(e=>visible(e)&&inScope(e)).map(e=>{
      if(kind==='deadline'&&e.tagName==='TIME')return e.getAttribute('datetime')||cleanText(e,160);
      return cleanText(e,160);
    });
    for(const e of elements(scope,fieldSelector)){
      if(!inScope(e))continue;
      const l=label(e);
      if(!l||bodyLabel.test(l.name)||(kind==='subject')!==subjectLabel.test(l.name))continue;
      const item=details(e,l,kind);
      if(item?.value)explicit.push(item.value);
    }
    return explicit.filter(Boolean);
  }
  const cards=[];
  for(const root of roots){
    const all=elements(root,fieldSelector);
    for(const e of all){
      const l=label(e);
      if(!l||!bodyLabel.test(l.name))continue;
      const item=details(e,l,'body');
      if(!item?.value||metadataLabel.test(item.value)||dateOnly.test(item.value))continue;
      // Use the nearest card/section containing both label and value. Never borrow metadata across sibling sections.
      let scope=e.closest(scopeSel);
      if(!scope||!root.contains(scope)||!scope.contains(item.node))scope=root;
      cards.push({body:item.value,subjects:metadata(scope,'subject'),deadlines:metadata(scope,'deadline')});
    }
  }
  return {cards};
}
