import {trees} from "./trees.mjs";
// North-facing geometry, with the supporting log to the south.
export function treeDetails({json,pixels,a,d,ns,hash}) {
  const ids=["thin_branch","dead_branch","tree_hollow"];
  const names={ja_jp:{},en_us:{}};
  const models=[
    [[5,5,6,11,11,16],[6,7,0,10,11,6]],
    [[6,6,5,10,10,16],[6,9,4,9,13,7]],
    [[2,1,14,14,15,16],[3,1,4,13,4,14]]
  ];
  const palettes=["443121 583923 745237 916842 b68a56","514535 685644 836f56 988366 bfa887",
    "170f0e 281912 533725 765035 95693e bb8a56"];
  ids.forEach((id,i)=>{
    const name=ns+id,model=ns+"block/"+id;
    names.ja_jp["block.strata."+id]=["細枝","枯れ枝","樹洞の入口"][i];
    names.en_us["block.strata."+id]=["Slender Branch","Dead Branch","Tree Hollow"][i];
    pixels("block/"+id,palettes[i],(x,y)=>{
      if(i===2) {
        const r=((x-7.5)/4.1)**2+((y-7)/5.2)**2+hash(x,y)/1100;
        if(r<1)return y<9?1:2;
        if(r<1.6)return 5+(hash(x,y)%2);
        return 3+(hash(x,y>>2)%2);
      }
      return 1+hash(x+(y>>3),y>>2)%4+(hash(x,y)>200?1:0);
    });
    const multipart=[];
    const vanilla=["oak","dark_oak","spruce","birch","jungle","acacia","mangrove","cherry"];
    for(const bark of [...vanilla,"ubame_oak",...trees.map(t=>t[0])]) for(const peeled of [false,true]) {
      const log=(vanilla.includes(bark)?"minecraft:":ns)+"block/"+(peeled?"stripped_":"")+bark+"_log";
      const suffix="/"+(peeled?"stripped_":"")+bark;
      json(a+"models/block/"+id+suffix,{parent:model,textures:{bark:log,particle:log}});
      for(const [j,facing] of ["north","east","south","west"].entries())
        multipart.push({when:{facing,bark,peeled:String(peeled)},apply:{model:model+suffix,y:j*90}});
    }
    if(i===2) {
      const pieces=[[[3,4,6,13,5,13,0],[4,5,10,6,6,13,0],[10,5,10,12,6,13,0]],
        [[6,5,8,10,8,12,1],[7,8,9,9,9,11,1]],
        [[5,5,8,11,9,13,2],[6,9,8,10,11,12,2],[7,8,6,9,9,8,3],[6,9,7,7,10,8,4],[9,9,7,10,10,8,4]]];
      pixels("block/brood","896343 f6e5bf 645449 e59e39 211e1a",x=>1+Math.min(4,x>>1));

      for(const [j,facing] of ["north","east","south","west"].entries()) {

        for(let step=0;step<3;step++) {
          const brood=Array.from({length:18},(_,k)=>k+1).filter(n=>{
            const age=(n-1)%6;
            return step===0 || (step===1?age>=1 && age<=3:age>=4);
          }).join("|")+(step===1?"":"|20|21|22");
          multipart.push({when:{facing,brood},apply:{model:model+"_"+step,y:j*90}});
        }
      }
      json(a+"blockstates/"+id,{multipart});
      pieces.forEach((group,step)=>json(a+"models/block/"+id+"_"+step,{
        textures:{detail:ns+"block/brood",particle:model},elements:group.map(b=>({
          from:b.slice(0,3),to:b.slice(3,6),faces:Object.fromEntries(["north","south","west","east","up","down"]
            .map(k=>[k,{texture:"#detail",uv:[2*b[6],0,2*b[6]+2,2]}]))}))}));
    } else json(a+"blockstates/"+id,{multipart});
    const elements=models[i].map(b=>({from:b.slice(0,3),to:b.slice(3),
      faces:Object.fromEntries(["north","south","west","east","up","down"].map(k=>[k,
        {texture:"#bark",...(i!==2 && ["east","west"].includes(k)?{rotation:90}:{})}]))}));
    // The recess is shared. Only the supporting bark changes with the species.
    if(i===2) elements.push({from:[4,4,13.94],to:[12,12,14],
      faces:{north:{texture:"#inside",uv:[5,4,11,10]}}});
    json(a+"models/block/"+id,{parent:"minecraft:block/block",
      textures:{particle:"minecraft:block/oak_log",bark:"minecraft:block/oak_log",inside:model},elements});
    if(i===2)return;
    json(a+"models/item/"+id,{parent:model});
    json(d+"loot_table/blocks/"+id,{type:"minecraft:block",pools:[{rolls:1,
      entries:[{type:"minecraft:item",name:"minecraft:stick"}],
      conditions:[{condition:"minecraft:survives_explosion"}]}]});
  });
  return {names,axe:ids.map(id=>ns+id)};
}
