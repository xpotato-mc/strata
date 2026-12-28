export function shelf({json,pixels,a,d,names}) {
 const fresh=["strata:upland_lake","strata:mountain_stream","strata:river_delta"];
 json("data/minecraft/tags/worldgen/biome/is_river",{values:fresh.slice(1)});
 const biomes=["strata:lagoon","strata:coral_reef"];
 json("data/minecraft/tags/worldgen/biome/is_ocean",{values:biomes});
 json("data/minecraft/tags/worldgen/biome/has_structure/ocean_ruin_warm",{values:biomes});
 json("data/minecraft/tags/worldgen/biome/is_overworld",{values:[...biomes,...fresh]});
 json(d+"tags/worldgen/biome/reef_waters",{values:["minecraft:warm_ocean",...biomes]});
 const block="strata:coral_sand",model="strata:block/coral_sand";
 for(const tag of ["block/sand","item/sand","block/mineable/shovel"])
   json("data/minecraft/tags/"+tag,{values:tag.endsWith("shovel")?["strata:riverbed",block]:[block]});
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
   ["upland_lake","山間湖","Upland Lake",0x38699a,0x163b58,.45],
   ["mountain_stream","渓流","Mountain Stream",0x4999aa,0x1e595c,.35],
   ["river_delta","河口三角州","River Delta",0x628a79,0x345545,.75]
 ]) {
   names.ja_jp["biome.strata."+id]=ja;
   names.en_us["biome.strata."+id]=en;
   json(d+"worldgen/biome/"+id,{
     has_precipitation:true,temperature:temp,downfall:.8,
     effects:{sky_color:0x80aeed,fog_color:0xc0d8ff,water_color:water,water_fog_color:fog},
     carvers:{air:ids("cave cave_extra_underground canyon")},
     features:[[],ids("lake_lava_underground lake_lava_surface"),ids("amethyst_geode"),
       ids("monster_room monster_room_deep"),[],[],ores,[],ids("spring_water spring_lava"),
       ids("seagrass_river"),ids("freeze_top_layer")],
     spawners:{water_ambient:[mob("salmon",5,1,4)],water_creature:[mob("squid",2,1,2)],
       underground_water_creature:[mob("glow_squid",10,4,6)],ambient:[mob("bat",10,8,8)],
       monster:[mob("spider",100,4,4),mob("zombie",95,4,4),mob("zombie_villager",5,1,1),
         mob("skeleton",100,4,4),mob("creeper",100,4,4),mob("slime",100,4,4),
         mob("enderman",10,1,4),mob("witch",5,1,1),mob("drowned",5,1,1)]},spawn_costs:{}
   });
 }
}
