import {trees} from "./trees.mjs";
import {shade} from "./botany.mjs";

export function carpentry({json,pixels,a,d,ns,names,hash,axe}) {
 const families=[["ubame_oak","ウバメガシ","Ubame Oak","","ad7440"],...trees];
 const tags={};
 function tag(type,id,key) { (tags[type+"/"+id]??=[]).push(key); }
 for(const [tree,ja,en,,tone] of families) {
  const tex=ns+"block/"+tree, planks=tex+"_planks";
  const palette=[-76,-48,-24,0,18,38].map(i=>shade(tone,i)).join(" ")+" 485256 8a9596 a94d41 486c60 515d8a d9bf8c";
  const parts=[
   ["sign","看板","Sign",["WWW","WWW"," S "],3,"planks"],
   ["hanging_sign","吊り看板","Hanging Sign",["C C","WWW","WWW"],6,"stripped"],
   ["bookshelf","本棚","Bookshelf",["WWW","BBB","WWW"],1,"planks"],
   ["lattice","格子窓","Lattice Window",["WSW","S S","WSW"],4,"planks"],
   ["beam","梁","Beam",["WWW"],3,"log"],
   ["pillar","柱","Pillar",["W","W","W"],3,"log"],
   ["panel","羽目板","Panelling",["W","W","W"],3,"planks"]
  ];
  for(const [part,j,e,pattern,count,material] of parts) {
   const id=tree+"_"+part, key=ns+id, model=ns+"block/"+id;
   const path=a+"models/block/"+id;
   const recipe={W:{item:ns+(material==="stripped"?"stripped_"+tree+"_log":tree+"_"+material)}};
   for(const [k,v] of Object.entries({C:"chain",S:"stick",B:"book"}))
    if(pattern.join("").includes(k))recipe[k]={item:"minecraft:"+v};
   json(d+"recipe/"+id,{type:"minecraft:crafting_shaped",pattern,key:recipe,result:{id:key,count}});
   names.ja_jp["block.strata."+id]=ja+"の"+j;
   names.en_us["block.strata."+id]=en+" "+e;
   axe.push(key);
   let drop={type:"minecraft:item",name:key};
   let conditions=[{condition:"minecraft:survives_explosion"}];
   let item={parent:model}, state={variants:{"":{model}}};
   if(part.endsWith("sign")) {
    const hanging=part==="hanging_sign",wall=tree+"_wall_"+part;
    tag("block",hanging?"ceiling_hanging_signs":"standing_signs",key);
    tag("block",hanging?"wall_hanging_signs":"wall_signs",ns+wall);
    tag("item",part+"s",key);
    axe.push(ns+wall);
    json(path,{textures:{particle:planks}});
    json(a+"blockstates/"+wall,state);
    for(const lang of Object.values(names))lang["block.strata."+wall]=lang["block.strata."+id];
    pixels("item/"+id,palette,(x,y)=>{
     if(x<1||x>14)return 0;
     if(hanging&&y<5)return y>0&&(x===3||x===12)?7+y%2:0;
     if(!hanging&&y>=11)return x===7||x===8?2:0;
     if(y<(hanging?5:2)||y>14)return 0;
     return x===1||x===14||y===(hanging?5:2)||y===(hanging?14:10)?2:4+(hash(x>>1,y)%2);
    });
    item={parent:"minecraft:item/generated",textures:{layer0:ns+"item/"+id}};
    if(hanging) pixels("gui/hanging_signs/"+tree,palette,(x,y)=>{
     if(y<3)return x===2||x===13?7+y%2:0;
     if(y>12)return 0;
     return y===3||y===12||x===0||x===15?3:4+hash(x>>2,y)%2;
    });
    // Vanilla sign geometry has a 64 by 32 UV sheet. Only the item icon is a square tile.
    pixels("entity/signs/"+(hanging?"hanging/":"")+tree,palette,(x,y)=>{
     if(hanging&&y>=6&&y<12) {
      if(x<12)return x%3===1&&y%3!==0?0:7+(x+y)%2;
      const dx=(x-14)%12;
      return x>=14&&x<38&&Math.abs(Math.min(dx,11-dx)-(11-y))<=1?7+x%2:0;
     }
     if(!hanging&&y>=14)return 2+hash(x,y>>2)%2;
     const row=hanging?y-14:y-2;
     return row<0||row===(hanging?9:11)?3:4+hash(x>>2,row)%2;
    },64,32);
   } else if(part==="bookshelf") {
    tag("block","enchantment_power_provider",key);
    pixels("block/"+id,palette,(x,y)=>{
     const r=y%8;
     if(x===0||x===15||r===0||r===7)return r===7?2:4;
     const b=hash(x>>1,y>>3);
     return r<=b%3?1:r===5?12:9+b%3;
    });
    json(path,{parent:"minecraft:block/cube_bottom_top",textures:{side:model,bottom:planks,top:planks}});
    drop={type:"minecraft:alternatives",children:[
     {...drop,conditions:[{condition:"minecraft:match_tool",predicate:{predicates:{"minecraft:enchantments":[{enchantments:"minecraft:silk_touch",levels:{min:1}}]}}}]},
     {type:"minecraft:item",name:"minecraft:book",functions:[{function:"minecraft:set_count",count:3},{function:"minecraft:explosion_decay"}]}
    ]};
    conditions=[];
   } else if(part==="lattice") {
    const box=(from,to)=>({from,to,faces:Object.fromEntries(["north","east","south","west","up","down"].map(k=>[k,{texture:"#wood"}]))});
    const rail=(start,end)=>[0,5,10,14].map(y=>box([7,y,start],[9,y+2,end]));
    function frame(suffix,elements) { json(path+suffix,{textures:{particle:planks,wood:planks},elements}); }
    frame("",[box([7,0,7],[9,16,9])]);
    frame("_arm",[...rail(0,7),box([7,0,2],[9,16,4])]);
    frame("_inventory",[...rail(0,16),...[2,7,12].map(z=>box([7,0,z],[9,16,z+2]))]);
    item={parent:model+"_inventory"};
    state={multipart:[{apply:{model}},...["north","east","south","west"].map((dir,i)=>({when:{[dir]:"true"},apply:{model:model+"_arm",y:i*90}}))]};
   } else {
    pixels("block/"+id,palette,(x,y)=>{
     if(part==="beam"&&(y===2||y===13))return x%7===1?8:2;
     if(part==="pillar"&&(y<2||y>13))return y===1||y===14?2:5;
     if(part==="panel"&&x%4===0)return 2;
     return x===0||x===15?2:3+hash(x,y>>2)%3;
    });
    json(path,{parent:"minecraft:block/cube_column",textures:{side:model,end:part==="panel"?planks:tex+"_log_top"}});
    state={variants:{"axis=y":{model},"axis=x":{model,x:90,y:90},"axis=z":{model,x:90}}};
   }
   json(d+"loot_table/blocks/"+id,{type:"minecraft:block",pools:[{rolls:1,entries:[drop],conditions}]});
   json(a+"blockstates/"+id,state);
   json(a+"models/item/"+id,item);
  }
 }
 for(const [id,values] of Object.entries(tags))json("data/minecraft/tags/"+id,{values});
}
