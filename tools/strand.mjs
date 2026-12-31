export function strand({json,pixels,a,d,names}) {
 const variants=[
  ["shells","貝殻","Seashells","bc8264 e0b193 fef2d0 f3c1af a57059",[[2,0,4,7,1,8],[3,1,5,6,2,7],[9,0,9,13,1,12],[6,0,12,8,1,14]]],
  ["driftwood","流木","Driftwood","78634d a38868 b49d83 d6c7ab 635340",[[1,0,6,14,2,9],[4,0,4,6,2,6],[10,0,9,15,1,10]]],
  ["crab_burrow","カニの巣穴","Crab Burrow","795f44 957e60 bca37c d0bb93 271e1b",[[4,0,4,12,.45,12],[3,0,6,5,1,10],[6,0,3,10,1,5],[12,0,9,14,1,11]]],
  ["eelgrass","アマモ","Eelgrass","2a5545 40795e 5d9569 78b77f 91bd69",null]
 ];
 for(const [id,ja,en,palette,parts] of variants) {
  const key="strata:block/"+id;
  names.ja_jp["block.strata."+id]=ja;
  names.en_us["block.strata."+id]=en;
  pixels("block/"+id,palette,(x,y)=>{
   if(!parts) {
    for(let i=0;i<5;i++){
     const offset=x-(3+i*2+Math.round((15-y)*.22*Math.sin(i*2+y*.19)));
     if(y>=i*7%6 && offset>=0 && offset<=(y>7?1:0))return Math.min(5,1+i%2+offset+Math.floor((15-y)/5));
    }
    return 0;
   }
   if(id==="crab_burrow")return (x-7.5)**2+(y-7.5)**2<6?5:2+(x*13+y*7+x*y)%3;
   if(id==="driftwood")return 1+(y*3+Math.floor((x+y)/7))%5;
   return 1+((x+y)%3);
  });
  const faces=Object.fromEntries(["up","down","north","south","east","west"].map(side=>[side,{texture:"#all"}]));
  json(a+"models/block/"+id,parts?{textures:{all:key,particle:key},elements:parts.map(v=>({from:v.slice(0,3),to:v.slice(3),faces}))}:
    {parent:"minecraft:block/cross",render_type:"minecraft:cutout",textures:{cross:key}});
  json(a+"blockstates/"+id,{variants:{"":[0,90,180,270].map(y=>({model:key,y}))}});
  if(id==="crab_burrow")continue;
  json(a+"models/item/"+id,parts?{parent:key}:{parent:"minecraft:item/generated",textures:{layer0:key}});
  json(d+"loot_table/blocks/"+id,{type:"minecraft:block",pools:[{rolls:1,entries:[{type:"minecraft:item",name:"strata:"+id}],conditions:parts?[{condition:"minecraft:survives_explosion"}]:[{condition:"minecraft:match_tool",predicate:{items:"minecraft:shears"}}]}]});
 }
 json(d+"tags/worldgen/biome/strand",{values:["#strata:estuary_waters","#strata:inshore_waters","minecraft:beach","minecraft:stony_shore","strata:kelp_forest"]});
 json(d+"worldgen/configured_feature/strand",{type:"strata:strand",config:{}});
 json(d+"worldgen/placed_feature/strand",{feature:"strata:strand",placement:[]});
 json(d+"neoforge/biome_modifier/strand",{type:"neoforge:add_features",biomes:"#strata:strand",features:"strata:strand",step:"vegetal_decoration"});
}
