import {readFileSync} from "node:fs";
import {shade} from "./botany.mjs";
// id, name, bark, heartwood, crown, trunk height, crown shape
export const trees=[
 ["sugi","スギ","Japanese Cedar","734636","d39272","296142",8,"spruce"],
 ["red_pine","アカマツ","Japanese Red Pine","aa5932","e8b473","47743b",9,"pine"],
 ["kaya","カヤ","Japanese Torreya","655044","d4a65a","285941",7,"round"],
 ["ginkgo","イチョウ","Ginkgo","766a56","dfcb93","bd9924",6,"spire"],
 ["mulberry","クワ","Mulberry","604438","af742d","68973b",4,"round"],
 ["european_beech","ヨーロッパブナ","European Beech","89827d","cc9670","61863c",6,"round"],
 ["larch","カラマツ","Larch","70533f","c5784c","809c3a",7,"spruce"],
 ["eucalyptus","ユーカリ","Eucalyptus","a59e89","b06a5e","53806b",8,"pine"],
 ["kapok","カポック","Kapok","817556","dab991","3e8a33",10,"broad"],
 ["umbrella_thorn","カサアカシア","Umbrella Thorn","665041","9c5438","869637",5,"flat"],
 ["japanese_maple","イロハモミジ","Japanese Maple","58463f","e3b989","c63d22",4,"fork"],
 ["silver_fir","ヨーロッパモミ","Silver Fir","79716b","e4cfac","35615c",10,"spruce"],
 ["alder","ハンノキ","Alder","54493b","ce8055","638439",6,"round"]
];
export function forests({pixels,json,ns,a,d,base,hash}) {
 const names={ja_jp:{},en_us:{}}, compost={};
 const ramp=c=>[-48,-28,-12,5,22,39].map(v=>shade(c,v)).join(" ");
 for(const [index,[id,ja,en,bark,wood,green,height,shape]] of trees.entries()) {
   const log=id+"_log",leaf=id+"_leaves",sap=id+"_sapling",boards=id+"_planks";
   const k=(x,y)=>hash(x+index*5,y+index);
   pixels("block/"+log,ramp(bark),(x,y)=>{
     const u=(x+Math.floor(y/7))%16;
     if(id==="european_beech"||id==="eucalyptus")return k(x>>1,y)<28?2:3+k(x,y>>2)%3;
     return Math.max(1,Math.min(6,2+k(u,0)%4+(k(x,y)<55?-1:0)+(k(x,y)>221?1:0)));
   });
   pixels("block/"+log+"_top",ramp(wood),(x,y)=>{
     const r=Math.hypot(x-7-(index%3-1),y-7.5);
     return Math.max(Math.abs(x-7.5),Math.abs(y-7.5))>7?1:r<1.4?2:Math.floor(r*1.82)%4===0?3:5-k(x,y)%2;
   });
   pixels("block/"+boards,ramp(wood),(x,y)=>y%4===3?2:(x+(y>>2)*7)%16===0?3:4+k(x>>1,y)%2+(y%4===0?1:0));
   pixels("block/"+leaf,ramp(green),(x,y)=>{
     const needles=["spruce","pine"].includes(shape);
     if(k(x,y)<(needles?48:31))return 0;
     return 1+k(x>>1,needles?y:y>>1)%3+k(x,y)%3+((x+y)%2);
   });
   pixels("block/"+sap,ramp(green)+" "+bark+" "+shade(bark,29),(x,y)=>{
     const dx=Math.abs(x-7.5),tall=shape==="spruce"||shape==="spire";
     if(y>=8 && dx<1)return x===7?7:8;
     if(y>=13 && dx<2 && y===15)return 7;
     const width=tall?Math.min(6,1+Math.floor(y/3)+y%3):shape==="flat"?6:Math.floor(6-Math.abs(y-7)*.8);
     if(y<(tall?1:3)||y>(shape==="flat"?8:11)||dx>width||k(x,y)<36)return 0;
     return 2+k(x>>1,y)%4+(y<6?1:0);
   });
   for(const [i,b] of [log,boards,leaf,sap].entries()) {
     const source="ubame_oak"+b.slice(id.length);
     for(const dir of [a+"models/block/",a+"models/item/",a+"blockstates/",d+"loot_table/blocks/"]) {
       const obj=JSON.parse(readFileSync(new URL(dir+source+".json",base),"utf8").replaceAll("ubame_oak",id));
       if(b===leaf && obj.pools)obj.pools=obj.pools.filter(p=>!p.entries.some(e=>e.name==="strata:acorn"));
       json(dir+b,obj);
     }
     names.ja_jp["block.strata."+b]=ja+"の"+["原木","板材","葉","苗木"][i];
     names.en_us["block.strata."+b]=en+" "+["Log","Planks","Leaves","Sapling"][i];
   }
   for(const type of ["block","item"])json("data/c/tags/"+type+"/logs/"+id,{values:[ns+log,ns+"stripped_"+log,ns+id+"_wood",ns+"stripped_"+id+"_wood"]});
   json(d+"recipe/"+boards,{type:"minecraft:crafting_shapeless",ingredients:[{item:ns+log}],result:{id:ns+boards,count:4}});
   compost[ns+leaf]={chance:.3};compost[ns+sap]={chance:.3};
   const tree=JSON.parse(readFileSync(new URL(d+"worldgen/configured_feature/ubame_oak.json",base),"utf8").replaceAll("ubame_oak",id));
   const cfg=tree.config;
   cfg.trunk_placer.base_height=height;
   cfg.trunk_placer.height_rand_a=2;
   const spruce=(radius,trunk_height)=>({type:"minecraft:spruce_foliage_placer",radius,offset:1,trunk_height});
   const blob=(radius,height)=>({type:"minecraft:blob_foliage_placer",radius,offset:0,height});
   const pine=(radius,height)=>({type:"minecraft:pine_foliage_placer",radius,offset:0,height});
   const [trunk,crown]={
     sugi:["straight",spruce(2,1)],
     red_pine:["forking",pine(1,3)],
     kaya:["straight",blob(2,4)],
     ginkgo:["straight",spruce(3,2)],
     mulberry:["forking",{...blob(2,2),offset:1}],
     european_beech:["fancy",{type:"minecraft:fancy_foliage_placer",radius:2,offset:4,height:4}],
     larch:["straight",spruce(2,3)],
     eucalyptus:["forking",{...blob(2,3),offset:1}],
     kapok:["straight",{type:"minecraft:jungle_foliage_placer",radius:2,offset:0,height:3}],
     umbrella_thorn:["forking",{type:"minecraft:acacia_foliage_placer",radius:2,offset:0}],
     japanese_maple:["forking",{type:"minecraft:fancy_foliage_placer",radius:2,offset:1,height:3}],
     silver_fir:["straight",spruce(3,1)],
     alder:["straight",blob(2,3)]
   }[id];
   cfg.trunk_placer.type="minecraft:"+trunk+"_trunk_placer";
   cfg.foliage_placer=crown;
   json(d+"worldgen/configured_feature/"+id,tree);
 }
 json(d+"tags/worldgen/biome/regional_trees",{values:[
  "#strata:riparian","#strata:forest_margin","#minecraft:is_forest","#minecraft:is_taiga","#strata:savanna_flora","#minecraft:is_jungle",
  "minecraft:meadow","minecraft:grove","minecraft:windswept_forest","minecraft:cherry_grove"
 ]});
 json(d+"worldgen/configured_feature/regional_trees",{type:ns+"regional_trees",config:{}});
 json(d+"worldgen/placed_feature/regional_trees",{feature:ns+"regional_trees",placement:[]});
 json(d+"neoforge/biome_modifier/regional_trees",{type:"neoforge:add_features",biomes:"#strata:regional_trees",features:ns+"regional_trees",step:"vegetal_decoration"});
 return {names,compost};
}
