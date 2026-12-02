export function boardOrigin(value){
  let url;
  try{url=new URL(value.trim());}catch{return null;}
  if(url.protocol !== 'https:' || url.username || url.password || url.search || url.hash || url.pathname !== '/')return null;
  const host=url.hostname.replace(/\.$/,'');
  if(host==='gosuslugi.ru'||host.endsWith('.gosuslugi.ru')) return null;
  return url.origin;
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
  get('due').value=draft.due||'';
  get('source').value='diary';
  get('body').focus();
  return 'filled';
}
