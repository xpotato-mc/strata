import {wetlands} from "./wetlands.mjs";
import {grasslands} from "./grasslands.mjs";
import {highlands} from "./highlands.mjs";
import {rainforest} from "./rainforest.mjs";
import {vents} from "./vents.mjs";
import {treeDetails} from "./tree-details.mjs";
import {masonry} from "./masonry.mjs";
import {carpentry} from "./carpentry.mjs";
import {geology} from "./geology.mjs";
import {joinery} from "./joinery.mjs";
import {fittings} from "./fittings.mjs";
import {marine} from "./marine.mjs";
import {fieldAnimals} from "./field-animals.mjs";
import {stands,litter} from "./stands.mjs";
import {trees,forests} from "./trees.mjs";
import {flora} from "./flora.mjs";
import {mkdirSync,readFileSync,writeFileSync} from "node:fs";
import {crc32,deflateSync} from "node:zlib";
import {strict as assert} from "node:assert";
const base=new URL("../src/main/resources/",import.meta.url);
const root=new URL("assets/strata/textures/",base);
const check=process.argv.includes("--check");
function uint(n) {
  const b = Buffer.alloc(4);
  b.writeUInt32BE(n);
  return b;
}
function chunk(tag, data = Buffer.alloc(0)) {
  const payload = Buffer.concat([Buffer.from(tag), data]);
  return Buffer.concat([uint(data.length), payload, uint(crc32(payload))]);
}
function emit(path,pixels,width=16,height=16) {
  assert.equal(pixels.length,width*height);
  const stride=width*4+1, rows=Buffer.alloc(height*stride);
  pixels.forEach((color,i)=>{
    assert.ok(Number.isInteger(color));
    rows.writeUInt32BE(color,1+i*4+Math.floor(i/width));
  });
  const png=Buffer.concat([Buffer.from("89504e470d0a1a0a","hex"),
    chunk("IHDR",Buffer.concat([uint(width),uint(height),Buffer.from([8,6,0,0,0])])),
    chunk("IDAT",deflateSync(rows,{level:0})),chunk("IEND")]);
  const file=path.startsWith("../") ? new URL("../"+path.replace(/^(\.\.\/)+/,"")+".png",import.meta.url) : new URL(path+".png",root);
  if(check) assert.ok(readFileSync(file).equals(png),path);
  else {
    mkdirSync(new URL(".",file),{recursive:true});
    writeFileSync(file,png);
  }
}
function json(path,obj){
  const file=new URL(path+".json",base), content=JSON.stringify(obj,null,2)+"\n";
  if(check){
    const actual=readFileSync(file,"utf8");
    if(actual!==content){
      const lines=actual.split("\n"),expected=content.split("\n");
      let i=0;
      while(lines[i]===expected[i])i++;
      assert.fail(`${path}.json:${i+1} differs from generator. Run node tools/wood.mjs and review the diff.\nCommitted: ${lines[i]?.slice(0,180)}\nGenerated: ${expected[i]?.slice(0,180)}`);
    }
  }
  else {mkdirSync(new URL(".",file),{recursive:true});writeFileSync(file,content);}
}
const pixels=(path,palette,draw,width=16,height=16)=>{
  const colors=[0,...palette.split(" ").map(x=>parseInt(x+"ff",16))];
  emit(path,Array.from({length:width*height},(_,i)=>colors[draw(i%width,Math.floor(i/width))]),width,height);
};
const wood="392621 56392c 78503a 965e3c b37d50 d39c64 ebc483";
const id="ubame_oak", log=id+"_log", leaf=id+"_leaves", plank=id+"_planks", sap=id+"_sapling";
const hash=(x,y)=>((x*729+y*319+x*y*131)^((y*83+x*83)>>2))&255;
pixels("block/"+log,"2a2121 43302c 5d4031 795441 937258",(x,y)=>{
  const k=(x+(y>8&&x<7?1:0))%16;
  return hash(x,y)<32?2:1+"1321013232130213".charCodeAt(k)-48+(hash(k,y>>2)>205?1:0);
});
pixels("block/"+log+"_top",wood,(x,y)=>{
  const r=Math.hypot(x-7.2,(y-8)*.94);
  return r>7.3?2:r<1.2?3:Math.floor(r*1.8)%3===0?4:6-(hash(x,y)<60?1:0);
});
pixels("block/"+plank,wood,(x,y)=>y%4===3?2:(x+(y>>2)*7)%16===0?3:4+(hash(x>>1,y)%2)+(y%4===0?1:0));
pixels("block/"+leaf,"152e21 1d432b 2a5a32 48713c 719346 98ad52",(x,y)=>{
  const k=hash(x,y), v=hash((x+(y%3))>>1,y>>1);
  return k<38?0:Math.max(1,Math.min(6,1+(v%4)+(k%3)-(y%2)));
});
for(const [path,rows,colors] of [
  ["block/"+sap,["         45","  34    453"," 3543  343","  343 23   45","   3322   453","     12  343","  54  22 32"," 3453 122","  3332 2  43","     222 343","   43 1233","   33212","      12","      12","     1221","     1  1"],"452d20 795038 2d522c 578437 9dbd4f"],
  ["item/acorn",["          1","         13","       1111","     123231","    13232431","   123242321","   111232321","   16511121","   16544311","   1544431","   1444331","    14331","    1331","     11","     1",""],"382619 65422a 86532b b67332 e6a94d f6d689"]
])pixels(path,colors,(x,y)=>Number(rows[y][x]||0));

