export function shelf({json,pixels,a,d,names}) {
 const caves=[
   ["limestone_caves","石灰岩洞","Limestone Caves",0x529cab,0x275564,.48],
   ["crystal_vault","巨大晶洞","Crystal Vault",0x6971bf,0x29254c,.36],
   ["subterranean_lake","地下湖","Subterranean Lake",0x266594,0x112e4e,.42],
   ["lava_tubes","溶岩洞","Lava Tubes",0x755451,0x332524,1.6],
   ["fungal_caves","菌類洞窟","Fungal Caves",0x547d70,0x183731,.72]
 ];
 const depths=caves.map(([id])=>"strata:"+id);
 json("data/c/tags/worldgen/biome/is_underground",{values:depths});
 const montane="strata:montane_forest";
 for(const site of ["village_taiga","trail_ruins","mineshaft"])
   json("data/minecraft/tags/worldgen/biome/has_structure/"+site,{replace:false,values:[montane]});
 const coastal=["strata:kelp_forest","strata:vent_field"];
 const fresh=["strata:upland_lake","strata:mountain_stream","strata:river_delta","strata:mist_gorge"];
 json("data/minecraft/tags/worldgen/biome/is_river",{values:fresh.slice(1)});
 const biomes=["strata:lagoon","strata:coral_reef"];
 json("data/minecraft/tags/worldgen/biome/is_ocean",{values:[...biomes,...coastal]});
 json("data/minecraft/tags/worldgen/biome/has_structure/ocean_ruin_warm",{values:biomes});
 json("data/minecraft/tags/worldgen/biome/is_overworld",{values:[...biomes,...fresh,...coastal,...depths,"strata:salt_marsh","strata:autumn_woods",montane]});
 json(d+"tags/worldgen/biome/reef_waters",{values:["minecraft:warm_ocean",...biomes]});
 json("data/minecraft/tags/worldgen/biome/is_forest",{values:["strata:autumn_woods",montane]});
 for(const tag of ["ocean_ruin_cold","shipwreck"]) json("data/minecraft/tags/worldgen/biome/has_structure/"+tag,{values:coastal});
 json("data/minecraft/tags/worldgen/biome/has_structure/buried_treasure",{values:["strata:salt_marsh"]});
 json("data/minecraft/tags/worldgen/biome/has_structure/shipwreck_beached",{values:["strata:salt_marsh"]});
 const block="strata:coral_sand",model="strata:block/coral_sand";
 for(const tag of ["block/sand","item/sand","block/mineable/shovel"])
   json("data/minecraft/tags/"+tag,{values:tag.endsWith("shovel")?["strata:riverbed","strata:peat","strata:floating_mat",block]:[block]});
 json(a+"blockstates/coral_sand",{variants:{"":{model}}});
 json(a+"models/block/coral_sand",{parent:"minecraft:block/cube_all",textures:{all:model}});
 json(a+"models/item/coral_sand",{parent:model});
 json(d+"loot_table/blocks/coral_sand",{type:"minecraft:block",pools:[{rolls:1,
   entries:[{type:"minecraft:item",name:block}],conditions:[{condition:"minecraft:survives_explosion"}]}]});
 pixels("block/coral_sand","c5b693 e1c7ac e9dcc3 f0e6cb f6efd8 fffae9",(x,y)=>{
   const k=((x*619+y*337+x*y*73)^((x+13*y)*131>>3))&255;
   return k<6?1:k<16?2:k<60?3:k<154?4:k<238?5:6;
 });
 for(const [lang,l,r,s] of [["ja_jp","ラグーン","珊瑚礁","サンゴ砂"],["en_us","Lagoon","Coral Reef","Coral Sand"]])
   Object.assign(names[lang],{"biome.strata.lagoon":l,"biome.strata.coral_reef":r,"block.strata.coral_sand":s});
 const mob=(type,weight,minCount,maxCount)=>({type:"minecraft:"+type,weight,minCount,maxCount});
 const ids=s=>s.split(" ").map(k=>"minecraft:"+k);
 const ores=ids("ore_dirt ore_gravel ore_granite_upper ore_granite_lower ore_diorite_upper ore_diorite_lower ore_andesite_upper ore_andesite_lower ore_tuff ore_coal_upper ore_coal_lower ore_iron_upper ore_iron_middle ore_iron_small ore_gold ore_gold_lower ore_redstone ore_redstone_lower ore_diamond ore_diamond_medium ore_diamond_large ore_diamond_buried ore_lapis ore_lapis_buried ore_copper underwater_magma disk_sand disk_clay disk_gravel");
 for(const reef of [false,true]) {
   json(d+"worldgen/biome/"+(reef?"coral_reef":"lagoon"),{
     has_precipitation:true,temperature:.9,downfall:.7,
     effects:{sky_color:0x78b5ff,fog_color:0xc0d8ff,water_color:reef?0x168ca9:0x38c9bc,water_fog_color:reef?0x065067:0x118981},
     carvers:{air:ids("cave cave_extra_underground canyon")},
     features:[[],ids("lake_lava_underground lake_lava_surface"),ids("amethyst_geode"),
       ids("monster_room monster_room_deep"),[],[],ores,[],ids("spring_water spring_lava"),
       ids(reef?"warm_ocean_vegetation seagrass_warm sea_pickle":"seagrass_warm sea_pickle"),ids("freeze_top_layer")],
     spawners:{water_ambient:[mob("tropical_fish",25,3,6),mob("pufferfish",8,1,2)],
       water_creature:[mob("squid",6,1,3),mob("dolphin",2,1,2)],
       underground_water_creature:[mob("glow_squid",10,4,6)],ambient:[mob("bat",10,8,8)],
       monster:[mob("spider",100,4,4),mob("zombie",95,4,4),mob("zombie_villager",5,1,1),
         mob("skeleton",100,4,4),mob("creeper",100,4,4),mob("slime",100,4,4),
         mob("enderman",10,1,4),mob("witch",5,1,1),mob("drowned",5,1,1)]},spawn_costs:{}
   });
 }
 for(const [id,ja,en,water,fog,temp] of [
   ...caves,
   ["salt_marsh","塩性湿地","Salt Marsh",0x638570,0x384d37,.65],
   ["kelp_forest","コンブ林","Kelp Forest",0x27768b,0x0c3942,.32],
   ["montane_forest","山地針葉樹林","Montane Forest",0x3d7791,0x243f51,.26],
   ["autumn_woods","紅葉混交林","Autumn Woods",0x4680ab,0x223f64,.56],
   ["vent_field","熱水噴出域","Vent Field",0x214164,0x09152a,.2],
   ["upland_lake","山間湖","Upland Lake",0x38699a,0x163b58,.45],
   ["mist_gorge","瀑布峡谷","Mist Gorge",0x368e91,0x174d51,.62],
   ["mountain_stream","渓流","Mountain Stream",0x4999aa,0x1e595c,.35],
   ["river_delta","河口三角州","River Delta",0x628a79,0x345545,.75]
 ]) {
   const underground=depths.includes("strata:"+id);
   const dry=underground||id==="vent_field"||id==="autumn_woods"||id==="montane_forest";
   names.ja_jp["biome.strata."+id]=ja;
   names.en_us["biome.strata."+id]=en;
   json(d+"worldgen/biome/"+id,{
     has_precipitation:id!=="lava_tubes",temperature:temp,downfall:id==="lava_tubes"?0:id==="mist_gorge"?1:.8,
     effects:{sky_color:0x80aeed,fog_color:0xc0d8ff,water_color:water,water_fog_color:fog},
     carvers:{air:ids("cave cave_extra_underground canyon")},
     features:[[],ids("lake_lava_underground lake_lava_surface"),ids("amethyst_geode"),
       ids("monster_room monster_room_deep"),[],[],ores,[],ids("spring_water spring_lava"),
       dry?[]:ids(id==="kelp_forest"?"kelp_cold":"seagrass_river"),ids("freeze_top_layer")],
     spawners:{water_ambient:dry?[]:[mob("salmon",5,1,4)],
       water_creature:dry?[]:[mob("squid",2,1,2)],
       creature:(id==="autumn_woods"||id==="montane_forest")?[mob("fox",4,1,2),mob("rabbit",5,2,3),mob("wolf",2,2,3)]:[],
       underground_water_creature:[mob("glow_squid",10,4,6)],ambient:[mob("bat",10,8,8)],
       monster:[mob("spider",100,4,4),mob("zombie",95,4,4),mob("zombie_villager",5,1,1),
         mob("skeleton",100,4,4),mob("creeper",100,4,4),mob("slime",100,4,4),
         mob("enderman",10,1,4),mob("witch",5,1,1),mob("drowned",5,1,1)]},spawn_costs:{}
   });
 }
}
