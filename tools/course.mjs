// Simple vanilla structure NBT. No entities, ticks, commands or automatic placement.
import {gzipSync,gunzipSync} from 'node:zlib';
import {mkdirSync,writeFileSync,readFileSync} from 'node:fs';
import assert from 'node:assert/strict';
const cat=a=>Buffer.concat(a);
const i=x=>{const b=Buffer.alloc(4);b.writeInt32BE(x);return b};
const str=s=>{const b=Buffer.from(s);return cat([i(b.length).subarray(2),b])};
const tag=(t,k,b)=>cat([Buffer.of(t),str(k),b]);
const list=(key,type,items)=>tag(9,key,cat([Buffer.of(type),i(items.length),...items]));
const compound=fields=>cat([...fields,Buffer.of(0)]);
const ints=(name,...numbers)=>list(name,3,numbers.map(i));
function block(id,props={}){
  return compound([tag(8,'Name',str(id)),tag(10,'Properties',compound(
    Object.entries(props).map(([k,v])=>tag(8,k,str(String(v))))) )]);
}
const palette=[block('minecraft:stone'),block('strata:riverbed',{facing:'east',flow:1}),
  ...Array.from({length:8},(_,level)=>block('minecraft:water',{level}))];
const blocks=[];
for(let y=0;y<3;y++)for(let x=0;x<36;x++)for(let z=0;z<9;z++){
  const wall=x===0||x===35||z===0||z===8;
  if(!wall&&y===2&&x>=19)continue;
  const state=wall?0:y===0?1:y===1?2:2+Math.max(0,x-11);
  blocks.push(compound([ints('pos',x,y,z),tag(3,'state',i(state))]));
}
const nbt=tag(10,'',compound([tag(3,'DataVersion',i(3955)),ints('size',36,3,9),
  list('palette',10,palette),list('blocks',10,blocks),list('entities',10,[])]));
const dir=new URL('../src/main/resources/data/strata/structure/',import.meta.url);
const target=new URL('boat_course.nbt',dir);
if(process.argv.includes('--check'))assert.deepEqual(gunzipSync(readFileSync(target)),nbt);
else {mkdirSync(dir,{recursive:true});writeFileSync(target,gzipSync(nbt))}
