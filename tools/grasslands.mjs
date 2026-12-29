const plains=["minecraft:plains","minecraft:sunflower_plains","minecraft:meadow"];
const savanna=["minecraft:savanna","minecraft:savanna_plateau","minecraft:windswept_savanna"];
const species=[
 ["musk_ox","ジャコウウシ","Musk Ox",["minecraft:snowy_plains","minecraft:snowy_slopes","minecraft:grove"],2,2,"554336 312824 977256 e0c597 19191c"],
 ["arctic_fox","ホッキョクギツネ","Arctic Fox",["minecraft:snowy_plains","minecraft:snowy_taiga","minecraft:grove","minecraft:snowy_slopes","minecraft:jagged_peaks"],1,1,"e7ebed a6b5c6 fffff7 cad6dd 25303c"],
 ["chamois","シャモア","Chamois",["minecraft:meadow","minecraft:windswept_hills","minecraft:stony_peaks","strata:montane_forest"],2,2,"a67b4f 47352a ebdcb5 704e38 231e19"],
 ["snow_leopard","ユキヒョウ","Snow Leopard",["minecraft:jagged_peaks","minecraft:stony_peaks","minecraft:windswept_hills","strata:montane_forest"],1,1,"bcb8ae 787773 f4efe2 dad6cb 403c3c"],
 ["brown_bear","ヒグマ","Brown Bear",["minecraft:taiga","minecraft:old_growth_spruce_taiga","minecraft:old_growth_pine_taiga","strata:montane_forest"],1,1,"73503b 543529 b58b60 956746 241d1a"],
 ["moose","ヘラジカ","Moose",["minecraft:taiga","minecraft:old_growth_spruce_taiga","minecraft:swamp","strata:montane_forest"],2,1,"624438 412c26 b5a28b e3bf83 251d1c"],
 ["european_bison","ヨーロッパバイソン","European Bison",["minecraft:forest","minecraft:birch_forest","strata:autumn_woods"],2,2,"80583b 493028 65412e e1cd9b 231917"],
 ["leopard","ヒョウ","Leopard",["minecraft:jungle","minecraft:sparse_jungle","minecraft:forest","strata:autumn_woods"],1,1,"d79138 613c27 f4dfbb ecb75d 291f1b"],
 ["bison","アメリカバイソン","American Bison",plains,6,3,"654331 382723 493126 e8d7af 151415"],
 ["european_hare","ヤブノウサギ","European Hare",plains,5,2,"a87e59 eee0cd 805940 ce9380 241e1a"],
 ["red_fox","アカギツネ","Red Fox",plains,1,1,"c45226 ffe9ce 382626 fcc98e 211b1b"],
 ["zebra","シマウマ","Zebra",savanna,7,4,"eae5da 272426 bbb6a8 ecdcc2 18151a"],
 ["thomsons_gazelle","トムソンガゼル","Thomson's Gazelle",savanna,7,4,"c99559 342721 f3e7ce 664435 181513"],
 ["giraffe","キリン","Giraffe",savanna,3,2,"eac17b 985227 d09040 f3dfbf 221912"],
 ["african_elephant","アフリカゾウ","African Elephant",savanna,3,2,"928a80 766f69 aaa196 e7debe 201f1d"],
 ["lion","ライオン","Lion",savanna,1,2,"c38a45 704127 a16b33 e9ce9e 201714"],
 ["spotted_hyena","ブチハイエナ","Spotted Hyena",savanna,1,2,"9c7951 503b2c 745336 bf9a60 1e1a16"],
 ["cheetah","チーター","Cheetah",savanna,1,1,"d9a355 2b241e e0bf84 f7e5bd 161615"]
];
export function grasslands({json,pixels,a,d,names}) {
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
