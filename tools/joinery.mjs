import {trees} from "./trees.mjs";
import {shade} from "./botany.mjs";
export function joinery({json,pixels,a,d,ns,names,hash}) {
 const parts=[
  ["stairs","階段","Stairs",["W  ","WW ","WWW"],4,"wooden_stairs"],
  ["slab","ハーフブロック","Slab",["WWW"],6,"wooden_slabs"],
  ["fence","フェンス","Fence",["WSW","WSW"],3,"wooden_fences"],
  ["fence_gate","フェンスゲート","Fence Gate",["SWS","SWS"],1,"fence_gates"],
  ["door","ドア","Door",["WW","WW","WW"],3,"wooden_doors"],
  ["trapdoor","トラップドア","Trapdoor",["WWW","WWW"],2,"wooden_trapdoors"],
  ["stripped","原木","Log",null,1,null],
  ["wood","木","Wood",["WW","WW"],3,null],
  ["stripped_wood","木","Wood",["WW","WW"],3,null],
  ["button","ボタン","Button",["W"],1,"wooden_buttons"],
  ["pressure_plate","感圧板","Pressure Plate",["WW"],1,"wooden_pressure_plates"],
  ["mosaic","寄木細工","Mosaic",["W","W"],1,null],
  ["mosaic_stairs","寄木細工の階段","Mosaic Stairs",["W  ","WW ","WWW"],4,"wooden_stairs"],
  ["mosaic_slab","寄木細工のハーフブロック","Mosaic Slab",["WWW"],6,"wooden_slabs"]
 ];
 const families=[["ubame_oak","ウバメガシ","Ubame Oak","","ad7440"],...trees];
 const tags={},axe=[],logs=[];
 for(const [tree,ja,en,,wood] of families) {
  const palette=[-65,-42,-20,0,14,34].map(v=>shade(wood,v)).join(" ")+" 473b36 b4aa89";
  const dirs=["east","south","west","north"];
  for(const [part,j,e,pattern,count,tag] of parts) {
   const kind=part.replace(/^mosaic_/,""),bark=part==="wood"||part==="stripped_wood";
   const material=tree+(part.startsWith("mosaic_")?"_mosaic":"_planks");
   const tex=ns+"block/"+material;
   const stripped=part.startsWith("stripped"),id=stripped?"stripped_"+tree+(bark?"_wood":"_log"):tree+"_"+part;
   const key=ns+id,block=ns+"block/"+id;
   axe.push(key);
   if(stripped||bark) logs.push(key);
   if(tag)(tags[tag]??=[]).push(key);
   names.ja_jp["block.strata."+id]=(stripped?"樹皮を剥いだ":"")+ja+"の"+j;
   names.en_us["block.strata."+id]=(stripped?"Stripped ":"")+en+" "+e;
   if(pattern) {
    const input=bark?(stripped?"stripped_":"")+tree+"_log":part==="mosaic"?tree+"_slab":material;
    const keyMap={W:{item:ns+input}};
    if(pattern.join("").includes("S"))keyMap.S={item:"minecraft:stick"};
    json(d+"recipe/"+id,{type:"minecraft:crafting_shaped",pattern,key:keyMap,result:{id:key,count}});
   }
   if(!pattern||bark) json(d+"recipe/"+id+"_planks",{type:"minecraft:crafting_shapeless",ingredients:[{item:key}],result:{id:ns+tree+"_planks",count:4}});
   const cond=properties=>({condition:"minecraft:block_state_property",block:key,properties});
   const entry={type:"minecraft:item",name:key};
   const conditions=kind==="door"?[cond({half:"lower"})]:[];
   if(kind==="slab")entry.functions=[{function:"minecraft:set_count",count:2,conditions:[cond({type:"double"})]},{function:"minecraft:explosion_decay"}];
   else conditions.push({condition:"minecraft:survives_explosion"});
   json(d+"loot_table/blocks/"+id,{type:"minecraft:block",pools:[{rolls:1,entries:[entry],conditions}]});
   const variants={},model=(suffix,parent,textures)=>json(a+"models/block/"+id+suffix,{parent:"minecraft:block/"+parent,textures});
   const v=(suffix="",y=0,x=0,lock=false)=>({model:block+suffix,...(y%360?{y:(y+720)%360}:{}),...(x?{x}:{}),...(lock?{uvlock:true}:{})});
   let item={parent:block},state={variants};
   if(bark) {
    const side=ns+"block/"+(stripped?"stripped_":"")+tree+"_log";
    model("","cube_column",{side,end:side});
    Object.assign(variants,{"axis=y":v(),"axis=x":v("",90,90),"axis=z":v("",0,90)});
   } else if(kind==="button") {
    for(const suffix of ["","_pressed","_inventory"])model(suffix,"button"+suffix,{texture:tex});
    item={parent:block+"_inventory"};
    for(const face of ["floor","wall","ceiling"])for(const powered of [false,true])dirs.forEach((f,i)=>{
     variants["face="+face+",facing="+f+",powered="+powered]=v(powered?"_pressed":"",90+i*90+(face==="ceiling"?180:0),face==="wall"?90:face==="ceiling"?180:0,face==="wall");
    });
   } else if(kind==="pressure_plate") {
    for(const down of [false,true]) {
     const suffix=down?"_down":"";
     model(suffix,"pressure_plate"+(down?"_down":"_up"),{texture:tex});
     variants["powered="+down]=v(suffix);
    }
   } else if(kind==="mosaic") {
    pixels("block/"+id,palette,(x,y)=>{
     const turn=(x<8)!==(y<8),u=turn?y:x,v=turn?x:y;
     return u%8===0||v%4===3?2:v%4===0?5:3+hash(u>>1,v)%2+(turn?1:0);
    });
    model("","cube_all",{all:block});
    variants[""]=v();
   } else if(kind==="stairs"||kind==="slab") {
    stoneOrWood(kind,tex,model,v,variants);
   } else if(kind==="fence") {
    for(const part of ["post","side","inventory"])model("_"+part,"fence_"+part,{texture:tex});
    item={parent:block+"_inventory"};
    state={multipart:[{apply:v("_post")},...dirs.map((f,i)=>({when:{[f]:"true"},apply:v("_side",90+i*90,0,true)}))]};
   } else if(kind==="fence_gate") {
    for(const wall of [false,true])for(const open of [false,true]) {
     const suffix=(wall?"_wall":"")+(open?"_open":"");
     model(suffix,"template_fence_gate"+suffix,{texture:tex});
     dirs.forEach((f,i)=>variants["facing="+f+",in_wall="+wall+",open="+open]=v(suffix,i*90-90,0,true));
    }
   } else if(kind==="door") {
    for(const half of ["top","bottom"]) pixels("block/"+id+"_"+half,palette,(x,y)=>{
     if(half==="bottom"&&x===13&&y<3)return y===1?8:7;
     if(x<2||x>13||y===0||y===15)return x===0||y===15?1:3;
     if(half==="top"&&x>=3&&x<=12&&y>=3&&y<=11)return x===7||x===8||y===7?2:0;
     return x%4===0?2:3+hash(x,y>>2)%3;
    });
    pixels("item/"+id,palette,(x,y)=>x<4||x>11?0:x===4||x===11||y===0||y===15?1:y>1&&y<6&&x!==7?0:y===8&&x===10?8:4);
    item={parent:"minecraft:item/generated",textures:{layer0:ns+"item/"+id}};
    for(const half of ["upper","lower"])for(const hinge of ["left","right"])for(const open of [false,true]){
     const suffix=(half==="upper"?"_top":"_bottom")+"_"+hinge+(open?"_open":"");
     model(suffix,"door"+suffix,{bottom:block+"_bottom",top:block+"_top"});
     dirs.forEach((f,i)=>variants["facing="+f+",half="+half+",hinge="+hinge+",open="+open]=v(suffix,i*90+(open?(hinge==="left"?90:-90):0)));
    }
   } else if(kind==="trapdoor") {
    pixels("block/"+id,palette,(x,y)=>x<2||x>13||y<2||y>13?2:x%6<2||y%6<2?4:0);
    for(const part of ["bottom","top","open"])model("_"+part,"template_orientable_trapdoor_"+part,{texture:block});
    item={parent:block+"_bottom"};
    for(const half of ["bottom","top"])for(const open of [false,true])dirs.forEach((f,i)=>{
     const flip=open&&half==="top";
     variants["facing="+f+",half="+half+",open="+open]=v(open?"_open":"_"+half,i*90+90+(flip?180:0),flip?180:0);
    });
   } else {
    pixels("block/"+id,palette,(x,y)=>3+hash(x,y>>3)%3+(hash(x,y)<30?1:0));
    model("","cube_column",{side:block,end:ns+"block/"+tree+"_log_top"});
    Object.assign(variants,{"axis=y":v(),"axis=x":v("",90,90),"axis=z":v("",0,90)});
   }
   json(a+"models/item/"+id,item);
   json(a+"blockstates/"+id,state);
  }
 }
 for(const type of ["block","item"])for(const [tag,values] of Object.entries(tags))
   json("data/minecraft/tags/"+type+"/"+tag,{values});
 return {axe,logs};
}

export function stoneOrWood(kind,tex,model,v,variants) {
 const sides={bottom:tex,top:tex,side:tex},dirs=["east","south","west","north"];
 if(kind==="stairs") {
    for(const suffix of ["","inner_","outer_"])model(suffix?"_"+suffix.slice(0,-1):"",suffix+"stairs",sides);
    for(const [i,f] of dirs.entries())for(const half of ["top","bottom"])for(const s of ["straight","inner_left","inner_right","outer_left","outer_right"]) {
     const top=half==="top",corner=s!=="straight";
     variants["facing="+f+",half="+half+",shape="+s]=v(corner?"_"+s.split("_")[0]:"",i*90+(s.endsWith("left")?-90:0)+(top&&corner?90:0),top?180:0,true);
    }
   } else {
    model("","slab",sides);model("_top","slab_top",sides);
    Object.assign(variants,{"type=bottom":v(),"type=top":v("_top"),"type=double":{model:tex}});
 }
}
