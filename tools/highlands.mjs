const ridges=["minecraft:stony_peaks","minecraft:jagged_peaks","minecraft:windswept_hills","minecraft:windswept_gravelly_hills"];
const species=[
 ["golden_eagle","イヌワシ","Golden Eagle",[...ridges,"strata:mist_gorge"],1,1,"533928 c38a45 322620 e6b546 191716"],
 ["alpine_ibex","アルプスアイベックス","Alpine Ibex",[...ridges,"minecraft:meadow","strata:montane_forest"],3,2,"98836e 554638 675444 e3d6bb 1d1917"],
 ["pika","ナキウサギ","Pika",[...ridges,"minecraft:meadow","strata:montane_forest"],3,2,"a88767 e3cbab 84684e c49c83 211c1a"],
 ["reindeer","トナカイ","Reindeer",["minecraft:snowy_plains","minecraft:snowy_taiga","minecraft:grove","minecraft:snowy_slopes","strata:montane_forest"],3,3,"75614f e4daca 433b32 b59a72 211d1a"]
];
export function highlands({json,pixels,a,d,names}) {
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
