import {rocks} from "./geology.mjs";
export function fittings({json,a,d,names,stone}) {
 const wood="minecraft:block/spruce_planks", oak="minecraft:block/oak_planks";
 const parts=[];
 json(a+"blockstates/mill_hub",{variants:{"":{model:"minecraft:block/spruce_planks"}}});
 json(d+"loot_table/blocks/mill_hub",{type:"minecraft:block",pools:[{rolls:1,entries:[{type:"minecraft:item",name:"strata:wind_sail"}],conditions:[{condition:"minecraft:survives_explosion"}]}]});
 names.ja_jp["block.strata.mill_hub"]="風車の回転軸";
 names.en_us["block.strata.mill_hub"]="Windmill Axle";
 function bar(x,y,z,w,h,l,tex=wood) {
   const faces=Object.fromEntries(["up","down","west","east","north","south"].map(k=>[k,{texture:"#"+tex.split("/")[1]}]));
   parts.push({from:[x,y,z],to:[x+w,y+h,z+l],faces});
 }
 function finish(id,ja,en,ingredient,pattern){
   const model="strata:block/"+id;
   const textures={particle:id==="millstone"?"minecraft:block/stone":wood};
   for(const part of parts)for(const f of Object.values(part.faces))textures[f.texture.slice(1)]="minecraft:block/"+f.texture.slice(1);
   json(a+"models/block/"+id,{textures,elements:parts.splice(0)});
   json(a+"models/item/"+id,{parent:model});
   json(a+"blockstates/"+id,{variants:Object.fromEntries(["north","east","south","west"].map((dir,i)=>["facing="+dir,{model,y:i*90}]))});
   json(d+"loot_table/blocks/"+id,{type:"minecraft:block",pools:[{rolls:1,entries:[{type:"minecraft:item",name:"strata:"+id}],conditions:[{condition:"minecraft:survives_explosion"}]}]});
   json(d+"recipe/"+id,{type:"minecraft:crafting_shaped",pattern,key:{P:{tag:"minecraft:planks"},S:{item:"minecraft:"+ingredient}},result:{id:"strata:"+id}});
   names.ja_jp["block.strata."+id]=ja;
   names.en_us["block.strata."+id]=en;
 }
 for(const wheel of [false,true]){
   bar(6,6,5,4,4,6,oak);
   bar(7,0,7,2,16,2);
   bar(0,7,7,16,2,2);
   if(wheel){
     for(const n of [1,13]){bar(2,n,6,12,2,4,oak);bar(n,2,6,2,12,4,oak);}
     for(const x of [2,11]) for(const y of [2,11])bar(x,y,5,3,3,6);
   } else {
     for(const [x,y,w,h] of [[9,10,4,6],[10,3,6,4],[3,0,4,6],[0,9,6,4]])bar(x,y,7,w,h,2,"minecraft:block/white_wool");
   }
   if(wheel)finish("mill_wheel","飾り水車","Decorative Water Wheel","stick",["SPS","P P","SPS"]);
   else finish("wind_sail","飾り風車","Decorative Wind Sails","white_wool",[" S ","SPS"," S "]);
 }
 bar(3,3,7,10,10,2);
 bar(6,6,5,4,4,6,oak);
 for(const n of [0,12])for(const b of [4,9]){bar(n,b,7,4,3,2,oak);bar(b,n,7,3,4,2,oak);}
 finish("wooden_gear","飾り木歯車","Decorative Wooden Gear","stick",[" P ","PSP"," P "]);
 bar(1,0,1,14,3,14,"minecraft:block/andesite");
 bar(2,3,2,12,3,12,"minecraft:block/stone");
 bar(3,6,6,2,2,2);
 finish("millstone","飾り石臼","Decorative Millstone","stone",["P  ","SSS","SSS"]);
 for(const x of [0,14])bar(x,0,6,2,16,4);
 bar(2,13,7,12,2,2,oak);
 for(let i=3;i<14;i+=3){bar(i,3,8,1,10,1,"minecraft:block/light_gray_wool");bar(2,i,7,12,1,1,"minecraft:block/gray_wool");}
 finish("net_rack","網干し台","Net Drying Rack","string",["PPP","PSP","PSP"]);
 json("data/minecraft/tags/block/mineable/pickaxe",{values:["strata:millstone","strata:black_smoker","strata:thermal_vent",...stone,...rocks.map(([id])=>"strata:"+id)]});
}
