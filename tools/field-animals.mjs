const woods=["minecraft:forest","minecraft:birch_forest","minecraft:old_growth_birch_forest",
 "minecraft:flower_forest","minecraft:taiga","strata:autumn_woods","strata:montane_forest"];
const streams=["minecraft:river","strata:mountain_stream","strata:upland_lake"];
const wet=["minecraft:swamp","minecraft:mangrove_swamp","strata:river_delta","strata:salt_marsh"];
const species=[
 ["eurasian_beaver","ヨーロッパビーバー","Eurasian Beaver",[...streams,"minecraft:swamp"],2,2,"79503a a57750 986544 48332c 191514 312121 f1dab4 503328"],
 ["saltwater_crocodile","イリエワニ","Saltwater Crocodile",["minecraft:mangrove_swamp","strata:river_delta"],1,1,"657342 b3ae75 778551 414f32 1c2316 39462d e2dcb6 59613b"],
 ["greater_flamingo","オオフラミンゴ","Greater Flamingo",["minecraft:mangrove_swamp","strata:salt_marsh","strata:river_delta"],2,3,"ffadab ffd2c9 ffc2be f76a79 2c2634 ff9588 ffe4ca de7374"],
 ["capybara","カピバラ","Capybara",["minecraft:swamp","minecraft:mangrove_swamp","strata:river_delta"],2,2,"a77345 cf9d64 b98752 865333 241820 57362a e1b67a 644330"],
 ["great_spotted_woodpecker","アカゲラ","Great Spotted Woodpecker",[...woods,"minecraft:old_growth_pine_taiga","minecraft:old_growth_spruce_taiga"],2,2,"22212a f3e3cb 191c24 d7342b 100e16 85817a f8f4e2 554d47"],
 ["japanese_tit","シジュウカラ","Japanese Tit",woods.filter(b=>b!=="strata:montane_forest"),3,3,"8b9748 ebdca5 212534 4c6475 111321 45404a f6f5df 384354"],
 ["ural_owl","フクロウ","Ural Owl",[...woods.filter(b=>b!=="minecraft:flower_forest"),"minecraft:dark_forest","minecraft:old_growth_spruce_taiga"],1,2,"81705d d3c7ac b8aa91 685446 16151c cca146 ede4c7 574333"],
 ["mallard","マガモ","Mallard",["minecraft:swamp","minecraft:river","strata:upland_lake"],4,3,"827d74 83492d 205f49 455a78 151915 eeb84c f0ede3 da8427"],
 ["red_crowned_crane","タンチョウ","Red-crowned Crane",["minecraft:swamp","strata:upland_lake"],1,2,"edede8 22252a f7f3ef 313238 17171b c2ae7e b12a29 394344"],
 ["black_tailed_gull","ウミネコ","Black-tailed Gull",["minecraft:beach","minecraft:stony_shore","strata:salt_marsh","strata:river_delta"],2,3,"e6ebed f7f4ee ebedea 657383 212332 f1ba40 ffffff d2a543"],
 ["brown_dipper","カワガラス","Brown Dipper",["strata:mist_gorge","strata:mountain_stream"],3,1,"50392e 684739 392d2a 332a29 141119 282524 74523c 605042"],
 ["common_kingfisher","カワセミ","Common Kingfisher",[...streams,...wet],2,1,"038ca7 f28a30 026486 1cb4ce 171822 34323c f8edcd e46129"],
 ["grey_heron","アオサギ","Grey Heron",[...streams,...wet],2,1,"7f90a2 d5dee1 e1e5e6 526379 161c27 e6ab3e faf4e7 a17b55"],
 ["eurasian_otter","カワウソ","Eurasian Otter",streams,2,2,"674131 b7906b 805539 513425 110f10 2f2223 e7cca1 38281e"],
 ["dragonfly","トンボ","Dragonfly",[...streams,...wet],2,2,"18677b 26888d 207368 94d9dc 223d36 324737 d7efda 0c4653"],
 ["firefly","ホタル","Firefly",wet,2,3,"312d28 26221d 772b1b 5b4c37 181610 562523 efff94 ccf542"]
];
export function fieldAnimals({json,pixels,a,d,names}) {
 for(const [id,ja,en,biomes,weight,maxCount,palette] of species) {
  json(d+"neoforge/biome_modifier/"+id,{type:"neoforge:add_spawns",biomes,
   spawners:[{type:"strata:"+id,weight,minCount:1,maxCount}]});
  json(a+"models/item/"+id+"_spawn_egg",{parent:"minecraft:item/template_spawn_egg"});
  pixels("entity/"+id,palette,(x,y)=>1+(x>>2)+4*((y>>1)%2));
  for(const [lang,name] of [["ja_jp",ja],["en_us",en]]) {
   names[lang]["entity.strata."+id]=name;
   names[lang]["item.strata."+id+"_spawn_egg"]=name+(lang==="ja_jp"?"のスポーンエッグ":" Spawn Egg");
  }
 }
}
