import {strand} from "./strand.mjs";
import {shelf} from "./shelf.mjs";
const species=[
 ["blind_cavefish","ブラインドケーブフィッシュ","Blind Cavefish","f0cec4 cc8783 fde6db b98880 dfaca7","cave_waters",3,1,2],
 ["olm","ホライモリ","Olm","f6dbce eab4ac fff1e2 b47879 e15d74","cave_waters",1,1,1],
 ["blue_shark","ヨシキリザメ","Blue Shark","456688 1e426c e0ebed 0c2137 597c98","pelagic_waters"],
 ["red_stingray","アカエイ","Red Stingray","9c694b 684637 edd8b6 1c1614 b98056","inshore_waters"],
 ["moon_jelly","ミズクラゲ","Moon Jelly","b2d7e6 759ebc e4f3f4 a588be c6b6ed","inshore_waters"],
 ["hawksbill","タイマイ","Hawksbill Turtle","9e6634 503728 f1d489 241c17 847243","inshore_waters"],

 ["ayu","アユ","Ayu","97a678 435946 e3deb4 162215 ffd74d","river_waters"],
 ["japanese_eel","ニホンウナギ","Japanese Eel","4c5144 323834 e7d6a3 13171a 967d54","river_waters"],
 ["flathead_mullet","ボラ","Flathead Grey Mullet","99adaf 526773 d3e0df 1e242a 849fa1","estuary_waters"],
 ["yellowfin_goby","マハゼ","Yellowfin Goby","a78e66 5b4e3a e1c899 1d1820 e4ac46","estuary_waters"],
 ["brackish_clam","ヤマトシジミ","Japanese Basket Clam","534639 302928 aa9170 17181a 766550","estuary_waters"],
 ["japanese_sardine","マイワシ","Japanese Sardine","718f9f 22486a dce9eb 112438 63849d","pelagic_waters"],

 ["clownfish","カクレクマノミ","Ocellaris Clownfish","ed7022 2a211d fff9da 161923 fa952a","reef_waters",4,2,4],
 ["blue_tang","ナンヨウハギ","Blue Tang","2660db 162549 2048a3 101721 f9db3c","reef_waters",3,2,4],
 ["bigfin_reef_squid","アオリイカ","Bigfin Reef Squid","ad735b 89574c fbe2b3 152c34 f7cd88","coastal_waters",2,1,2],
 ["common_octopus","マダコ","Common Octopus","a94636 79342b ffd298 241829 ffb780","coastal_waters",1,1,1],
 ["blue_doris","アオウミウシ","Blue Sea Slug","264dc9 f7d435 f18b23 161c3f ddf5fe","coastal_waters",2,1,2],
 ["shore_crab","イソガニ","Asian Shore Crab","61433c b35437 f99a51 17141c b57746","coastal_waters",2,1,3],
 ["cleaner_shrimp","スカンクシュリンプ","Skunk Cleaner Shrimp","e23424 f19a54 fffde7 241827 e15c2f","reef_waters",2,1,3],
 ["white_spotted_char","イワナ","White-spotted Char","586756 394335 f4e6ba 19181b e78b33","stream_waters"],
 ["masu_salmon","ヤマメ","Masu Salmon","94a7a2 526778 3e4352 171a1d ef9682","stream_waters"],
 ["stream_crab","サワガニ","Japanese Freshwater Crab","882f21 ea8443 ffcb86 241914 a83220","stream_waters"],
 ["common_carp","コイ","Common Carp","946938 58422e dfac61 201813 b65932","still_waters"],
 ["crucian_carp","フナ","Crucian Carp","838573 475956 cfc5a2 1d2025 a8ab8e","still_waters"],
 ["pond_smelt","ワカサギ","Pond Smelt","83bac6 407490 e6f7ed 102933 bbb692","still_waters"],
 ["pacific_herring","ニシン","Pacific Herring","859dac 21435c d8e5e9 101a25 527287","cold_waters"],
 ["lanternfish","ハダカイワシ","Lanternfish","435169 253345 829fa9 081424 84efdf","abyssal_waters"],
 ["pacific_viperfish","ホウライエソ","Pacific Viperfish","344059 1b2236 98b8ca 060a12 d6f9dd","abyssal_waters"],
 ["grenadier","ソコダラ","Grenadier","6e7078 494856 a9a49e 161421 938f8c","abyssal_waters"],
 ["footballfish","チョウチンアンコウ","Footballfish","403448 291e39 c7ffd0 101120 f4dece","abyssal_waters"],
 ["giant_isopod","ダイオウグソクムシ","Giant Isopod","887988 594b60 d4bcb6 171420 a98f90","abyssal_waters"]
];
export function marine({json,pixels,a,d,names}) {
 strand({json,pixels,a,d,names});
 wildlife({json,pixels,a,d,names});
 shelf({json,pixels,a,d,names});
 json(d+"tags/worldgen/biome/coastal_waters",{values:["#strata:reef_waters","minecraft:lukewarm_ocean","minecraft:ocean"]});
 for(const [name,values] of Object.entries({
   cave_waters:["minecraft:lush_caves","minecraft:dripstone_caves","strata:subterranean_lake","strata:limestone_caves"],
   stream_waters:["strata:mist_gorge","strata:mountain_stream","minecraft:frozen_river"],
   river_waters:["minecraft:river"],
   estuary_waters:["strata:river_delta","strata:salt_marsh"],
   inshore_waters:["strata:lagoon","minecraft:ocean","minecraft:lukewarm_ocean"],
   pelagic_waters:["minecraft:deep_ocean","minecraft:deep_lukewarm_ocean"],
   still_waters:["strata:upland_lake","minecraft:swamp"],
   cold_waters:["strata:kelp_forest","minecraft:cold_ocean","minecraft:deep_cold_ocean","minecraft:frozen_ocean","minecraft:deep_frozen_ocean"],
   abyssal_waters:["#minecraft:is_ocean"]
 })) json(d+"tags/worldgen/biome/"+name,{values});
 for(const [id,ja,en,palette,tag,weight,minCount,maxCount] of species) {
   pixels("entity/"+id,palette,(x,y)=>1+((x>>2)+4*(y>>1))%5);
   pixels("item/"+id+"_bucket",palette+" 444756 898da2 dbe1ed 489ac7",(x,y)=>{
     if(y<3||y>14)return 0;
     const r=Math.abs(x-7.5),w=y<6?6:y<11?5:4;
     if(r>w)return 0;
     if(r>w-1||y===14)return 6;
     if(y===3||y===6)return 8;
     if(y<6)return 9;
     if(y>=8&&y<=12&&r<3)return y===8||y===12?2:x===6&&y===10?4:x===9?3:1;
     return x<6?8:7;
   });
   json(a+"models/item/"+id+"_bucket",{parent:"minecraft:item/generated",textures:{layer0:"strata:item/"+id+"_bucket"}});
   json(a+"models/item/"+id+"_spawn_egg",{parent:"minecraft:item/template_spawn_egg"});
   for(const [lang,title] of [["ja_jp",ja],["en_us",en]]) {
     names[lang]["entity.strata."+id]=title;
     names[lang]["item.strata."+id+"_bucket"]=lang==="ja_jp"?title+"入りバケツ":"Bucket of "+title;
     names[lang]["item.strata."+id+"_spawn_egg"]=lang==="ja_jp"?title+"のスポーンエッグ":title+" Spawn Egg";
   }
   if(weight!=null) json(d+"neoforge/biome_modifier/"+id,{type:"neoforge:add_spawns",biomes:"#strata:"+tag,
       spawners:[{type:"strata:"+id,weight,minCount,maxCount}]});
 }
 json(d+"worldgen/configured_feature/reef_garden",{type:"strata:reef_garden",config:{}});
 json(d+"worldgen/placed_feature/reef_garden",{feature:"strata:reef_garden",placement:[{type:"minecraft:rarity_filter",chance:3}]});
 json(d+"neoforge/biome_modifier/reef_garden",{type:"neoforge:add_features",biomes:"#strata:reef_waters",features:"strata:reef_garden",step:"vegetal_decoration"});
}

