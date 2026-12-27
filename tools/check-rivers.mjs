import {readFileSync} from 'node:fs';
import {strict as assert} from 'node:assert';
import {execFileSync} from 'node:child_process';
const [file,html]=process.argv.slice(2);
const read=path=>JSON.parse(execFileSync('unzip',['-p',file,path],{maxBuffer:2**21}));
assert.equal(read('pack.mcmeta').pack.pack_format,48);
const {type,config:c}=read('data/strata/worldgen/configured_feature/riverbed.json');
assert.equal(type,'strata:riverbed');
assert.deepEqual([c.seed,c.width,c.x,c.z],[42,512,-16384,-16384]);
const data=Buffer.from(readFileSync(html,'utf8').split('bytes=decode("')[1].split('"')[0],'base64');
assert.equal(data.length,12*c.width*c.width);
assert.equal(c.cells.length,c.width*c.width);
let count=0;
for(let i=0;i<c.cells.length;i++){
  const k=12*i,h=data.readInt16BE(k+4),water=data.readInt16BE(k+6);
  const area=data.readUIntBE(k+9,3),dir=data[k+3];
  const river=area>=64&&dir<8&&water>0&&water<=h+5;
  assert.equal(c.cells[i],river?String(dir):'.');
  if(river)count++;
}
assert.ok(count>0);
console.log('STRATA_BED_MAP',count);
