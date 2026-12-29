export function vents({json,pixels,a,d,names,hash}){
 const colony="strata:block/tubeworm_colony";
 names.ja_jp["block.strata.tubeworm_colony"]="ハオリムシの群落";
 names.en_us["block.strata.tubeworm_colony"]="Giant Tube Worm Colony";
 pixels("block/tubeworm_colony","794639 b99a80 e3d3bb fff6df 952723 e64c34 ff8759",(x,y)=>{
   for(const [cx,top] of [[2,6],[5,1],[8,5],[11,0],[14,4]]){
     const a=x-cx-(y<9?0:Math.round((8-cx)*(y-9)/18));
     if(y<top)continue;
     if(y-top<4 && Math.abs(a)<=1)return 5+(a+1+y)%3;
     if(y-top>=4 && (a===0||a===-1))return y>13?1+(x+y)%2:3+a+(y%4===0?1:0);
   }
   return 0;
 });
 json(a+"models/block/tubeworm_colony",{parent:"minecraft:block/cross",render_type:"minecraft:cutout",textures:{cross:colony}});
 json(a+"blockstates/tubeworm_colony",{variants:{"":{model:colony}}});
 json(a+"models/item/tubeworm_colony",{parent:"minecraft:item/generated",textures:{layer0:colony}});
 json(d+"loot_table/blocks/tubeworm_colony",{type:"minecraft:block",pools:[{rolls:1,entries:[{type:"minecraft:item",name:"strata:tubeworm_colony"}],conditions:[{condition:"minecraft:match_tool",predicate:{items:"minecraft:shears"}}]}]});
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