const ns="strata:",a="assets/strata/",d="data/strata/",m=ns+"block/";
for (const b of [log,leaf,sap,plank]){
  const model=m+b;
  json(a+"blockstates/"+b,{variants:b===log?{"axis=y":{model},"axis=x":{model,x:90,y:90},"axis=z":{model,x:90}}:{"":{model}}});
  json(a+"models/block/"+b,b===log?{parent:"minecraft:block/cube_column",textures:{end:model+"_top",side:model}}:
    b===sap?{parent:"minecraft:block/cross",render_type:"minecraft:cutout",textures:{cross:model}}:
    {parent:"minecraft:block/cube_all",...(b===leaf?{render_type:"minecraft:cutout_mipped"}:{}),textures:{all:model}});
  json(a+"models/item/"+b,b===sap?{parent:"minecraft:item/generated",textures:{layer0:model}}:{parent:model});
  const item=name=>({type:"minecraft:item",name});
  const survive={condition:"minecraft:survives_explosion"};
  const shears={condition:"minecraft:match_tool",predicate:{items:"minecraft:shears"}};
  const silk={condition:"minecraft:match_tool",predicate:{predicates:{"minecraft:enchantments":[{enchantments:"minecraft:silk_touch",levels:{min:1}}]}}};
  const intact={condition:"minecraft:any_of",terms:[shears,silk]};
  const pool=(name,conditions)=>({rolls:1,entries:[item(ns+name)],conditions});
  const chance=value=>({condition:"minecraft:random_chance",chance:value});
  const loose=[{condition:"minecraft:inverted",term:intact},survive];
  json(d+"loot_table/blocks/"+b,{type:"minecraft:block",pools:b===leaf?
    [pool(leaf,[intact]),pool(sap,[...loose,chance(.075)]),pool("acorn",[...loose,chance(.045)])]:[pool(b,[survive])]});
}
json(a+"models/item/acorn",{parent:"minecraft:item/generated",textures:{layer0:"strata:item/acorn"}});
const state=(b,Properties)=>({Name:ns+b,Properties});
const provider=s=>({type:"minecraft:simple_state_provider",state:s});
json(d+"worldgen/configured_feature/"+id,{type:"minecraft:tree",config:{
  trunk_provider:provider(state(log,{axis:"y"})),trunk_placer:{type:"minecraft:straight_trunk_placer",base_height:4,height_rand_a:1,height_rand_b:1},
  foliage_provider:provider(state(leaf,{distance:"7",persistent:"false",waterlogged:"false"})),
  foliage_placer:{type:"minecraft:blob_foliage_placer",radius:2,offset:0,height:3},
  minimum_size:{type:"minecraft:two_layers_feature_size",limit:1,lower_size:0,upper_size:1},
  dirt_provider:provider({Name:"minecraft:dirt"}),ignore_vines:true,force_dirt:false,decorators:[]}});
