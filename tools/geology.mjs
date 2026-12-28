export const rocks=[
 ["bedded_limestone","層状石灰岩","Bedded Limestone","877e70 a79e8d bbb39e ccc5b3 ddd6c2 e6dece"],
 ["volcanic_breccia","火山角礫岩","Volcanic Breccia","302d32 443b40 59494b 78605a 865e4b b18065"],
 ["spring_sinter","温泉華","Spring Sinter","765945 9b7557 c99361 d9b67b e6d5af f2e8d8"],
 ["skarn","スカルン","Skarn","333e37 475045 576750 788063 938365 b7a67d"]
];
export function geology({json,pixels,a,d,names,hash}) {
 for(const [id,ja,en,colors] of rocks) {
  const key="strata:"+id, model="strata:block/"+id;
  pixels("block/"+id,colors,(x,y)=>{
   const grain=hash(x,y),clast=hash(x>>2,y>>2);
   if(id==="spring_sinter") return 1+((y+Math.floor(2*Math.sin(x*.55))+16)%8<2?grain%3:3+grain%3);
   if(id==="bedded_limestone") {
    const h=(y+(x>9&&y>6&&y<14?1:0))%16;
    return h===0||h===5||h===12?1+grain%2:3+hash(x>>2,h>>1)%3+(grain<40?1:0);
   }
   if(id==="volcanic_breccia") {
    const edge=(x%4)+(y%4);
    return edge<2||edge>5?1+grain%2:2+clast%4+(grain<36?1:0);
   }
   return (x+2*y+(grain>>7))%8<2?5+grain%2:1+hash(x>>1,y>>1)%3+(grain<90?1:0);
  });
  names.ja_jp["block.strata."+id]=ja;
  names.en_us["block.strata."+id]=en;
  json(a+"blockstates/"+id,{variants:{"":{model}}});
  json(a+"models/block/"+id,{parent:"minecraft:block/cube_all",textures:{all:model}});
  json(a+"models/item/"+id,{parent:model});
  json(d+"loot_table/blocks/"+id,{type:"minecraft:block",pools:[{rolls:1,conditions:[{condition:"minecraft:survives_explosion"}],entries:[{type:"minecraft:item",name:key}]}]});
 }
 for(const tag of ["stone_ore_replaceables","base_stone_overworld"])
  json("data/minecraft/tags/block/"+tag,{replace:false,values:rocks.filter(([id])=>id!=="spring_sinter").map(([id])=>"strata:"+id)});
}
