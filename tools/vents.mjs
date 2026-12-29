export function vents({json,pixels,a,d,names,hash}){
 const values=["pyrite","chalcopyrite"].flatMap(ore=>["","deepslate_"].map(prefix=>({id:"xpotato_core:"+prefix+ore+"_ore",required:false})));
 json(d+"tags/block/vent_sulfides",{values});
 for(const dark of [false,true]){
  const id=dark?"black_smoker":"thermal_vent", key="strata:block/"+id;
  names.ja_jp["block.strata."+id]=dark?"ブラックスモーカー":"熱水噴出孔";
  names.en_us["block.strata."+id]=dark?"Black Smoker":"Hydrothermal Vent";
  const palette=dark?"16151a 29282b 3b3b40 544b42 b08b48 d4b665":"202229 504f51 716f68 9a9586 bfb397 e0d7bc";
  pixels("block/"+id,palette,(x,y)=>{
    const value=hash(x,y);
    return value>235?5:1+Math.min(3,(hash(x,y>>2)>>6)+(y<3?1:0));
  });
  pixels("block/"+id+"_top",palette,(x,y)=>{
    const r=Math.hypot(x-7.5,y-7.5)+hash(x,y)/320;
    return r<3?1:r<4?2:r<5.5?5+hash(x,y)%2:2+hash(x,y)%3;
  });
  json(a+"models/block/"+id,{parent:"minecraft:block/cube_bottom_top",textures:{top:key+"_top",bottom:key,side:key}});
  json(a+"models/item/"+id,{parent:key});
  json(a+"blockstates/"+id,{variants:{"":{model:key}}});
  json(d+"loot_table/blocks/"+id,{type:"minecraft:block",pools:[{rolls:1,entries:[{type:"minecraft:item",name:"minecraft:blackstone"}],conditions:[{condition:"minecraft:survives_explosion"}]}]});
 }
}
