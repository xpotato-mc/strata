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
    json(a+"blockstates/"+id,{variants:Object.fromEntries(["north","east","south","west"]
      .map((face,j)=>["facing="+face,{model,y:j*90}]))});
    json(a+"models/block/"+id,{parent:"minecraft:block/block",textures:{particle:model,bark:model},
      elements:models[i].map((b,j)=>({from:b.slice(0,3),to:b.slice(3),
        faces:Object.fromEntries(["north","south","west","east","up","down"].map(k=>[k,
          {texture:"#bark",...(i===2 && (j!==0 || k!=="north")?{uv:[0,0,3,16]}:{})}]))}))});
    json(a+"models/item/"+id,{parent:model});
    json(d+"loot_table/blocks/"+id,{type:"minecraft:block",pools:[{rolls:1,
      entries:[{type:"minecraft:item",name:i===2?name:"minecraft:stick"}],
      conditions:[{condition:"minecraft:survives_explosion"}]}]});
  });
  return {names,axe:ids.map(id=>ns+id)};
}
