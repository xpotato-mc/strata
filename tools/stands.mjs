import {readFileSync} from "node:fs";
export function stands({base,json,d,all,ns}) {
  const dir=d+"worldgen/configured_feature/";
  const placed=id=>({feature:ns+id,placement:[]});
  for(const id of all) {
    const normal=JSON.parse(readFileSync(new URL(dir+id+".json",base)));
    const young=structuredClone(normal),old=structuredClone(normal);
    const size=normal.config.trunk_placer.base_height;
    const needle=["sugi","larch","silver_fir"].includes(id);
    young.config.trunk_placer={type:"minecraft:straight_trunk_placer",base_height:Math.ceil(size/2),height_rand_a:0,height_rand_b:0};
    young.config.foliage_placer=needle?
      {type:"minecraft:spruce_foliage_placer",radius:2,offset:1,trunk_height:1}:
      {type:"minecraft:blob_foliage_placer",radius:2,offset:0,height:2};
    Object.assign(old.config.trunk_placer,{base_height:size+4,height_rand_a:0,height_rand_b:0});
    json(dir+"young_"+id,young);
    json(dir+"old_"+id,old);
    // Sequential probabilities: 20% young, 80% * 25% old, 60% normal.
    json(dir+"wild_"+id,{type:"minecraft:random_selector",config:{
      features:[{chance:.2,feature:placed("young_"+id)},{chance:.25,feature:placed("old_"+id)}],
      default:placed(id)}});
  }
}
export function litter({json,pixels,a,d,ns,names,compost}) {
  for(const [id,ja,en,ramp] of [
    ["leaf_litter","落ち葉","Leaf Litter","663a21 90502a b6753c cd9657 f0bd70"],
    ["maple_litter","モミジの落ち葉","Maple Leaf Litter","72271c 9f291a c94224 ea662d ff9c46"],
    ["ginkgo_litter","イチョウの落ち葉","Ginkgo Leaf Litter","895416 ad7411 d99a19 edc43a ffdf76"]]) {
    const grid=new Uint8Array(256);
    for(let i=0;i<11;i++){
      const x=(i*7+2)%16,y=(i*11+1)%16;
      const shape=id==="ginkgo_litter"?["12221"," 323 ","  1  "]:
          id==="maple_litter"?["  3  ","3 4 3"," 232 ","21 12"]:["  12"," 231","131 ","1   "];
      shape.forEach((row,v)=>[...row].forEach((c,u)=>{
        if(+c)grid[((y+v)%16)*16+(x+(i%2?4-u:u))%16]=+c+(i%2);
      }));
    }
    pixels("block/"+id,ramp,(x,y)=>grid[y*16+x]);
    json(a+"blockstates/"+id,{variants:{"":[0,90,180,270].map(y=>({model:ns+"block/"+id,y}))}});
    json(a+"models/block/"+id,{parent:"minecraft:block/carpet",render_type:"minecraft:cutout",textures:{wool:ns+"block/"+id}});
    json(a+"models/item/"+id,{parent:"minecraft:item/generated",textures:{layer0:ns+"block/"+id}});
    json(d+"loot_table/blocks/"+id,{type:"minecraft:block",pools:[{rolls:1,entries:[{type:"minecraft:item",name:ns+id}],conditions:[{condition:"minecraft:survives_explosion"}]}]});
    names.ja_jp["block.strata."+id]=ja;
    names.en_us["block.strata."+id]=en;
    compost[ns+id]={chance:.3};
  }
}
