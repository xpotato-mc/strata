import {rocks} from "./geology.mjs";
import {stoneOrWood} from "./joinery.mjs";

export function masonry({json,pixels,a,d,names,hash}) {
 const pick=[],tags={stairs:[],slabs:[],walls:[]};
 for(const [raw,ja,en,palette] of rocks) {
  const polished="polished_"+raw,bricks=raw+"_bricks";
  function block(id,j,e,source,pattern,count,kind="",base=raw) {
   const key="strata:"+id,path="strata:block/"+id,tex="strata:block/"+base;
   pick.push(key);
   names.ja_jp["block.strata."+id]=j;
   names.en_us["block.strata."+id]=e;
   json(d+"recipe/"+id,{type:"minecraft:crafting_shaped",pattern,key:{X:{item:"strata:"+source}},result:{id:key,count}});
   json(d+"recipe/"+id+"_from_stonecutting",{type:"minecraft:stonecutting",ingredient:{item:"strata:"+raw},result:{id:key,count:kind==="slab"?2:1}});
   const entry={type:"minecraft:item",name:key};
   const conditions=[];
   if(kind==="slab")entry.functions=[{function:"minecraft:set_count",count:2,conditions:[{condition:"minecraft:block_state_property",block:key,properties:{type:"double"}}]},{function:"minecraft:explosion_decay"}];
   else conditions.push({condition:"minecraft:survives_explosion"});
   json(d+"loot_table/blocks/"+id,{type:"minecraft:block",pools:[{rolls:1,entries:[entry],conditions}]});
   const variants={},model=(suffix,parent,textures)=>json(a+"models/block/"+id+suffix,{parent:"minecraft:block/"+parent,textures});
   const v=(suffix="",y=0,x=0,lock=false)=>({model:path+suffix,...(y%360?{y:(y+720)%360}:{}),...(x?{x}:{}),...(lock?{uvlock:true}:{})});
   let state={variants},item={parent:path};
   if(kind==="stairs"||kind==="slab") {
    tags[kind==="stairs"?"stairs":"slabs"].push(key);
    stoneOrWood(kind,tex,model,v,variants);
   } else if(kind==="wall") {
    tags.walls.push(key);
    for(const part of ["post","side","side_tall","inventory"])model("_"+part,(part==="inventory"?"":"template_")+"wall_"+part,{wall:tex});
    const multipart=[{when:{up:"true"},apply:v("_post")}];
    for(const [i,f] of ["north","east","south","west"].entries())for(const height of ["low","tall"])
     multipart.push({when:{[f]:height},apply:v(height==="low"?"_side":"_side_tall",90*i,0,true)});
    state={multipart};item={parent:path+"_inventory"};
   } else {
    pixels("block/"+id,palette,(x,y)=>{
     const grain=hash(x,y),edge=Math.min(x,y,15-x,15-y);
     if(kind==="pillar")return y===0||y===15?1:y===1||y===14?5:2+x%4+(grain<22?1:0);
     if(kind==="cut")return edge===0||edge===3?1:edge===1?5:Math.abs(x-7.5)+Math.abs(y-7.5)===3?6:3+(grain>>7);
     if(id===bricks) {
      const joint=(x+4*(y>>2))%8;
      return y%4===3||joint===0?1:y%4===0?5:2+hash(x>>2,y>>2)%3+(grain<30?1:0);
     }
     return edge===0?(x===0||y===0?5:2):3+(hash(x>>2,y>>2)%2)+(grain<24?1:0);
    });
    if(kind==="pillar") {
     model("","cube_column",{side:path,end:"strata:block/"+polished});
     Object.assign(variants,{"axis=y":v(),"axis=x":v("",90,90),"axis=z":v("",0,90)});
    } else {model("","cube_all",{all:path});variants[""]=v();}
   }
   json(a+"models/item/"+id,item);
   json(a+"blockstates/"+id,state);
  }
  block(polished,"磨かれた"+ja,"Polished "+en,raw,["XX","XX"],4);
  block(bricks,ja+"レンガ",en+" Bricks",polished,["XX","XX"],4);
  block("chiseled_"+raw,"模様入りの"+ja,"Chiseled "+en,raw+"_brick_slab",["X","X"],1,"cut");
  block(raw+"_pillar",ja+"の柱",en+" Pillar",polished,["X","X"],2,"pillar");
  for(const [base,id,j,e] of [[raw,raw,ja,en],[polished,polished,"磨かれた"+ja,"Polished "+en],[bricks,raw+"_brick",ja+"レンガ",en+" Brick"]]) {
   block(id+"_stairs",j+"の階段",e+" Stairs",base,["X  ","XX ","XXX"],4,"stairs",base);
   block(id+"_slab",j+"のハーフブロック",e+" Slab",base,["XXX"],6,"slab",base);
   block(id+"_wall",j+"の塀",e+" Wall",base,["XXX","XXX"],6,"wall",base);
  }
 }
 for(const [tag,values] of Object.entries(tags))for(const type of ["item","block"])json("data/minecraft/tags/"+type+"/"+tag,{values});
 return pick;
}
