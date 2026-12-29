export function wetlands({json,pixels,a,d,names,hash}){
 for(const [id,ja,en] of [["peat","泥炭","Peat"],["floating_mat","浮島の根マット","Floating Root Mat"]]){
  const key="strata:block/"+id;
  names.ja_jp["block.strata."+id]=ja;
  names.en_us["block.strata."+id]=en;
  const soil="322820 413027 513a2c 644b36 806145 9b7958";
  const moss="414c27 4f612e 60763a 788943 93a651 b1b663";
  pixels("block/"+id,soil+" "+moss,(x,y)=>{
   if(id==="floating_mat" && y<3+hash(x,3)%5) return 7+hash(x,y)%6;
   if(id==="floating_mat")return 2+hash(x+(y>>3),y>>2)%5;
   return hash(x,y)%12===0?6:1+hash(x>>1,y)%4;
  });
  pixels("block/"+id+"_top",id==="peat"?soil:moss,(x,y)=>1+hash(x,y)%5+(hash(x>>1,y>>1)%5===0?1:0));
  json(a+"models/block/"+id,{parent:"minecraft:block/cube_bottom_top",textures:{side:key,top:key+"_top",bottom:"strata:block/peat"}});
  json(a+"blockstates/"+id,{variants:{"":{model:key}}});
  json(a+"models/item/"+id,{parent:key});
  json(d+"loot_table/blocks/"+id,{type:"minecraft:block",pools:[{rolls:1,entries:[{type:"minecraft:item",name:"strata:"+id}],conditions:[{condition:"minecraft:survives_explosion"}]}]});
 }
 json(d+"tags/worldgen/biome/freshwater_margins",{values:["minecraft:swamp","strata:upland_lake"]});
 json(d+"worldgen/configured_feature/wetland",{type:"strata:wetland",config:{}});
 json(d+"worldgen/placed_feature/wetland",{feature:"strata:wetland",placement:[]});
 json(d+"neoforge/biome_modifier/wetland",{type:"neoforge:add_features",biomes:"#strata:freshwater_margins",features:"strata:wetland",step:"vegetal_decoration"});
}