json(d+"worldgen/placed_feature/"+id,{feature:ns+"wild_"+id,placement:[
  {type:"minecraft:rarity_filter",chance:10},{type:"minecraft:in_square"},
  {type:"minecraft:heightmap",heightmap:"OCEAN_FLOOR"},
  {type:"minecraft:block_predicate_filter",predicate:{type:"minecraft:would_survive",state:state(sap,{stage:"0"})}},
  {type:"minecraft:biome"}]});
json(d+"tags/worldgen/biome/has_ubame_oak",{values:["minecraft:forest","minecraft:windswept_forest","minecraft:flower_forest"]});
json(d+"neoforge/biome_modifier/"+id,{type:"neoforge:add_features",biomes:"#strata:has_ubame_oak",features:ns+id,step:"vegetal_decoration"});
json("data/neoforge/loot_modifiers/global_loot_modifiers",{replace:false,entries:["strata:oak_drops"]});
json(d+"loot_modifiers/oak_drops",{type:"strata:oak_drops",conditions:[{condition:"minecraft:any_of",terms:
  ["oak_leaves","dark_oak_leaves"].map(b=>({condition:"neoforge:loot_table_id",loot_table_id:"minecraft:blocks/"+b}))}]});
pixels("block/twig_nest",wood,(x,y)=>{
  const thread=(y*3+Math.floor(x/3)+(x>9?2:0))%7;
  return 1+((x+2*y)%11<2?4:thread<2?1:thread<5?3:2)+(hash(x,y)>214?1:0);
});
const nest=ns+"block/twig_nest";
json(a+"blockstates/twig_nest",{variants:{"":{model:nest}}});
json(a+"models/block/twig_nest",{parent:"minecraft:block/block",textures:{particle:nest,twig:nest},
  elements:[[[2,0,2],[14,2,14]],[[2,2,2],[14,4,4]],[[2,2,12],[14,4,14]],
    [[2,2,4],[4,4,12]],[[12,2,4],[14,4,12]]].map(([from,to])=>({from,to,
      faces:Object.fromEntries(["down","up","north","south","west","east"].map(k=>[k,{texture:"#twig"}]))}))});
json(d+"loot_table/blocks/twig_nest",{type:"minecraft:block",pools:[{rolls:1,
  entries:[{type:"minecraft:item",name:"minecraft:stick"}],conditions:[{condition:"minecraft:survives_explosion"}]}]});