function wildlife({json,pixels,a,d,names}) {
 for(const [id,ja,en,colors,biomes,weight=5] of [
  ["fiddler_crab","シオマネキ","Fiddler Crab","b94228 f2ac56 ffe5a1 1d1516 763123",["salt_marsh","river_delta"]],
  ["mudskipper","トビハゼ","Mudskipper","725b40 958456 65d3d5 141517 b48655",["salt_marsh","river_delta"]],
  ["hedgehog", "ハリネズミ", "Hedgehog", "64503e 998468 e8cfa2 211b18 46372e", ["minecraft:plains", "minecraft:sunflower_plains", "minecraft:meadow"], 2],
  ["field_grasshopper", "トノサマバッタ", "Migratory Locust", "768939 9eb548 d1d473 211e1a 465629", ["minecraft:plains", "minecraft:sunflower_plains", "minecraft:meadow"], 3],
  ["tree_frog", "ニホンアマガエル", "Japanese Tree Frog", "629949 97cf53 e4dda9 1e251b 376538", ["minecraft:swamp", "minecraft:mangrove_swamp", "river_delta"], 2],
  ["marsh_cricket", "湿地のコオロギ", "Marsh Cricket", "514734 897143 bca467 100f0b 322817", ["minecraft:swamp", "minecraft:mangrove_swamp", "river_delta"], 3],
  ["rock_ptarmigan", "ライチョウ", "Rock Ptarmigan", "c2b7a5 77624b f0eee4 282425 c64431", ["minecraft:meadow", "minecraft:windswept_hills", "minecraft:stony_peaks", "montane_forest"], 2],
  ["alpine_grasshopper", "高山のバッタ", "Alpine Grasshopper", "756747 a29666 d4b67d 2c2721 543d29", ["minecraft:meadow", "minecraft:windswept_hills", "minecraft:stony_peaks", "montane_forest"], 3],
  ["stoat", "オコジョ", "Stoat", "eeeae0 ccbda9 fffbf3 29252a 786259", ["minecraft:snowy_plains", "minecraft:snowy_taiga", "minecraft:grove", "minecraft:snowy_slopes"], 2],
  ["lemming", "レミング", "Lemming", "937144 db9c54 f6dfbb 211814 553629", ["minecraft:snowy_plains", "minecraft:snowy_taiga", "minecraft:grove", "minecraft:snowy_slopes"], 3],
  ["fennec", "フェネック", "Fennec Fox", "d6a263 eec389 fff0cd 362321 ad6950", ["minecraft:desert", "minecraft:badlands", "minecraft:eroded_badlands"], 2],
  ["desert_locust", "サバクトビバッタ", "Desert Locust", "b98b32 dcbc54 f2dd8b 281d17 885438", ["minecraft:desert", "minecraft:badlands", "minecraft:eroded_badlands"], 3],
  ["cave_salamander", "洞窟サンショウウオ", "Cave Salamander", "84534c b77a62 edc892 201718 4e383c", ["minecraft:lush_caves", "minecraft:dripstone_caves","strata:fungal_caves","strata:subterranean_lake"], 1],
  ["cave_ground_beetle","メクラチビゴミムシ","Cave Ground Beetle","bb7445 ffdaa1 e5af77 78462e 915832",["minecraft:lush_caves","minecraft:dripstone_caves","strata:limestone_caves","strata:crystal_vault","strata:lava_tubes"],1],
  ["greater_horseshoe_bat","キクガシラコウモリ","Greater Horseshoe Bat","705243 a7896c 402e2d 20181d dbab88",["minecraft:dripstone_caves","strata:limestone_caves","strata:crystal_vault"],2],
  ["little_brown_bat","トビイロホオヒゲコウモリ","Little Brown Bat","483637 88655a 30252d 17151a c7917a",["minecraft:lush_caves","strata:fungal_caves","strata:subterranean_lake"],2],
  ["cave_cricket", "カマドウマ", "Cave Cricket", "846045 b1855e d5ab7a 211610 533424", ["minecraft:lush_caves", "minecraft:dripstone_caves","strata:fungal_caves","strata:limestone_caves"], 1],
  ["wild_boar","イノシシ","Wild Boar","573c30 765342 f4dba6 1c1614 36261f",["autumn_woods","minecraft:forest","minecraft:dark_forest"],2],
  ["raccoon_dog","タヌキ","Raccoon Dog","886e54 aa8860 e3caa3 110f10 382c29",["autumn_woods","minecraft:forest","minecraft:birch_forest"],2],
  ["large_japanese_field_mouse","アカネズミ","Large Japanese Field Mouse","935630 b6784e f1dcbb 161218 db977d",["autumn_woods","montane_forest","minecraft:forest","minecraft:taiga"],2],
  ["rhinoceros_beetle","カブトムシ","Japanese Rhinoceros Beetle","411f18 6e3924 9b6847 211616 28170f",["autumn_woods","minecraft:forest","minecraft:dark_forest"],3],
  ["sawtooth_stag_beetle","ノコギリクワガタ","Sawtooth Stag Beetle","3d221e 804637 673425 251511 281716",["autumn_woods","minecraft:forest","minecraft:birch_forest"],3],
  ["red_squirrel","リス","Red Squirrel","933610 cb6b35 f7dfbb 1b100a 6e2815",["autumn_woods","montane_forest","minecraft:taiga","minecraft:forest"],3],
  ["sika_deer","ニホンジカ","Sika Deer","96502a b16b3e ffebca 24180e 593624",["autumn_woods","minecraft:forest","minecraft:birch_forest"],3],
  ["japanese_serow","ニホンカモシカ","Japanese Serow","534e48 9d9385 e2dcca 171616 393737",["autumn_woods","mountain_stream","montane_forest"]],
  ["sea_urchin","ウニ","Sea Urchin","251635 583264 885484 141021 673755",["kelp_forest"]],
  ["vent_crab","ユノハナガニ","Vent Crab","ddd8d0 f3e9dc c17668 382325 aa7262",["vent_field"]]
 ]) {
   pixels("entity/"+id,colors,(x,y)=>1+((x>>2)+4*(y>>1))%5);
   json(a+"models/item/"+id+"_spawn_egg",{parent:"minecraft:item/template_spawn_egg"});
   names.ja_jp["entity.strata."+id]=ja;
   names.en_us["entity.strata."+id]=en;
   names.ja_jp["item.strata."+id+"_spawn_egg"]=ja+"のスポーンエッグ";
   names.en_us["item.strata."+id+"_spawn_egg"]=en+" Spawn Egg";
   json(d+"neoforge/biome_modifier/"+id,{type:"neoforge:add_spawns",biomes:biomes.map(x=>x.includes(":")?x:"strata:"+x),
     spawners:[{type:"strata:"+id,weight,minCount:1,maxCount:2}]});
 }
}
