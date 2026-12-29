const jungle=["minecraft:jungle","minecraft:bamboo_jungle"];
const fringe=[...jungle,"minecraft:sparse_jungle"];
const species=[
 ["toucan","オオハシ","Toucan",fringe,4,2,"22202b fff2cd 382d3d ffb52b c84527"],
 ["sloth","ナマケモノ","Sloth",jungle,3,1,"867362 d3bc94 514237 2b211f e1d5ba"],
 ["tapir","バク","Tapir",fringe,2,2,"343039 bdb7aa 272531 e3ddd1 14111b"],
 ["poison_dart_frog","ヤドクガエル","Poison Dart Frog",jungle,4,2,"1c5ed6 68d9ed 112349 080e1a d0fcff"],
 ["blue_morpho","モルフォチョウ","Blue Morpho",fringe,4,3,"2282dd 55d4fe 212039 0d121f e5d7c2"]
];
export function rainforest({json,pixels,a,d,names}) {
 for(const [id,ja,en,biomes,weight,maxCount,palette] of species) {
  json(d+"neoforge/biome_modifier/"+id,{type:"neoforge:add_spawns",biomes,
   spawners:[{type:"strata:"+id,weight,minCount:maxCount>=3?2:1,maxCount}]});
  json(a+"models/item/"+id+"_spawn_egg",{parent:"minecraft:item/template_spawn_egg"});
  pixels("entity/"+id,palette,(x,y)=>1+((x>>2)+4*(y>>1))%5);
  for(const [lang,name] of [["ja_jp",ja],["en_us",en]]) {
   names[lang]["entity.strata."+id]=name;
   names[lang]["item.strata."+id+"_spawn_egg"]=name+(lang==="ja_jp"?"のスポーンエッグ":" Spawn Egg");
  }
 }
}
