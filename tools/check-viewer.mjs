import {readFileSync} from 'node:fs';
import assert from 'node:assert/strict';
import {runInNewContext} from 'node:vm';

// Smoke test the freshly built seed 42 example without installing a browser.
const script=readFileSync(process.argv[2],'utf8').split('<script>')[1].split('</script>')[0];
const noop=()=>{};
const ctx={createImageData:(w,h)=>({data:new Uint8ClampedArray(w*h*4)}),
  putImageData:noop,beginPath:noop,moveTo:noop,lineTo:noop,stroke:noop,arc:noop};
const buttons=[0,1,2].map(()=>({setAttribute(k,v){this[k]=v}}));
const nodes={canvas:{getContext:()=>ctx,getBoundingClientRect:()=>({left:0,top:0,width:512,height:512})}};
const document={querySelector:k=>nodes[k]??={style:{}},querySelectorAll:()=>buttons};
runInNewContext(script+`
assert.equal(bytes.length,12*n*n);
for(let i=0;i<n*n;i++) {
 if(!sea(i)&&area(i)>100&&river(i)){
  canvas.onclick({clientX:i%n,clientY:Math.floor(i/n)});
  break;
 }
}
assert.match(info.textContent,/流路/);
for(const b of buttons){b.onclick();assert.equal(b['aria-pressed'],'true')}
document.querySelector('#clear').onclick();
assert.equal(info.textContent,'地点未選択');`,{document,atob,assert},{timeout:10000});
