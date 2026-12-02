// Test-only HTML tree with the limited DOM/query/CSS primitives used by the collector.
// Python stdlib parses the standalone HTML fixtures; no browser downloads or packages.
import {spawnSync} from 'node:child_process';
const tree=`
from html.parser import HTMLParser
import json,sys
class Build(HTMLParser):
 def __init__(self):
  super().__init__()
  self.stack=[{"tag":"document","attrs":{},"children":[]}]
 def handle_starttag(self,tag,attrs):
  node={"tag":tag,"attrs":{k:v or "" for k,v in attrs},"children":[]}
  self.stack[-1]["children"].append(node)
  if tag not in "area base br col embed hr img input link meta param source track wbr".split(): self.stack.append(node)
 def handle_endtag(self,tag):
  for i in range(len(self.stack)-1,0,-1):
   if self.stack[i]["tag"]==tag:
    del self.stack[i:]
    break
 def handle_data(self,data): self.stack[-1]["children"].append(data)
p=Build()
p.feed(sys.stdin.read())
print(json.dumps(p.stack[0],ensure_ascii=False))
`;
export function fixtureDOM(html) {
  const cmd=spawnSync('python3',['-c',tree],{input:html,encoding:'utf8'});
  if(cmd.status!==0)throw new Error(cmd.stderr||cmd.error);
  function node(data,parent=null){
    if(typeof data==='string')return {nodeType:3,nodeValue:data,parentElement:parent};
    const n={nodeType:1,isConnected:true,tagName:data.tag.toUpperCase(),parentElement:parent};
    n.getAttribute=k=>Object.hasOwn(data.attrs,k)?data.attrs[k]:null;
    n.matches=selector=>selector.split(',').some(s=>{
      const m=s.trim().match(/^([a-zA-Z0-9-]+)?(?:\[([a-zA-Z0-9-]+)(?:(\*=|=)"([^"]*)"( i)?)?\])?$/);
      if(!m)throw new Error('Unsupported fixture selector '+s);
      if(m[1]&&n.tagName!==m[1].toUpperCase())return false;
      if(!m[2])return true;
      let actual=n.getAttribute(m[2]), expected=m[4];
      if(actual===null)return false;
      if(!m[3])return true;
      if(m[5]){actual=actual.toLowerCase();expected=expected.toLowerCase();}
      return m[3]==='='?actual===expected:actual.includes(expected);
    });
    n.closest=s=>n.matches(s)?n:parent?.closest(s)??null;
    n.contains=other=>!!other&&(other===n||n.contains(other.parentElement));
    n.childNodes=data.children.map(c=>node(c,n));
    n.children=n.childNodes.filter(c=>c.nodeType===1);
    Object.defineProperty(n,'nextElementSibling',{get:()=>parent?.children[parent.children.indexOf(n)+1]??null});
    n.querySelectorAll=s=>n.children.flatMap(c=>[...(c.matches(s)?[c]:[]),...c.querySelectorAll(s)]);
    n.querySelector=s=>n.querySelectorAll(s)[0]??null;
    n.getClientRects=()=>[{}];
    return n;
  }
  const doc=node(JSON.parse(cmd.stdout));
  const style=n=> {
    const css=Object.fromEntries((n?.getAttribute('style')??'').split(';').map(d=>d.split(':').map(p=>p.trim())).filter(p=>p.length===2));
    return {display:css.display??'block',visibility:css.visibility??'visible',opacity:css.opacity??'1',contentVisibility:css['content-visibility']??'visible'};
  };
  return {doc,style};
}