const details=treeDetails({json,pixels,a,d,ns,hash});
const wild=flora({pixels,json,ns,a,d,m});
const woods=forests({pixels,json,ns,a,d,base,hash});
geology({json,pixels,a,d,names:woods.names,hash});
vents({json,pixels,a,d,names:woods.names,hash});
wetlands({json,pixels,a,d,names:woods.names,hash});
grasslands({json,pixels,a,d,names:woods.names});
highlands({json,pixels,a,d,names:woods.names});
rainforest({json,pixels,a,d,names:woods.names});
const join=joinery({json,pixels,a,d,ns,names:woods.names,hash});
carpentry({json,pixels,a,d,ns,names:woods.names,hash,axe:join.axe});
marine({json,pixels,a,d,names:woods.names});
fieldAnimals({json,pixels,a,d,names:woods.names});
const stone=masonry({json,pixels,a,d,names:woods.names,hash});
fittings({json,a,d,names:woods.names,stone});
litter({json,pixels,a,d,ns,...woods});
for(const [code,stem,names] of [["ja_jp","ウバメガシの",["原木","板材","葉","苗木","ドングリ"]],["en_us","Ubame Oak ",["Log","Planks","Leaves","Sapling","Acorn"]]]){
  const l={"item.strata.acorn":names[4]};
  [log,plank,leaf,sap].forEach((b,i)=>l["block.strata."+b]=stem+names[i]);
  l["block.strata.riverbed"]=code==="ja_jp"?"河床の砂利":"Riverbed Gravel";
  l["generator.strata.continents"]=code==="ja_jp"?"Strata 大陸と深海":"Strata Continents";
  l["generator.strata.tall_watershed"]=code==="ja_jp"?"Strata 大陸と深海・新水系（高度拡張）":"Strata Watershed Continents (Extended Height)";
  l["generator.strata.watershed_continents"]=code==="ja_jp"?"Strata 大陸と深海・新水系（実験用）":"Strata Watershed Continents (Experimental)";
  json(a+"lang/"+code,{
    "block.strata.river_pebbles":code==="ja_jp"?"川原の小石":"River Pebbles",
    "generator.strata.river_lab_v17":code==="ja_jp"?"Strata 河川試験 V17（実験用）":"Strata River Lab V17 (Experimental)",
    "block.strata.twig_nest":code==="ja_jp"?"小枝の巣":"Twig Nest",...l,...details.names[code],...wild.names[code],...woods.names[code]});
}
const all=[id,...trees.map(t=>t[0])];
stands({base,json,d,all,ns});
for(const [tag,suffix] of [["logs_that_burn","_log"],["planks","_planks"],["leaves","_leaves"],["saplings","_sapling"],["mineable/axe","_log"],["mineable/hoe","_leaves"]]){
  for(const type of tag.includes("/")?["block"]:["block","item"])
    json("data/minecraft/tags/"+type+"/"+tag,{values:[...(tag==="mineable/axe"?[...join.axe,...details.axe]:tag==="logs_that_burn"?join.logs:[]),...(tag==="mineable/axe"?["strata:mill_hub","strata:net_rack","strata:wooden_gear","strata:mill_wheel","strata:wind_sail"]:[]),...all.flatMap(t=>tag==="mineable/axe"?[ns+t+suffix,ns+t+"_planks"]:[ns+t+suffix])]});
}
for(const type of ["block","item"])json("data/c/tags/"+type+"/logs/ubame_oak",{values:[ns+log,ns+"stripped_"+log,ns+id+"_wood",ns+"stripped_"+id+"_wood"]});
json(d+"recipe/"+plank,{type:"minecraft:crafting_shapeless",ingredients:[{item:ns+log}],result:{id:ns+plank,count:4}});
json("data/neoforge/data_maps/item/compostables",{values:{...wild.compost,...woods.compost,"strata:acorn":{chance:0.3}}});
for (const [name,list] of Object.entries({
  riparian:["strata:mist_gorge","river","frozen_river","swamp","strata:mountain_stream","strata:river_delta","strata:upland_lake"],
  forest_margin:["plains","sunflower_plains","snowy_plains"],
  rocky_ground:["stony_peaks","stony_shore","windswept_hills","windswept_gravelly_hills","windswept_forest","meadow","grove"]
}))json(d+"tags/worldgen/biome/"+name,{values:list.map(b=>b.includes(":")?b:"minecraft:"+b)});
json(d+"worldgen/configured_feature/surface_rocks",{type:"strata:surface_rocks",config:{}});
json(d+"worldgen/placed_feature/surface_rocks",{feature:"strata:surface_rocks",placement:[{type:"minecraft:rarity_filter",chance:3}]});
json(d+"neoforge/biome_modifier/surface_rocks",{type:"neoforge:add_features",biomes:"#strata:rocky_ground",features:"strata:surface_rocks",step:"local_modifications"});
json(d+"worldgen/configured_feature/outcrops",{type:"strata:outcrops",config:{}});
json(d+"worldgen/placed_feature/outcrops",{feature:"strata:outcrops",placement:[{type:"minecraft:rarity_filter",chance:4}]});
json(d+"neoforge/biome_modifier/outcrops",{type:"neoforge:add_features",biomes:"#minecraft:is_overworld",features:"strata:outcrops",step:"underground_decoration"});
json("data/minecraft/tags/entity_type/can_breathe_under_water",{values:["strata:vent_crab","strata:sea_urchin","strata:fiddler_crab","strata:mudskipper"]});
